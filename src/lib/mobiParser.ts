import DOMPurify from 'dompurify';
import type { OutlineItem, ParsedDocument, TextChapter } from '../types/reader';

interface PdbRecord {
  data: Uint8Array;
}

class HuffCdicDecoder {
  private dict1: Uint32Array;
  private mincode: bigint[] = new Array(33).fill(0n);
  private maxcode: bigint[] = new Array(33).fill(0n);
  private dictEntries: { slice: Uint8Array; flag: boolean }[] = [];
  private decodedCache = new Map<number, Uint8Array>();

  constructor(huffRecord: Uint8Array, cdicRecords: Uint8Array[]) {
    const view = new DataView(huffRecord.buffer, huffRecord.byteOffset, huffRecord.byteLength);
    const magic = String.fromCharCode(...huffRecord.slice(0, 4));
    if (magic !== 'HUFF') {
      throw new Error('无效的 HUFF 压缩表头。');
    }
    const offset1 = view.getUint32(8, false);
    const offset2 = view.getUint32(12, false);

    this.dict1 = new Uint32Array(256);
    for (let i = 0; i < 256; i++) {
      this.dict1[i] = view.getUint32(offset1 + i * 4, false);
    }

    for (let i = 1; i <= 32; i++) {
      const idx = (i - 1) * 2;
      const minRaw = BigInt(view.getUint32(offset2 + idx * 4, false));
      const maxRaw = BigInt(view.getUint32(offset2 + (idx + 1) * 4, false));
      const shift = BigInt(32 - i);
      this.mincode[i] = minRaw << shift;
      this.maxcode[i] = ((maxRaw + 1n) << shift) - 1n;
    }

    for (const rec of cdicRecords) {
      const cdicMagic = String.fromCharCode(...rec.slice(0, 4));
      if (cdicMagic !== 'CDIC') continue;
      const cView = new DataView(rec.buffer, rec.byteOffset, rec.byteLength);
      const numEntries = cView.getUint32(8, false);
      const codeBits = cView.getUint32(12, false);
      const count = Math.min(numEntries - this.dictEntries.length, 1 << codeBits);
      for (let i = 0; i < count; i++) {
        const entryOffset = cView.getUint16(16 + i * 2, false);
        const absOffset = 16 + entryOffset;
        if (absOffset + 2 > rec.length) break;
        const blen = cView.getUint16(absOffset, false);
        const len = blen & 0x7fff;
        const flag = (blen & 0x8000) !== 0;
        const slice = rec.slice(absOffset + 2, absOffset + 2 + len);
        this.dictEntries.push({ slice, flag });
      }
    }
  }

  private getEntry(index: number, depth = 0): Uint8Array {
    const cached = this.decodedCache.get(index);
    if (cached) return cached;
    const entry = this.dictEntries[index];
    if (!entry) return new Uint8Array(0);
    if (entry.flag || depth > 16) {
      this.decodedCache.set(index, entry.slice);
      return entry.slice;
    }
    const decoded = this.unpack(entry.slice, depth + 1);
    this.decodedCache.set(index, decoded);
    return decoded;
  }

  unpack(data: Uint8Array, depth = 0): Uint8Array {
    const chunks: Uint8Array[] = [];
    let totalLen = 0;

    let bitsLeft = data.length * 8;
    let pos = 0;
    let bitBuf = 0n;
    let bufBits = 0;

    const ensureBits = () => {
      while (bufBits < 32 && pos < data.length) {
        bitBuf = (bitBuf << 8n) | BigInt(data[pos++]);
        bufBits += 8;
      }
    };

    const peek32 = (): bigint => {
      ensureBits();
      if (bufBits >= 32) {
        return (bitBuf >> BigInt(bufBits - 32)) & 0xffffffffn;
      }
      return (bitBuf << BigInt(32 - bufBits)) & 0xffffffffn;
    };

    while (bitsLeft > 0) {
      const dw = peek32();
      const topByte = Number(dw >> 24n);
      const v = this.dict1[topByte];
      let codelen = v & 0x1f;
      const term = (v & 0x80) !== 0;
      let maxcode: bigint;

      if (term) {
        if (codelen === 0) break;
        maxcode = BigInt(v >>> 8);
      } else {
        codelen = Math.max(1, codelen);
        while (codelen < 32 && dw < this.mincode[codelen]) {
          codelen++;
        }
        maxcode = this.maxcode[codelen];
      }

      if (codelen <= 0 || codelen > bitsLeft) break;

      const r = Number((maxcode - dw) >> BigInt(32 - codelen));
      bufBits -= codelen;
      bitsLeft -= codelen;
      const mask = bufBits > 0 ? (1n << BigInt(bufBits)) - 1n : 0n;
      bitBuf &= mask;

      const piece = this.getEntry(r, depth);
      chunks.push(piece);
      totalLen += piece.length;
    }

    const out = new Uint8Array(totalLen);
    let offset = 0;
    for (const c of chunks) {
      out.set(c, offset);
      offset += c.length;
    }
    return out;
  }
}

function decompressPalmDoc(data: Uint8Array): Uint8Array {
  const out: number[] = [];
  let i = 0;
  while (i < data.length) {
    const b = data[i++];
    if (b === 0) {
      out.push(0);
    } else if (b <= 8) {
      for (let j = 0; j < b && i < data.length; j++) {
        out.push(data[i++]);
      }
    } else if (b <= 0x7f) {
      out.push(b);
    } else if (b <= 0xbf) {
      if (i >= data.length) break;
      const b2 = data[i++];
      const combined = (b << 8) | b2;
      const distance = (combined >> 3) & 0x7ff;
      const length = (combined & 0x07) + 3;
      const start = out.length - distance;
      for (let j = 0; j < length; j++) {
        out.push(start + j >= 0 && start + j < out.length ? out[start + j] : 0x20);
      }
    } else {
      out.push(0x20);
      out.push(b ^ 0x80);
    }
  }
  return new Uint8Array(out);
}

function getTrailingEntrySize(data: Uint8Array, end: number): number {
  let size = 0;
  let shift = 0;
  let pos = end - 1;
  while (pos >= 0 && shift < 28) {
    const b = data[pos--];
    size |= (b & 0x7f) << shift;
    shift += 7;
    if ((b & 0x80) !== 0) break;
  }
  return size;
}

function stripTrailingBytes(record: Uint8Array, extraFlags: number): Uint8Array {
  if (extraFlags === 0) return record;
  let end = record.length;

  for (let bit = 15; bit >= 1; bit--) {
    if ((extraFlags & (1 << bit)) !== 0 && end > 0) {
      const size = getTrailingEntrySize(record, end);
      if (size > 0 && size <= end) {
        end -= size;
      }
    }
  }

  if ((extraFlags & 1) !== 0 && end > 0) {
    const mb = (record[end - 1] & 0x03) + 1;
    if (mb <= end) {
      end -= mb;
    }
  }

  return record.slice(0, end);
}

function detectImageMime(bytes: Uint8Array): string | null {
  if (bytes.length < 4) return null;
  if (bytes[0] === 0xff && bytes[1] === 0xd8) return 'image/jpeg';
  if (bytes[0] === 0x89 && bytes[1] === 0x50 && bytes[2] === 0x4e && bytes[3] === 0x47)
    return 'image/png';
  if (bytes[0] === 0x47 && bytes[1] === 0x49 && bytes[2] === 0x46) return 'image/gif';
  if (bytes[0] === 0x42 && bytes[1] === 0x4d) return 'image/bmp';
  if (
    bytes.length >= 12 &&
    bytes[0] === 0x52 &&
    bytes[1] === 0x49 &&
    bytes[8] === 0x57 &&
    bytes[9] === 0x45
  )
    return 'image/webp';
  return null;
}

function readAscii(bytes: Uint8Array, start: number, len: number): string {
  return String.fromCharCode(...bytes.slice(start, start + len));
}

export async function parseMobiOrAzw3(
  buffer: ArrayBuffer,
  fallbackTitle: string,
  targetFormat: 'mobi' | 'azw3'
): Promise<ParsedDocument> {
  const bytes = new Uint8Array(buffer);
  if (bytes.length < 86) {
    throw new Error('文件过小，不是有效的 MOBI / AZW3 电子书。');
  }

  const view = new DataView(buffer);
  const numRecords = view.getUint16(76, false);
  if (numRecords < 2 || 78 + numRecords * 8 > bytes.length) {
    throw new Error('PalmDB 记录头损坏，无法解析 MOBI / AZW3。');
  }

  const offsets: number[] = [];
  for (let i = 0; i < numRecords; i++) {
    offsets.push(view.getUint32(78 + i * 8, false));
  }

  const records: PdbRecord[] = [];
  for (let i = 0; i < numRecords; i++) {
    const start = offsets[i];
    const end = i + 1 < numRecords ? offsets[i + 1] : bytes.length;
    if (start >= bytes.length || end < start) {
      records.push({ data: new Uint8Array(0) });
    } else {
      records.push({ data: bytes.slice(start, Math.min(end, bytes.length)) });
    }
  }

  // Parse header helper (works for Record 0 or KF8 boundary record)
  const parseHeaderAt = (headerIndex: number) => {
    const rec0 = records[headerIndex]?.data;
    if (!rec0 || rec0.length < 32) {
      throw new Error('缺少 MOBI 头记录。');
    }
    const rView = new DataView(rec0.buffer, rec0.byteOffset, rec0.byteLength);
    const compression = rView.getUint16(0, false);
    const textRecordCount = rView.getUint16(8, false);
    const encryption = rView.getUint16(12, false);
    if (encryption !== 0) {
      throw new Error('该电子书受 Kindle DRM 加密保护，仅支持无 DRM 的 MOBI / AZW3 文件。');
    }

    const hasMobiMagic = rec0.length >= 24 && readAscii(rec0, 16, 4) === 'MOBI';
    const mobiHeaderLen = hasMobiMagic ? rView.getUint32(20, false) : 0;
    const textEncodingCode = hasMobiMagic && rec0.length >= 32 ? rView.getUint32(28, false) : 65001;
    const encoding = textEncodingCode === 1252 ? 'windows-1252' : 'utf-8';

    let title = fallbackTitle;
    let author = 'MOBI 电子书';
    let firstImageIndex = hasMobiMagic && rec0.length >= 112 ? rView.getUint32(108, false) : 0xffffffff;
    const huffOffset = hasMobiMagic && rec0.length >= 116 ? rView.getUint32(112, false) : 0;
    const huffCount = hasMobiMagic && rec0.length >= 120 ? rView.getUint32(116, false) : 0;
    const exthFlags = hasMobiMagic && rec0.length >= 132 ? rView.getUint32(128, false) : 0;
    const extraFlags =
      hasMobiMagic && mobiHeaderLen >= 228 && rec0.length >= 244 ? rView.getUint16(242, false) : 0;

    if (hasMobiMagic && rec0.length >= 92) {
      const fnOff = rView.getUint32(84, false);
      const fnLen = rView.getUint32(88, false);
      if (fnOff > 0 && fnLen > 0 && fnOff + fnLen <= rec0.length) {
        const decoded = new TextDecoder(encoding).decode(rec0.slice(fnOff, fnOff + fnLen)).trim();
        if (decoded) title = decoded;
      }
    }

    let kf8Boundary = 0;
    if (hasMobiMagic && (exthFlags & 0x40) !== 0) {
      const exthStart = 16 + mobiHeaderLen;
      if (exthStart + 12 <= rec0.length && readAscii(rec0, exthStart, 4) === 'EXTH') {
        const exthCount = rView.getUint32(exthStart + 8, false);
        let cursor = exthStart + 12;
        for (let i = 0; i < exthCount && cursor + 8 <= rec0.length; i++) {
          const recType = rView.getUint32(cursor, false);
          const recLen = rView.getUint32(cursor + 4, false);
          if (recLen < 8 || cursor + recLen > rec0.length) break;
          const payload = rec0.slice(cursor + 8, cursor + recLen);
          if (recType === 100) {
            const a = new TextDecoder(encoding).decode(payload).trim();
            if (a) author = a;
          } else if (recType === 503) {
            const t = new TextDecoder(encoding).decode(payload).trim();
            if (t) title = t;
          } else if (recType === 121 && payload.length >= 4) {
            const pView = new DataView(payload.buffer, payload.byteOffset, payload.byteLength);
            kf8Boundary = pView.getUint32(0, false);
          }
          cursor += recLen;
        }
      }
    }

    return {
      headerIndex,
      compression,
      textRecordCount,
      encoding,
      title,
      author,
      firstImageIndex,
      huffOffset,
      huffCount,
      extraFlags,
      kf8Boundary,
    };
  };

  let header = parseHeaderAt(0);
  // If this is a combo MOBI + KF8 file and KF8 boundary record exists, prefer the richer KF8 section
  if (
    header.kf8Boundary > 0 &&
    header.kf8Boundary < records.length &&
    records[header.kf8Boundary].data.length >= 32 &&
    readAscii(records[header.kf8Boundary].data, 16, 4) === 'MOBI'
  ) {
    try {
      const kf8Header = parseHeaderAt(header.kf8Boundary);
      if (kf8Header.textRecordCount > 0) {
        header = {
          ...kf8Header,
          title: kf8Header.title || header.title,
          author: kf8Header.author !== 'MOBI 电子书' ? kf8Header.author : header.author,
          firstImageIndex:
            kf8Header.firstImageIndex !== 0xffffffff
              ? kf8Header.firstImageIndex
              : header.firstImageIndex,
        };
      }
    } catch {
      // Fallback to primary MOBI stream if KF8 header fails
    }
  }

  let huffDecoder: HuffCdicDecoder | null = null;
  if (header.compression === 17480) {
    if (header.huffOffset <= 0 || header.huffOffset >= records.length) {
      throw new Error('缺少 HUFF/CDIC 解压字典记录。');
    }
    const huffRec = records[header.huffOffset].data;
    const cdics: Uint8Array[] = [];
    for (let i = 1; i < header.huffCount; i++) {
      const rec = records[header.huffOffset + i]?.data;
      if (rec) cdics.push(rec);
    }
    huffDecoder = new HuffCdicDecoder(huffRec, cdics);
  }

  const textChunks: Uint8Array[] = [];
  let totalBytes = 0;
  const startRec = header.headerIndex + 1;
  const endRec = Math.min(records.length, startRec + header.textRecordCount);

  for (let i = startRec; i < endRec; i++) {
    const rawRec = stripTrailingBytes(records[i].data, header.extraFlags);
    let unpacked: Uint8Array;
    if (header.compression === 1) {
      unpacked = rawRec;
    } else if (header.compression === 2) {
      unpacked = decompressPalmDoc(rawRec);
    } else if (header.compression === 17480 && huffDecoder) {
      unpacked = huffDecoder.unpack(rawRec);
    } else {
      throw new Error(`不支持的 MOBI 压缩方式 (${header.compression})。`);
    }
    textChunks.push(unpacked);
    totalBytes += unpacked.length;
  }

  const fullTextBytes = new Uint8Array(totalBytes);
  let writeOffset = 0;
  for (const chunk of textChunks) {
    fullTextBytes.set(chunk, writeOffset);
    writeOffset += chunk.length;
  }

  const rawHtml = new TextDecoder(header.encoding, { fatal: false }).decode(fullTextBytes);

  // Extract embedded images starting at firstImageIndex
  const blobUrls: string[] = [];
  const imageMap = new Map<number, string>();
  if (header.firstImageIndex < records.length) {
    let imgCounter = 1;
    for (let idx = header.firstImageIndex; idx < records.length; idx++) {
      const recBytes = records[idx].data;
      const mime = detectImageMime(recBytes);
      if (mime) {
        const url = URL.createObjectURL(new Blob([new Uint8Array(recBytes)], { type: mime }));
        blobUrls.push(url);
        imageMap.set(imgCounter, url);
        imgCounter++;
      } else if (recBytes.length > 4 && readAscii(recBytes, 0, 4) === 'FLIS') {
        break;
      } else {
        imgCounter++;
      }
    }
  }

  // Resolve all filepos byte offsets to safe inline anchor markers before pagebreak splitting
  const fileposSet = new Set<number>();
  const fpMatches = rawHtml.matchAll(/\bfilepos=["']?0*(\d+)["']?/gi);
  for (const m of fpMatches) {
    const n = Number(m[1]);
    if (Number.isFinite(n) && n > 0 && n < fullTextBytes.length) {
      fileposSet.add(n);
    }
  }

  let htmlWithAnchors = rawHtml;
  if (fileposSet.size > 0) {
    const decoder = new TextDecoder(header.encoding, { fatal: false });
    const insertions: { charPos: number; fp: number }[] = [];
    for (const fp of fileposSet) {
      const charIdx = decoder.decode(fullTextBytes.slice(0, fp)).length;
      insertions.push({ charPos: Math.min(rawHtml.length, charIdx), fp });
    }
    insertions.sort((a, b) => b.charPos - a.charPos);
    for (const ins of insertions) {
      let safePos = ins.charPos;
      const lastOpen = htmlWithAnchors.lastIndexOf('<', safePos);
      const lastClose = htmlWithAnchors.lastIndexOf('>', safePos);
      if (lastOpen > lastClose) {
        const nextClose = htmlWithAnchors.indexOf('>', safePos);
        safePos = nextClose >= 0 ? nextClose + 1 : lastOpen;
      }
      htmlWithAnchors =
        htmlWithAnchors.slice(0, safePos) +
        `<a id="suye-fp-${ins.fp}"></a>` +
        htmlWithAnchors.slice(safePos);
    }
  }

  // Split HTML stream on <mbp:pagebreak/> and rewrite embedded images & filepos attributes
  const normalizedHtml = htmlWithAnchors
    .replace(/<mbp:pagebreak\s*\/?>/gi, '<!--SUYE_PAGEBREAK-->')
    .replace(/\bfilepos=["']?0*(\d+)["']?/gi, (_, fpStr) => `href="#suye-fp-${Number(fpStr)}"`)
    .replace(/<img([^>]*?)recindex=["']?(\d+)["']?([^>]*)>/gi, (_, before, numStr, after) => {
      const recIdx = parseInt(numStr, 10);
      const url = imageMap.get(recIdx);
      if (!url) return '';
      const cleanedBefore = String(before).replace(/\s+src=["'][^"']*["']/gi, '');
      const cleanedAfter = String(after).replace(/\s+src=["'][^"']*["']/gi, '');
      return `<img${cleanedBefore} src="${url}"${cleanedAfter}>`;
    })
    .replace(/kindle:embed:([0-9a-fA-F]+)(?:\?[^"'\s>]*)?/gi, (match, hexStr) => {
      const recIdx = parseInt(hexStr, 16);
      return imageMap.get(recIdx) || match;
    });

  const rawParts = normalizedHtml.split('<!--SUYE_PAGEBREAK-->').filter((p) => p.trim().length > 0);
  const partsToRender = rawParts.length > 0 ? rawParts : [normalizedHtml];

  const chapters: TextChapter[] = [];

  for (let i = 0; i < partsToRender.length; i++) {
    const clean = DOMPurify.sanitize(partsToRender[i], {
      USE_PROFILES: { html: true },
      ADD_ATTR: ['id', 'name', 'src', 'alt', 'data-suye-unit', 'data-suye-anchor'],
      ALLOWED_URI_REGEXP:
        /^(?:(?:(?:f|ht)tps?|mailto|tel|callto|sms|cid|xmpp|matrix|blob):|data:image\/|[^a-z]|[a-z+.-]+(?:[^a-z+.\-:]|$))/i,
    });
    const doc = new DOMParser().parseFromString(`<div>${clean}</div>`, 'text/html');
    const root = doc.body.firstElementChild as HTMLElement | null;
    if (!root) continue;

    root.querySelectorAll('a[name]').forEach((a) => {
      const nameAttr = a.getAttribute('name')?.trim();
      if (nameAttr && !a.id) {
        a.id = nameAttr;
      }
    });

    const plainText = (root.textContent || '').replace(/\s+\n/g, '\n').trim();
    if (!plainText && !root.querySelector('img')) continue;

    const firstHeading = root.querySelector('h1, h2, h3, strong, b')?.textContent?.trim();
    const chTitle =
      firstHeading && firstHeading.length <= 48
        ? firstHeading
        : `第 ${chapters.length + 1} 节`;

    const chIdx = chapters.length;
    chapters.push({
      id: `mobi-ch-${chIdx}`,
      title: chTitle,
      html: root.innerHTML,
      text: plainText,
    });
  }

  // Fallback chunking if the MOBI had no pagebreak tags and is a single huge HTML stream
  if (chapters.length === 1 && chapters[0].text.length > 18000) {
    const doc = new DOMParser().parseFromString(`<div>${chapters[0].html}</div>`, 'text/html');
    const blocks = Array.from(doc.body.firstElementChild?.children || []);
    if (blocks.length > 10) {
      const splitChapters: TextChapter[] = [];
      let bucketHtml = '';
      let bucketText = '';
      let currentTitle = chapters[0].title;
      let secNum = 1;
      for (const el of blocks) {
        const isMajorHeading = /^H[12]$/.test(el.tagName);
        if ((isMajorHeading && bucketText.length > 600) || bucketText.length > 9000) {
          splitChapters.push({
            id: `mobi-sec-${secNum}`,
            title: currentTitle || `第 ${secNum} 节`,
            html: bucketHtml,
            text: bucketText.trim(),
          });
          secNum++;
          currentTitle = isMajorHeading
            ? (el.textContent?.trim() || `第 ${secNum} 节`)
            : `第 ${secNum} 节`;
          bucketHtml = '';
          bucketText = '';
        }
        bucketHtml += el.outerHTML;
        bucketText += (el.textContent || '') + '\n';
      }
      if (bucketText.trim()) {
        splitChapters.push({
          id: `mobi-sec-${secNum}`,
          title: currentTitle || `第 ${secNum} 节`,
          html: bucketHtml,
          text: bucketText.trim(),
        });
      }
      if (splitChapters.length > 1) {
        chapters.splice(0, chapters.length, ...splitChapters);
      }
    }
  }

  // Pass 2 on finalized chapters: index all element anchors, rewrite internal TOC links, and build aligned outline
  const anchorToUnit = new Map<string, number>();
  const chapterDocs: HTMLElement[] = [];
  const outline: OutlineItem[] = [];

  for (let chIdx = 0; chIdx < chapters.length; chIdx++) {
    const doc = new DOMParser().parseFromString(`<div>${chapters[chIdx].html}</div>`, 'text/html');
    const root = doc.body.firstElementChild as HTMLElement;
    root.querySelectorAll('[id]').forEach((el) => {
      if (el.id && !anchorToUnit.has(el.id)) {
        anchorToUnit.set(el.id, chIdx);
      }
    });
    root.querySelectorAll('a[name]').forEach((el) => {
      const nm = el.getAttribute('name')?.trim();
      if (nm) {
        if (!el.id) el.id = nm;
        if (!anchorToUnit.has(nm)) anchorToUnit.set(nm, chIdx);
      }
    });
    root.querySelectorAll('h1, h2, h3').forEach((h, hIdx) => {
      const t = (h.textContent || '').trim();
      if (!t) return;
      const anchorId = h.id || `mobi-h-${chIdx}-${hIdx}`;
      h.id = anchorId;
      anchorToUnit.set(anchorId, chIdx);
      outline.push({
        id: `${chIdx}-${hIdx}-${anchorId}`,
        title: t,
        level: Number(h.tagName.slice(1)),
        unitIndex: chIdx,
        anchorId,
      });
    });
    chapterDocs.push(root);
  }

  for (let chIdx = 0; chIdx < chapters.length; chIdx++) {
    const root = chapterDocs[chIdx];
    root.querySelectorAll('a[href]').forEach((a) => {
      const href = (a.getAttribute('href') || '').trim();
      if (!href.startsWith('#') || href.length <= 1) return;
      const frag = decodeURIComponent(href.slice(1));
      const targetUnit = anchorToUnit.get(frag) ?? chIdx;
      a.setAttribute('data-suye-unit', String(targetUnit));
      a.setAttribute('data-suye-anchor', frag);
    });
    chapters[chIdx] = {
      ...chapters[chIdx],
      html: root.innerHTML,
    };
  }

  const finalOutline =
    outline.length > 0
      ? outline
      : chapters.map((ch, idx) => ({
          id: ch.id,
          title: ch.title,
          level: 1,
          unitIndex: idx,
        }));

  return {
    format: targetFormat,
    title: header.title,
    author: header.author,
    outline: finalOutline,
    chapters,
    plainTextChunks: chapters.map((ch, idx) => ({
      unitIndex: idx,
      label: ch.title,
      text: ch.text,
    })),
    cleanup: () => {
      blobUrls.forEach((u) => URL.revokeObjectURL(u));
    },
  };
}
