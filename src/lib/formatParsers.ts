import DOMPurify from 'dompurify';
import JSZip from 'jszip';
import mammoth from 'mammoth';
import { marked } from 'marked';
import * as pdfjsLib from 'pdfjs-dist';
import * as XLSX from 'xlsx';
import { parseMobiOrAzw3 } from './mobiParser';
import { getSampleComicDocument, SAMPLE_CONTENTS } from './sampleLibrary';
import type {
  BookRecord,
  DocumentFormat,
  OutlineItem,
  ParsedDocument,
  PlainTextChunk,
  SheetData,
  TextChapter,
} from '../types/reader';

pdfjsLib.GlobalWorkerOptions.workerSrc = new URL(
  'pdfjs-dist/build/pdf.worker.min.mjs',
  import.meta.url
).toString();

const CODE_EXTENSIONS = new Set([
  'xml',
  'yaml',
  'yml',
  'js',
  'jsx',
  'ts',
  'tsx',
  'py',
  'java',
  'kt',
  'kts',
  'rs',
  'go',
  'c',
  'cpp',
  'h',
  'hpp',
  'css',
  'scss',
  'sql',
  'sh',
  'bash',
  'toml',
  'ini',
  'conf',
  'gradle',
  'properties',
]);

export function getFileExtension(filename: string): string {
  const parts = filename.toLowerCase().split('.');
  return parts.length > 1 ? parts[parts.length - 1] : '';
}

export function detectDocumentFormat(filename: string): DocumentFormat | null {
  const ext = getFileExtension(filename);
  if (ext === 'pdf') return 'pdf';
  if (ext === 'epub') return 'epub';
  if (ext === 'mobi' || ext === 'prc') return 'mobi';
  if (ext === 'azw3' || ext === 'azw') return 'azw3';
  if (ext === 'docx') return 'docx';
  if (ext === 'xlsx' || ext === 'xls') return 'xlsx';
  if (ext === 'csv' || ext === 'tsv') return 'csv';
  if (ext === 'cbz') return 'cbz';
  if (['png', 'jpg', 'jpeg', 'webp', 'gif', 'svg', 'bmp'].includes(ext)) return 'image';
  if (ext === 'md' || ext === 'markdown') return 'markdown';
  if (ext === 'txt' || ext === 'log') return 'txt';
  if (ext === 'html' || ext === 'htm') return 'html';
  if (ext === 'json') return 'json';
  if (CODE_EXTENSIONS.has(ext)) return 'code';
  return null;
}

export function formatLabel(format: DocumentFormat, ext?: string): string {
  switch (format) {
    case 'pdf':
      return 'PDF';
    case 'epub':
      return 'EPUB';
    case 'mobi':
      return 'MOBI';
    case 'azw3':
      return 'AZW3';
    case 'docx':
      return 'DOCX';
    case 'xlsx':
      return 'XLSX';
    case 'csv':
      return ext?.toUpperCase() || 'CSV';
    case 'cbz':
      return 'CBZ';
    case 'image':
      return ext?.toUpperCase() || '图像';
    case 'markdown':
      return 'Markdown';
    case 'txt':
      return 'TXT';
    case 'html':
      return 'HTML';
    case 'json':
      return 'JSON';
    case 'code':
      return ext ? ext.toUpperCase() : '代码';
  }
}

export function decodeTextSmart(buffer: ArrayBuffer): string {
  const utf8 = new TextDecoder('utf-8', { fatal: false }).decode(buffer);
  const replacementCount = (utf8.match(/\uFFFD/g) || []).length;
  if (replacementCount > 3) {
    try {
      return new TextDecoder('gb18030', { fatal: false }).decode(buffer);
    } catch {
      return utf8;
    }
  }
  return utf8;
}

function escapeHtml(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

const SAFE_READER_URI_REGEX =
  /^(?:(?:(?:f|ht)tps?|mailto|tel|callto|sms|cid|xmpp|matrix|blob):|data:image\/|[^a-z]|[a-z+.-]+(?:[^a-z+.\-:]|$))/i;

function decodeUriSafe(value: string): string {
  try {
    return decodeURIComponent(value);
  } catch {
    return value;
  }
}

function guessImageMime(path: string): string {
  const lower = path.toLowerCase();
  if (lower.endsWith('.png')) return 'image/png';
  if (lower.endsWith('.webp')) return 'image/webp';
  if (lower.endsWith('.gif')) return 'image/gif';
  if (lower.endsWith('.bmp')) return 'image/bmp';
  if (lower.endsWith('.svg')) return 'image/svg+xml';
  return 'image/jpeg';
}

function extractHeadingsFromHtml(
  html: string,
  unitIndex: number
): { sanitizedHtml: string; outline: OutlineItem[]; plainText: string } {
  const clean = DOMPurify.sanitize(html, {
    USE_PROFILES: { html: true },
    ADD_ATTR: ['target', 'id', 'name', 'src', 'alt', 'data-suye-unit', 'data-suye-anchor'],
    ALLOWED_URI_REGEXP: SAFE_READER_URI_REGEX,
  });
  const doc = new DOMParser().parseFromString(`<div>${clean}</div>`, 'text/html');
  const root = doc.body.firstElementChild as HTMLElement | null;
  if (!root) {
    return { sanitizedHtml: clean, outline: [], plainText: '' };
  }

  root.querySelectorAll('a[name]').forEach((a) => {
    const nameAttr = a.getAttribute('name')?.trim();
    if (nameAttr && !a.id) {
      a.id = nameAttr;
    }
  });

  root.querySelectorAll('a[href]').forEach((a) => {
    if (a.hasAttribute('data-suye-unit')) return;
    const rawHref = (a.getAttribute('href') || '').trim();
    if (rawHref.startsWith('#') && rawHref.length > 1) {
      a.setAttribute('data-suye-unit', String(unitIndex));
      a.setAttribute('data-suye-anchor', decodeUriSafe(rawHref.slice(1)));
    }
  });

  const outline: OutlineItem[] = [];
  const headings = root.querySelectorAll('h1, h2, h3, h4');
  headings.forEach((el, idx) => {
    const title = (el.textContent || '').trim();
    if (!title) return;
    const anchorId = el.id || `heading-${unitIndex}-${idx}`;
    el.id = anchorId;
    outline.push({
      id: `${unitIndex}-${idx}-${anchorId}`,
      title,
      level: Number(el.tagName.slice(1)),
      unitIndex,
      anchorId,
    });
  });

  const plainText = (root.textContent || '').replace(/\s+\n/g, '\n').trim();
  return {
    sanitizedHtml: root.innerHTML,
    outline,
    plainText,
  };
}

function parseCsvRows(raw: string, delimiter = ','): SheetData {
  const rows: string[][] = [];
  let row: string[] = [];
  let cell = '';
  let inQuotes = false;

  for (let i = 0; i < raw.length; i++) {
    const ch = raw[i];
    const next = raw[i + 1];
    if (ch === '"') {
      if (inQuotes && next === '"') {
        cell += '"';
        i++;
      } else {
        inQuotes = !inQuotes;
      }
    } else if (ch === delimiter && !inQuotes) {
      row.push(cell.trim());
      cell = '';
    } else if ((ch === '\n' || ch === '\r') && !inQuotes) {
      if (ch === '\r' && next === '\n') i++;
      row.push(cell.trim());
      if (row.some((c) => c.length > 0)) {
        rows.push(row);
      }
      row = [];
      cell = '';
    } else {
      cell += ch;
    }
  }
  if (cell.length > 0 || row.length > 0) {
    row.push(cell.trim());
    if (row.some((c) => c.length > 0)) {
      rows.push(row);
    }
  }

  const headers = rows[0] || [];
  const body = rows.slice(1);
  return {
    name: '主数据表',
    headers,
    rows: body,
  };
}

function splitTxtIntoChapters(raw: string, fallbackTitle: string): TextChapter[] {
  const normalized = raw.replace(/\r\n/g, '\n');
  const lines = normalized.split('\n');
  const chapterRegex = /^\s*(第[零一二三四五六七八九十百千万\d]+[章节回卷集篇部].*|Chapter\s+\d+.*|CHAPTER\s+\d+.*|序[章言]?|楔子|尾声|后记)\s*$/;

  const chapters: { title: string; lines: string[] }[] = [];
  let current: { title: string; lines: string[] } = { title: fallbackTitle, lines: [] };

  for (const line of lines) {
    if (chapterRegex.test(line) && line.trim().length <= 45) {
      if (current.lines.some((l) => l.trim().length > 0)) {
        chapters.push(current);
      }
      current = { title: line.trim(), lines: [] };
    } else {
      current.lines.push(line);
    }
  }
  if (current.lines.some((l) => l.trim().length > 0) || chapters.length === 0) {
    chapters.push(current);
  }

  // If no chapter headings matched and file is very long, split every ~6000 chars for smooth reading
  if (chapters.length === 1 && normalized.length > 10000) {
    const paragraphs = normalized.split(/\n{2,}/);
    const chunked: TextChapter[] = [];
    let buf: string[] = [];
    let bufLen = 0;
    let idx = 1;
    for (const para of paragraphs) {
      buf.push(para);
      bufLen += para.length;
      if (bufLen >= 6000) {
        const text = buf.join('\n\n');
        const html = `<h2>第 ${idx} 节</h2>` + buf.map((p) => `<p>${escapeHtml(p).replace(/\n/g, '<br/>')}</p>`).join('');
        chunked.push({ id: `sec-${idx}`, title: `第 ${idx} 节`, html, text });
        buf = [];
        bufLen = 0;
        idx++;
      }
    }
    if (buf.length > 0) {
      const text = buf.join('\n\n');
      const html = `<h2>第 ${idx} 节</h2>` + buf.map((p) => `<p>${escapeHtml(p).replace(/\n/g, '<br/>')}</p>`).join('');
      chunked.push({ id: `sec-${idx}`, title: `第 ${idx} 节`, html, text });
    }
    return chunked;
  }

  return chapters.map((ch, idx) => {
    const paragraphs = ch.lines
      .join('\n')
      .split(/\n{2,}/)
      .map((p) => p.trim())
      .filter(Boolean);
    const bodyParagraphs = paragraphs.length > 0 ? paragraphs : ch.lines.map((l) => l.trim()).filter(Boolean);
    const html =
      `<h1>${escapeHtml(ch.title)}</h1>` +
      bodyParagraphs.map((p) => `<p>${escapeHtml(p).replace(/\n/g, '<br/>')}</p>`).join('');
    const text = `${ch.title}\n\n${bodyParagraphs.join('\n\n')}`;
    return {
      id: `txt-ch-${idx}`,
      title: ch.title,
      html,
      text,
    };
  });
}

function resolveZipPath(basePath: string, relativePath: string): string {
  const cleanRel = relativePath.split('#')[0];
  if (!basePath.includes('/')) return cleanRel.replace(/^\.\//, '');
  const baseParts = basePath.split('/');
  baseParts.pop();
  for (const part of cleanRel.split('/')) {
    if (part === '.' || part === '') continue;
    if (part === '..') baseParts.pop();
    else baseParts.push(part);
  }
  return baseParts.join('/');
}

async function parseEpub(buffer: ArrayBuffer, fallbackTitle: string): Promise<ParsedDocument> {
  const zip = await JSZip.loadAsync(buffer);
  const blobUrls: string[] = [];

  const containerFile = zip.file('META-INF/container.xml');
  if (!containerFile) {
    throw new Error('EPUB 文件缺少 META-INF/container.xml，无法识别书籍结构。');
  }
  const containerXml = await containerFile.async('string');
  const containerDoc = new DOMParser().parseFromString(containerXml, 'application/xml');
  const opfPath =
    containerDoc.querySelector('rootfile')?.getAttribute('full-path') || 'OEBPS/content.opf';

  const opfFile = zip.file(opfPath);
  if (!opfFile) {
    throw new Error('未找到 EPUB 的 OPF 目录清单文件。');
  }
  const opfXml = await opfFile.async('string');
  const opfDoc = new DOMParser().parseFromString(opfXml, 'application/xml');

  const titleEl = opfDoc.getElementsByTagNameNS('*', 'title')[0] || opfDoc.querySelector('title');
  const authorEl = opfDoc.getElementsByTagNameNS('*', 'creator')[0] || opfDoc.querySelector('creator');
  const title = titleEl?.textContent?.trim() || fallbackTitle;
  const author = authorEl?.textContent?.trim() || '未知作者';

  const manifestMap = new Map<string, { href: string; mediaType: string; properties: string }>();
  opfDoc.querySelectorAll('manifest > item').forEach((item) => {
    const id = item.getAttribute('id');
    const href = item.getAttribute('href');
    const mediaType = item.getAttribute('media-type') || '';
    const properties = item.getAttribute('properties') || '';
    if (id && href) {
      manifestMap.set(id, {
        href: resolveZipPath(opfPath, decodeUriSafe(href)),
        mediaType,
        properties,
      });
    }
  });

  // Preload image resources as Blob URLs (manifest entries + fallback ZIP image scan)
  const assetUrlMap = new Map<string, string>();
  const lowerAssetUrlMap = new Map<string, string>();
  const basenameAssetMap = new Map<string, string>();

  const registerAssetUrl = (path: string, url: string) => {
    assetUrlMap.set(path, url);
    lowerAssetUrlMap.set(path.toLowerCase(), url);
    const base = path.split('/').pop()?.toLowerCase();
    if (base && !basenameAssetMap.has(base)) {
      basenameAssetMap.set(base, url);
    }
  };

  for (const [, item] of manifestMap.entries()) {
    const isImageItem =
      item.mediaType.startsWith('image/') ||
      /\.(png|jpe?g|webp|gif|bmp|svg)$/i.test(item.href);
    if (isImageItem) {
      const entry =
        zip.file(item.href) ||
        Object.values(zip.files).find(
          (f) => !f.dir && f.name.toLowerCase() === item.href.toLowerCase()
        );
      if (entry) {
        const imgBlob = await entry.async('blob');
        const mime = item.mediaType.startsWith('image/')
          ? item.mediaType
          : guessImageMime(entry.name);
        const typedBlob = new Blob([imgBlob], { type: mime });
        const url = URL.createObjectURL(typedBlob);
        blobUrls.push(url);
        registerAssetUrl(item.href, url);
        if (entry.name !== item.href) registerAssetUrl(entry.name, url);
      }
    }
  }

  for (const entry of Object.values(zip.files)) {
    if (
      !entry.dir &&
      /\.(png|jpe?g|webp|gif|bmp|svg)$/i.test(entry.name) &&
      !assetUrlMap.has(entry.name) &&
      !lowerAssetUrlMap.has(entry.name.toLowerCase())
    ) {
      const imgBlob = await entry.async('blob');
      const typedBlob = new Blob([imgBlob], { type: guessImageMime(entry.name) });
      const url = URL.createObjectURL(typedBlob);
      blobUrls.push(url);
      registerAssetUrl(entry.name, url);
    }
  }

  const lookupImageUrl = (baseHref: string, rawSrc: string | null): string | null => {
    if (!rawSrc) return null;
    const trimmed = rawSrc.trim();
    if (!trimmed) return null;
    if (/^(data:image\/|https?:|blob:)/i.test(trimmed)) return trimmed;
    const decoded = decodeUriSafe(trimmed);
    const resolved = resolveZipPath(baseHref, decoded);
    const byExact = assetUrlMap.get(resolved) || lowerAssetUrlMap.get(resolved.toLowerCase());
    if (byExact) return byExact;
    const relNoLead = decoded.split('#')[0].replace(/^\.?\/+/, '').toLowerCase();
    if (lowerAssetUrlMap.has(relNoLead)) return lowerAssetUrlMap.get(relNoLead)!;
    const base = relNoLead.split('/').pop();
    return base ? basenameAssetMap.get(base) || null : null;
  };

  const spineIds: string[] = [];
  opfDoc.querySelectorAll('spine > itemref').forEach((ref) => {
    const idref = ref.getAttribute('idref');
    if (idref) spineIds.push(idref);
  });

  const chapters: TextChapter[] = [];
  const hrefToChapterIndex = new Map<string, number>();
  const basenameToChapterIndex = new Map<string, number>();

  interface PendingEpubChapter {
    href: string;
    parsedHtml: Document;
    headingText: string;
    plainText: string;
    unitIndex: number;
  }
  const pendingChapters: PendingEpubChapter[] = [];

  // Pass 1: Decode spine entries, resolve images, and populate complete href -> unitIndex map
  for (let i = 0; i < spineIds.length; i++) {
    const item = manifestMap.get(spineIds[i]);
    if (!item) continue;
    const fileEntry =
      zip.file(item.href) ||
      Object.values(zip.files).find(
        (f) => !f.dir && f.name.toLowerCase() === item.href.toLowerCase()
      );
    if (!fileEntry) continue;
    const rawHtml = await fileEntry.async('string');
    const parsedHtml = new DOMParser().parseFromString(rawHtml, 'text/html');

    // Convert <svg> wrappers containing <image> (common for EPUB covers & full-page art) into standard <img>
    parsedHtml.querySelectorAll('svg').forEach((svgEl) => {
      const svgImg = svgEl.querySelector('image');
      if (!svgImg) return;
      const srcAttr =
        svgImg.getAttribute('xlink:href') ||
        svgImg.getAttribute('href') ||
        svgImg.getAttribute('src');
      const resolvedUrl = lookupImageUrl(item.href, srcAttr);
      if (resolvedUrl) {
        const replacement = parsedHtml.createElement('img');
        replacement.setAttribute('src', resolvedUrl);
        replacement.setAttribute('alt', svgEl.getAttribute('aria-label') || '书籍插图');
        svgEl.replaceWith(replacement);
      }
    });

    // Rewrite embedded image URLs
    parsedHtml.querySelectorAll('img, image').forEach((imgEl) => {
      const srcAttr =
        imgEl.getAttribute('src') ||
        imgEl.getAttribute('xlink:href') ||
        imgEl.getAttribute('href') ||
        imgEl.getAttribute('data-src');
      const resolvedUrl = lookupImageUrl(item.href, srcAttr);
      if (resolvedUrl) {
        imgEl.setAttribute('src', resolvedUrl);
      }
    });

    const plainText = (parsedHtml.body?.textContent || '').replace(/\s+\n/g, '\n').trim();
    const hasImg = Boolean(parsedHtml.body?.querySelector('img'));
    if (plainText.length === 0 && !hasImg) continue;

    const unitIndex = pendingChapters.length;
    const headingText =
      parsedHtml.querySelector('h1, h2, h3, title')?.textContent?.trim() || `第 ${unitIndex + 1} 章`;

    hrefToChapterIndex.set(item.href, unitIndex);
    hrefToChapterIndex.set(item.href.toLowerCase(), unitIndex);
    const baseName = item.href.split('/').pop()?.toLowerCase();
    if (baseName && !basenameToChapterIndex.has(baseName)) {
      basenameToChapterIndex.set(baseName, unitIndex);
    }

    pendingChapters.push({
      href: item.href,
      parsedHtml,
      headingText,
      plainText,
      unitIndex,
    });
  }

  const resolveChapterHref = (
    baseHref: string,
    rawHref: string | null,
    fallbackUnitIndex?: number
  ): { unitIndex: number; anchorId?: string } | null => {
    if (!rawHref) return null;
    const trimmed = rawHref.trim();
    if (!trimmed || /^(https?:|mailto:|tel:|javascript:)/i.test(trimmed)) return null;
    const hashIdx = trimmed.indexOf('#');
    const pathPart = hashIdx >= 0 ? trimmed.slice(0, hashIdx) : trimmed;
    const fragPart = hashIdx >= 0 ? decodeUriSafe(trimmed.slice(hashIdx + 1)) : '';
    const anchorId = fragPart || undefined;

    if (!pathPart) {
      if (fallbackUnitIndex !== undefined) {
        return { unitIndex: fallbackUnitIndex, anchorId };
      }
      return null;
    }

    const decodedPath = decodeUriSafe(pathPart);
    const resolved = resolveZipPath(baseHref, decodedPath);
    const direct =
      hrefToChapterIndex.get(resolved) ?? hrefToChapterIndex.get(resolved.toLowerCase());
    if (direct !== undefined) {
      return { unitIndex: direct, anchorId };
    }
    const noLead = decodedPath.replace(/^\.?\/+/, '').toLowerCase();
    if (hrefToChapterIndex.has(noLead)) {
      return { unitIndex: hrefToChapterIndex.get(noLead)!, anchorId };
    }
    const base = noLead.split('/').pop();
    if (base && basenameToChapterIndex.has(base)) {
      return { unitIndex: basenameToChapterIndex.get(base)!, anchorId };
    }
    return null;
  };

  // Pass 2: Rewrite internal <a> links into data-suye-unit/data-suye-anchor & finalize chapters
  const fallbackHeadingsOutline: OutlineItem[] = [];
  for (const ch of pendingChapters) {
    ch.parsedHtml.querySelectorAll('a[href]').forEach((aEl) => {
      const target = resolveChapterHref(ch.href, aEl.getAttribute('href'), ch.unitIndex);
      if (target) {
        aEl.setAttribute('data-suye-unit', String(target.unitIndex));
        if (target.anchorId) {
          aEl.setAttribute('data-suye-anchor', target.anchorId);
          aEl.setAttribute('href', `#${target.anchorId}`);
        } else {
          aEl.setAttribute('href', `#suye-unit-${target.unitIndex}`);
        }
        aEl.removeAttribute('target');
      }
    });

    const bodyHtml = ch.parsedHtml.body?.innerHTML || '';
    const { sanitizedHtml, outline: chHeadings, plainText } = extractHeadingsFromHtml(
      bodyHtml,
      ch.unitIndex
    );
    fallbackHeadingsOutline.push(...chHeadings);

    chapters.push({
      id: `epub-ch-${ch.unitIndex}`,
      title: ch.headingText,
      html: sanitizedHtml,
      text: plainText || ch.plainText,
    });
  }

  // Parse TOC (EPUB 3 nav or EPUB 2 toc.ncx) preserving hierarchy levels & anchorIds
  const outline: OutlineItem[] = [];
  const navItem = Array.from(manifestMap.values()).find((m) => m.properties.includes('nav'));
  if (navItem && zip.file(navItem.href)) {
    const navHtml = await zip.file(navItem.href)!.async('string');
    const navDoc = new DOMParser().parseFromString(navHtml, 'text/html');
    const tocNav = navDoc.querySelector('nav[epub\\:type="toc"], nav#toc, nav');
    if (tocNav) {
      let navIdx = 0;
      const walkNavList = (listEl: Element, level: number) => {
        Array.from(listEl.children).forEach((child) => {
          if (child.tagName.toLowerCase() !== 'li') return;
          const anchor = Array.from(child.children).find(
            (c) => c.tagName.toLowerCase() === 'a'
          ) || child.querySelector(':scope > span > a, :scope > a');
          if (anchor) {
            const label = (anchor.textContent || '').trim();
            const href = anchor.getAttribute('href');
            const target = resolveChapterHref(navItem.href, href);
            if (label && target) {
              outline.push({
                id: `toc-${navIdx++}`,
                title: label,
                level: Math.min(3, level),
                unitIndex: target.unitIndex,
                anchorId: target.anchorId,
              });
            }
          }
          Array.from(child.children).forEach((sub) => {
            const tag = sub.tagName.toLowerCase();
            if (tag === 'ol' || tag === 'ul') {
              walkNavList(sub, level + 1);
            }
          });
        });
      };
      const topLists = Array.from(tocNav.children).filter((c) => {
        const t = c.tagName.toLowerCase();
        return t === 'ol' || t === 'ul';
      });
      if (topLists.length > 0) {
        topLists.forEach((l) => walkNavList(l, 1));
      } else {
        tocNav.querySelectorAll('a').forEach((a, idx) => {
          const label = (a.textContent || '').trim();
          const target = resolveChapterHref(navItem.href, a.getAttribute('href'));
          if (label && target) {
            outline.push({
              id: `toc-${idx}`,
              title: label,
              level: 1,
              unitIndex: target.unitIndex,
              anchorId: target.anchorId,
            });
          }
        });
      }
    }
  } else {
    const ncxItem = Array.from(manifestMap.values()).find(
      (m) => m.mediaType.includes('ncx') || m.href.toLowerCase().endsWith('.ncx')
    );
    if (ncxItem && zip.file(ncxItem.href)) {
      const ncxXml = await zip.file(ncxItem.href)!.async('string');
      const ncxDoc = new DOMParser().parseFromString(ncxXml, 'application/xml');
      let ncxIdx = 0;
      const walkNavPoint = (pt: Element, level: number) => {
        const labelEl = Array.from(pt.children).find(
          (c) => c.localName === 'navLabel'
        )?.querySelector('text');
        const contentEl = Array.from(pt.children).find((c) => c.localName === 'content');
        const label = labelEl?.textContent?.trim();
        const src = contentEl?.getAttribute('src') || null;
        const target = resolveChapterHref(ncxItem.href, src);
        if (label && target) {
          outline.push({
            id: `ncx-${ncxIdx++}`,
            title: label,
            level: Math.min(3, level),
            unitIndex: target.unitIndex,
            anchorId: target.anchorId,
          });
        }
        Array.from(pt.children)
          .filter((c) => c.localName === 'navPoint')
          .forEach((childPt) => walkNavPoint(childPt, level + 1));
      };
      const navMap = ncxDoc.querySelector('navMap');
      if (navMap) {
        Array.from(navMap.children)
          .filter((c) => c.localName === 'navPoint')
          .forEach((pt) => walkNavPoint(pt, 1));
      }
    }
  }

  const finalOutline =
    outline.length > 0
      ? outline
      : fallbackHeadingsOutline.length > 0
      ? fallbackHeadingsOutline
      : chapters.map((ch, idx) => ({
          id: `ch-${idx}`,
          title: ch.title,
          level: 1,
          unitIndex: idx,
        }));

  return {
    format: 'epub',
    title,
    author,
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

async function parsePdf(buffer: ArrayBuffer, fallbackTitle: string): Promise<ParsedDocument> {
  const data = new Uint8Array(buffer.slice(0));
  const loadingTask = pdfjsLib.getDocument({ data });
  const pdfProxy = await loadingTask.promise;

  let title = fallbackTitle;
  let author = 'PDF 文档';
  try {
    const meta = await pdfProxy.getMetadata();
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const info = (meta?.info || {}) as Record<string, any>;
    if (info.Title && String(info.Title).trim()) title = String(info.Title).trim();
    if (info.Author && String(info.Author).trim()) author = String(info.Author).trim();
  } catch {
    // ignore metadata errors
  }

  const outline: OutlineItem[] = [];
  try {
    const rawOutline = await pdfProxy.getOutline();
    if (Array.isArray(rawOutline)) {
      // eslint-disable-next-line @typescript-eslint/no-explicit-any
      const walkOutline = async (items: any[], level: number) => {
        for (let i = 0; i < items.length; i++) {
          const item = items[i];
          let pageIdx = 0;
          try {
            if (typeof item.dest === 'string') {
              const dest = await pdfProxy.getDestination(item.dest);
              if (dest && dest[0]) pageIdx = await pdfProxy.getPageIndex(dest[0]);
            } else if (Array.isArray(item.dest) && item.dest[0]) {
              pageIdx = await pdfProxy.getPageIndex(item.dest[0]);
            }
          } catch {
            pageIdx = 0;
          }
          outline.push({
            id: `pdf-out-${level}-${i}-${pageIdx}`,
            title: item.title || `第 ${pageIdx + 1} 页`,
            level,
            unitIndex: pageIdx,
          });
          if (Array.isArray(item.items) && item.items.length > 0 && level < 3) {
            await walkOutline(item.items, level + 1);
          }
        }
      };
      await walkOutline(rawOutline, 1);
    }
  } catch {
    // ignore outline errors
  }

  const plainTextChunks: PlainTextChunk[] = [];
  const maxPagesToIndex = Math.min(pdfProxy.numPages, 120);
  for (let p = 1; p <= maxPagesToIndex; p++) {
    try {
      const page = await pdfProxy.getPage(p);
      const textContent = await page.getTextContent();
      // eslint-disable-next-line @typescript-eslint/no-explicit-any
      const text = textContent.items.map((it: any) => it.str || '').join(' ').replace(/\s+/g, ' ').trim();
      plainTextChunks.push({
        unitIndex: p - 1,
        label: `第 ${p} 页`,
        text,
      });
    } catch {
      plainTextChunks.push({ unitIndex: p - 1, label: `第 ${p} 页`, text: '' });
    }
  }

  if (outline.length === 0) {
    for (let p = 1; p <= pdfProxy.numPages; p++) {
      outline.push({ id: `pdf-p-${p}`, title: `第 ${p} 页`, level: 1, unitIndex: p - 1 });
    }
  }

  return {
    format: 'pdf',
    title,
    author,
    outline,
    plainTextChunks,
    pdfProxy,
    cleanup: () => {
      try {
        loadingTask.destroy();
      } catch {
        // ignore
      }
    },
  };
}

export async function parseBookDocument(
  book: BookRecord,
  buffer?: ArrayBuffer
): Promise<ParsedDocument> {
  // Handle built-in sample documents
  if (book.isSample && book.sampleKey) {
    if (book.sampleKey === 'tea-comic') {
      return getSampleComicDocument();
    }
    const sample = SAMPLE_CONTENTS[book.sampleKey];
    if (sample) {
      const encoder = new TextEncoder();
      const sampleBuf = encoder.encode(sample.raw).buffer;
      return parseBookDocument({ ...book, isSample: false }, sampleBuf);
    }
  }

  if (!buffer) {
    throw new Error('未能读取到本地文档数据，请重新导入该文件。');
  }

  switch (book.format) {
    case 'pdf':
      return parsePdf(buffer, book.title);

    case 'epub':
      return parseEpub(buffer, book.title);

    case 'mobi':
    case 'azw3':
      return parseMobiOrAzw3(buffer, book.title, book.format);

    case 'docx': {
      const result = await mammoth.convertToHtml({ arrayBuffer: buffer });
      const { sanitizedHtml, outline, plainText } = extractHeadingsFromHtml(result.value, 0);
      return {
        format: 'docx',
        title: book.title,
        author: book.author,
        outline:
          outline.length > 0
            ? outline
            : [{ id: 'docx-start', title: book.title, level: 1, unitIndex: 0 }],
        chapters: [
          {
            id: 'docx-body',
            title: book.title,
            html: sanitizedHtml,
            text: plainText,
          },
        ],
        plainTextChunks: [{ unitIndex: 0, label: '全文', text: plainText }],
      };
    }

    case 'xlsx': {
      const workbook = XLSX.read(buffer, { type: 'array' });
      const sheets: SheetData[] = workbook.SheetNames.map((name) => {
        const ws = workbook.Sheets[name];
        const matrix = XLSX.utils.sheet_to_json(ws, { header: 1, defval: '' }) as unknown[][];
        const stringRows = matrix.map((r) => r.map((cell) => String(cell ?? '')));
        const headers = stringRows[0] || [];
        const rows = stringRows.slice(1);
        return { name, headers, rows };
      });
      return {
        format: 'xlsx',
        title: book.title,
        author: book.author,
        sheets,
        outline: sheets.map((s, idx) => ({
          id: `sheet-${idx}`,
          title: s.name,
          level: 1,
          unitIndex: idx,
        })),
        plainTextChunks: sheets.map((s, idx) => ({
          unitIndex: idx,
          label: s.name,
          text: [s.headers.join(' · '), ...s.rows.map((r) => r.join(' · '))].join('\n'),
        })),
      };
    }

    case 'csv': {
      const raw = decodeTextSmart(buffer);
      const delimiter = book.extension === 'tsv' ? '\t' : ',';
      const sheet = parseCsvRows(raw, delimiter);
      return {
        format: 'csv',
        title: book.title,
        author: book.author,
        sheets: [sheet],
        outline: [{ id: 'csv-0', title: sheet.name, level: 1, unitIndex: 0 }],
        plainTextChunks: [
          {
            unitIndex: 0,
            label: sheet.name,
            text: [sheet.headers.join('，'), ...sheet.rows.map((r) => r.join('，'))].join('\n'),
          },
        ],
      };
    }

    case 'cbz': {
      const zip = await JSZip.loadAsync(buffer);
      const imageEntries = Object.values(zip.files)
        .filter(
          (f) =>
            !f.dir &&
            !f.name.includes('__MACOSX') &&
            /\.(png|jpe?g|webp|gif|bmp)$/i.test(f.name)
        )
        .sort((a, b) => a.name.localeCompare(b.name, undefined, { numeric: true }));

      const urls: string[] = [];
      const pages = [];
      for (const entry of imageEntries) {
        const blob = await entry.async('blob');
        const url = URL.createObjectURL(blob);
        urls.push(url);
        pages.push({ name: entry.name.split('/').pop() || entry.name, url });
      }
      if (pages.length === 0) {
        throw new Error('该 CBZ 压缩包内未检测到支持的图像页面。');
      }
      return {
        format: 'cbz',
        title: book.title,
        author: book.author,
        comicPages: pages,
        outline: pages.map((p, idx) => ({
          id: `cbz-${idx}`,
          title: `第 ${idx + 1} 页 · ${p.name}`,
          level: 1,
          unitIndex: idx,
        })),
        plainTextChunks: pages.map((p, idx) => ({
          unitIndex: idx,
          label: `第 ${idx + 1} 页`,
          text: `第 ${idx + 1} 页：${p.name}`,
        })),
        cleanup: () => {
          urls.forEach((u) => URL.revokeObjectURL(u));
        },
      };
    }

    case 'image': {
      const mimeMap: Record<string, string> = {
        png: 'image/png',
        jpg: 'image/jpeg',
        jpeg: 'image/jpeg',
        webp: 'image/webp',
        gif: 'image/gif',
        svg: 'image/svg+xml',
        bmp: 'image/bmp',
      };
      const blob = new Blob([buffer], { type: mimeMap[book.extension] || 'image/png' });
      const url = URL.createObjectURL(blob);
      return {
        format: 'image',
        title: book.title,
        author: book.author,
        comicPages: [{ name: book.title, url }],
        outline: [{ id: 'img-0', title: book.title, level: 1, unitIndex: 0 }],
        plainTextChunks: [{ unitIndex: 0, label: '图像', text: book.title }],
        cleanup: () => URL.revokeObjectURL(url),
      };
    }

    case 'markdown': {
      const raw = decodeTextSmart(buffer);
      const rendered = await marked.parse(raw, { gfm: true, breaks: true });
      const { sanitizedHtml, outline, plainText } = extractHeadingsFromHtml(rendered, 0);
      return {
        format: 'markdown',
        title: outline[0]?.title || book.title,
        author: book.author,
        outline:
          outline.length > 0
            ? outline
            : [{ id: 'md-0', title: book.title, level: 1, unitIndex: 0 }],
        chapters: [{ id: 'md-body', title: book.title, html: sanitizedHtml, text: plainText }],
        plainTextChunks: [{ unitIndex: 0, label: '全文', text: plainText }],
      };
    }

    case 'txt': {
      const raw = decodeTextSmart(buffer);
      const chapters = splitTxtIntoChapters(raw, book.title);
      return {
        format: 'txt',
        title: book.title,
        author: book.author,
        outline: chapters.map((ch, idx) => ({
          id: ch.id,
          title: ch.title,
          level: 1,
          unitIndex: idx,
        })),
        chapters,
        plainTextChunks: chapters.map((ch, idx) => ({
          unitIndex: idx,
          label: ch.title,
          text: ch.text,
        })),
      };
    }

    case 'html': {
      const raw = decodeTextSmart(buffer);
      const doc = new DOMParser().parseFromString(raw, 'text/html');
      const bodyHtml = doc.body?.innerHTML || raw;
      const { sanitizedHtml, outline, plainText } = extractHeadingsFromHtml(bodyHtml, 0);
      return {
        format: 'html',
        title: doc.title?.trim() || book.title,
        author: book.author,
        outline:
          outline.length > 0
            ? outline
            : [{ id: 'html-0', title: book.title, level: 1, unitIndex: 0 }],
        chapters: [{ id: 'html-body', title: book.title, html: sanitizedHtml, text: plainText }],
        plainTextChunks: [{ unitIndex: 0, label: '网页正文', text: plainText }],
      };
    }

    case 'json': {
      const raw = decodeTextSmart(buffer);
      let jsonTree: unknown = undefined;
      let formatted = raw;
      try {
        jsonTree = JSON.parse(raw);
        formatted = JSON.stringify(jsonTree, null, 2);
      } catch {
        // Fallback to raw display if malformed JSON
      }
      return {
        format: 'json',
        title: book.title,
        author: book.author,
        outline: [{ id: 'json-root', title: 'JSON 根节点', level: 1, unitIndex: 0 }],
        codeContent: { raw: formatted, language: 'json', jsonTree },
        plainTextChunks: [{ unitIndex: 0, label: 'JSON 内容', text: formatted }],
      };
    }

    case 'code': {
      const raw = decodeTextSmart(buffer);
      return {
        format: 'code',
        title: book.title,
        author: book.author,
        outline: [{ id: 'code-0', title: book.title, level: 1, unitIndex: 0 }],
        codeContent: { raw, language: book.extension || 'text' },
        plainTextChunks: [{ unitIndex: 0, label: '源码正文', text: raw }],
      };
    }
  }
}
