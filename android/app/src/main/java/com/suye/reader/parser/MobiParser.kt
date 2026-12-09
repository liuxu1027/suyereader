package com.suye.reader.parser

import android.content.Context
import android.net.Uri
import android.text.Html
import com.suye.reader.model.BlockKind
import com.suye.reader.model.DocumentFormat
import com.suye.reader.model.DocumentSection
import com.suye.reader.model.OutlineNode
import com.suye.reader.model.ParsedBookContent
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset

object MobiParser {

    private class HuffCdicDecoder(huffRecord: ByteArray, cdicRecords: List<ByteArray>) {
        private val dict1 = IntArray(256)
        private val mincode = LongArray(33)
        private val maxcode = LongArray(33)
        private val dictEntries = mutableListOf<Pair<ByteArray, Boolean>>()
        private val cache = mutableMapOf<Int, ByteArray>()

        init {
            val magic = String(huffRecord.copyOfRange(0, 4), Charsets.US_ASCII)
            if (magic != "HUFF") throw IllegalStateException("无效的 HUFF 压缩表头。")
            val buf = ByteBuffer.wrap(huffRecord).order(ByteOrder.BIG_ENDIAN)
            val offset1 = buf.getInt(8)
            val offset2 = buf.getInt(12)

            for (i in 0 until 256) {
                dict1[i] = buf.getInt(offset1 + i * 4)
            }
            for (i in 1..32) {
                val idx = (i - 1) * 2
                val minRaw = buf.getInt(offset2 + idx * 4).toLong() and 0xFFFFFFFFL
                val maxRaw = buf.getInt(offset2 + (idx + 1) * 4).toLong() and 0xFFFFFFFFL
                val shift = 32 - i
                mincode[i] = minRaw shl shift
                maxcode[i] = ((maxRaw + 1L) shl shift) - 1L
            }

            for (rec in cdicRecords) {
                if (rec.size < 16) continue
                val cMagic = String(rec.copyOfRange(0, 4), Charsets.US_ASCII)
                if (cMagic != "CDIC") continue
                val cBuf = ByteBuffer.wrap(rec).order(ByteOrder.BIG_ENDIAN)
                val numEntries = cBuf.getInt(8)
                val codeBits = cBuf.getInt(12)
                val count = minOf(numEntries - dictEntries.size, 1 shl codeBits)
                for (i in 0 until count) {
                    val entryOffset = cBuf.getShort(16 + i * 2).toInt() and 0xFFFF
                    val absOffset = 16 + entryOffset
                    if (absOffset + 2 > rec.size) break
                    val blen = cBuf.getShort(absOffset).toInt() and 0xFFFF
                    val len = blen and 0x7FFF
                    val flag = (blen and 0x8000) != 0
                    val end = minOf(rec.size, absOffset + 2 + len)
                    dictEntries.add(rec.copyOfRange(absOffset + 2, end) to flag)
                }
            }
        }

        private fun getEntry(index: Int, depth: Int = 0): ByteArray {
            cache[index]?.let { return it }
            val entry = dictEntries.getOrNull(index) ?: return ByteArray(0)
            if (entry.second || depth > 16) {
                cache[index] = entry.first
                return entry.first
            }
            val decoded = unpack(entry.first, depth + 1)
            cache[index] = decoded
            return decoded
        }

        fun unpack(data: ByteArray, depth: Int = 0): ByteArray {
            val out = mutableListOf<Byte>()
            var bitsLeft = data.size * 8
            var pos = 0
            var bitBuf = 0L
            var bufBits = 0

            fun peek32(): Long {
                while (bufBits < 32 && pos < data.size) {
                    bitBuf = (bitBuf shl 8) or (data[pos++].toLong() and 0xFFL)
                    bufBits += 8
                }
                return if (bufBits >= 32) {
                    (bitBuf ushr (bufBits - 32)) and 0xFFFFFFFFL
                } else {
                    (bitBuf shl (32 - bufBits)) and 0xFFFFFFFFL
                }
            }

            while (bitsLeft > 0) {
                val dw = peek32()
                val top = (dw ushr 24).toInt() and 0xFF
                val v = dict1[top]
                var codelen = v and 0x1F
                val term = (v and 0x80) != 0
                val maxVal: Long

                if (term) {
                    if (codelen == 0) break
                    maxVal = (v.toLong() ushr 8) and 0xFFFFFFL
                } else {
                    codelen = maxOf(1, codelen)
                    while (codelen < 32 && dw < mincode[codelen]) {
                        codelen++
                    }
                    maxVal = maxcode[codelen]
                }

                if (codelen <= 0 || codelen > bitsLeft) break
                val r = ((maxVal - dw) ushr (32 - codelen)).toInt()
                bufBits -= codelen
                bitsLeft -= codelen
                val mask = if (bufBits > 0) (1L shl bufBits) - 1L else 0L
                bitBuf = bitBuf and mask

                val piece = getEntry(r, depth)
                for (b in piece) out.add(b)
            }
            return out.toByteArray()
        }
    }

    private fun decompressPalmDoc(data: ByteArray): ByteArray {
        val out = ArrayList<Byte>(data.size * 2)
        var i = 0
        while (i < data.size) {
            val b = data[i++].toInt() and 0xFF
            when {
                b == 0 -> out.add(0)
                b <= 8 -> {
                    for (j in 0 until b) {
                        if (i >= data.size) break
                        out.add(data[i++])
                    }
                }
                b <= 0x7F -> out.add(b.toByte())
                b <= 0xBF -> {
                    if (i >= data.size) break
                    val b2 = data[i++].toInt() and 0xFF
                    val combined = (b shl 8) or b2
                    val distance = (combined ushr 3) and 0x7FF
                    val length = (combined and 0x07) + 3
                    val start = out.size - distance
                    for (j in 0 until length) {
                        val idx = start + j
                        out.add(if (idx in 0 until out.size) out[idx] else 0x20)
                    }
                }
                else -> {
                    out.add(0x20)
                    out.add((b xor 0x80).toByte())
                }
            }
        }
        return out.toByteArray()
    }

    private fun stripTrailingBytes(record: ByteArray, extraFlags: Int): ByteArray {
        if (extraFlags == 0) return record
        var end = record.size
        for (bit in 15 downTo 1) {
            if ((extraFlags and (1 shl bit)) != 0 && end > 0) {
                var size = 0
                var shift = 0
                var pos = end - 1
                while (pos >= 0 && shift < 28) {
                    val b = record[pos--].toInt() and 0xFF
                    size = size or ((b and 0x7F) shl shift)
                    shift += 7
                    if ((b and 0x80) != 0) break
                }
                if (size in 1..end) end -= size
            }
        }
        if ((extraFlags and 1) != 0 && end > 0) {
            val mb = (record[end - 1].toInt() and 0x03) + 1
            if (mb <= end) end -= mb
        }
        return record.copyOfRange(0, end)
    }

    private fun detectImageExt(bytes: ByteArray): String? {
        if (bytes.size < 4) return null
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        return when {
            b0 == 0xFF && b1 == 0xD8 -> "jpg"
            b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47 -> "png"
            b0 == 0x47 && b1 == 0x49 && b2 == 0x46 -> "gif"
            b0 == 0x42 && b1 == 0x4D -> "bmp"
            bytes.size >= 12 && b0 == 0x52 && b1 == 0x49 && (bytes[8].toInt() and 0xFF) == 0x57 && (bytes[9].toInt() and 0xFF) == 0x45 -> "webp"
            else -> null
        }
    }

    private data class HeaderInfo(
        val headerIndex: Int,
        val compression: Int,
        val textRecordCount: Int,
        val charset: Charset,
        val title: String,
        val author: String,
        val firstImageIndex: Int,
        val huffOffset: Int,
        val huffCount: Int,
        val extraFlags: Int,
        val kf8Boundary: Int
    )

    fun parse(
        context: Context,
        uri: Uri,
        fallbackTitle: String,
        fallbackAuthor: String,
        targetFormat: DocumentFormat
    ): ParsedBookContent {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取 MOBI / AZW3 文件。")
        if (bytes.size < 86) throw IllegalStateException("文件过小，不是有效的电子书。")

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val numRecords = buf.getShort(76).toInt() and 0xFFFF
        val offsets = IntArray(numRecords) { i -> buf.getInt(78 + i * 8) }
        val records = Array(numRecords) { i ->
            val start = offsets[i]
            val end = if (i + 1 < numRecords) offsets[i + 1] else bytes.size
            if (start >= bytes.size || end < start) ByteArray(0)
            else bytes.copyOfRange(start, minOf(end, bytes.size))
        }

        fun parseHeaderAt(idx: Int): HeaderInfo {
            val rec0 = records[idx]
            val rBuf = ByteBuffer.wrap(rec0).order(ByteOrder.BIG_ENDIAN)
            val compression = rBuf.getShort(0).toInt() and 0xFFFF
            val textCount = rBuf.getShort(8).toInt() and 0xFFFF
            val encryption = rBuf.getShort(12).toInt() and 0xFFFF
            if (encryption != 0) {
                throw IllegalStateException("该文件受 Kindle DRM 加密保护，仅支持无 DRM 的 MOBI / AZW3。")
            }
            val hasMobi = rec0.size >= 24 && String(rec0.copyOfRange(16, 20), Charsets.US_ASCII) == "MOBI"
            val mobiLen = if (hasMobi) rBuf.getInt(20) else 0
            val encCode = if (hasMobi && rec0.size >= 32) rBuf.getInt(28) else 65001
            val charset = if (encCode == 1252) Charset.forName("windows-1252") else Charsets.UTF_8

            var title = fallbackTitle
            var author = fallbackAuthor
            val firstImageRaw = if (hasMobi && rec0.size >= 112) rBuf.getInt(108).toLong() and 0xFFFFFFFFL else 0xFFFFFFFFL
            val firstImageIndex = if (firstImageRaw in 1L until records.size.toLong()) firstImageRaw.toInt() else -1
            val huffOffset = if (hasMobi && rec0.size >= 116) rBuf.getInt(112) else 0
            val huffCount = if (hasMobi && rec0.size >= 120) rBuf.getInt(116) else 0
            val exthFlags = if (hasMobi && rec0.size >= 132) rBuf.getInt(128) else 0
            val extraFlags = if (hasMobi && mobiLen >= 228 && rec0.size >= 244) rBuf.getShort(242).toInt() and 0xFFFF else 0

            if (hasMobi && rec0.size >= 92) {
                val fnOff = rBuf.getInt(84)
                val fnLen = rBuf.getInt(88)
                if (fnOff > 0 && fnLen > 0 && fnOff + fnLen <= rec0.size) {
                    val t = String(rec0.copyOfRange(fnOff, fnOff + fnLen), charset).trim()
                    if (t.isNotEmpty()) title = t
                }
            }

            var kf8Boundary = 0
            if (hasMobi && (exthFlags and 0x40) != 0) {
                val exthStart = 16 + mobiLen
                if (exthStart + 12 <= rec0.size &&
                    String(rec0.copyOfRange(exthStart, exthStart + 4), Charsets.US_ASCII) == "EXTH"
                ) {
                    val count = rBuf.getInt(exthStart + 8)
                    var cursor = exthStart + 12
                    for (i in 0 until count) {
                        if (cursor + 8 > rec0.size) break
                        val type = rBuf.getInt(cursor)
                        val len = rBuf.getInt(cursor + 4)
                        if (len < 8 || cursor + len > rec0.size) break
                        val payload = rec0.copyOfRange(cursor + 8, cursor + len)
                        when (type) {
                            100 -> String(payload, charset).trim().takeIf { it.isNotEmpty() }?.let { author = it }
                            503 -> String(payload, charset).trim().takeIf { it.isNotEmpty() }?.let { title = it }
                            121 -> if (payload.size >= 4) {
                                kf8Boundary = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN).getInt(0)
                            }
                        }
                        cursor += len
                    }
                }
            }

            return HeaderInfo(idx, compression, textCount, charset, title, author, firstImageIndex, huffOffset, huffCount, extraFlags, kf8Boundary)
        }

        var header = parseHeaderAt(0)
        val primaryFirstImageIndex = header.firstImageIndex
        if (header.kf8Boundary in 1 until records.size &&
            records[header.kf8Boundary].size >= 32 &&
            String(records[header.kf8Boundary].copyOfRange(16, 20), Charsets.US_ASCII) == "MOBI"
        ) {
            runCatching { parseHeaderAt(header.kf8Boundary) }.getOrNull()?.let { kf8 ->
                if (kf8.textRecordCount > 0) {
                    header = if (kf8.firstImageIndex > 0) kf8 else kf8.copy(firstImageIndex = primaryFirstImageIndex)
                }
            }
        }

        val huffDecoder = if (header.compression == 17480) {
            val huffRec = records.getOrNull(header.huffOffset) ?: throw IllegalStateException("缺少 HUFF 表。")
            val cdics = (1 until header.huffCount).mapNotNull { records.getOrNull(header.huffOffset + it) }
            HuffCdicDecoder(huffRec, cdics)
        } else null

        val allBytes = mutableListOf<Byte>()
        val startRec = header.headerIndex + 1
        val endRec = minOf(records.size, startRec + header.textRecordCount)
        for (i in startRec until endRec) {
            val cleaned = stripTrailingBytes(records[i], header.extraFlags)
            val unpacked = when (header.compression) {
                1 -> cleaned
                2 -> decompressPalmDoc(cleaned)
                17480 -> huffDecoder!!.unpack(cleaned)
                else -> throw IllegalStateException("不支持的压缩格式 (${header.compression})。")
            }
            for (b in unpacked) allBytes.add(b)
        }

        val imgDir = File(context.cacheDir, "mobi_imgs_${System.currentTimeMillis()}").apply { mkdirs() }
        val mobiImageMap = mutableMapOf<Int, String>()
        if (header.firstImageIndex in 1 until records.size) {
            var imgCounter = 1
            for (idx in header.firstImageIndex until records.size) {
                val rec = records[idx]
                val ext = detectImageExt(rec)
                if (ext != null) {
                    val outFile = File(imgDir, "mobi_${imgCounter}.$ext")
                    runCatching { FileOutputStream(outFile).use { it.write(rec) } }
                    mobiImageMap[imgCounter] = outFile.absolutePath
                    imgCounter++
                } else if (rec.size >= 4 && String(rec.copyOfRange(0, 4), Charsets.US_ASCII) == "FLIS") {
                    break
                } else {
                    imgCounter++
                }
            }
        }

        val rawHtml = String(allBytes.toByteArray(), header.charset)
            .replace(Regex("(?is)<img([^>]*?)recindex=[\"']?(\\d+)[\"']?([^>]*)>")) { match ->
                val recIdx = match.groupValues[2].toIntOrNull() ?: -1
                val before = match.groupValues[1].replace(Regex("(?is)\\bsrc\\s*=\\s*[\"'][^\"']*[\"']"), "")
                val after = match.groupValues[3].replace(Regex("(?is)\\bsrc\\s*=\\s*[\"'][^\"']*[\"']"), "")
                val localPath = mobiImageMap[recIdx]
                if (localPath != null) "<img$before src=\"suye-mobi://$recIdx\"$after>" else ""
            }
            .replace(Regex("(?is)kindle:embed:([0-9a-fA-F]+)(?:\\?[^\"'\\s>]*)?")) { match ->
                val recIdx = match.groupValues[1].toIntOrNull(16) ?: -1
                if (mobiImageMap.containsKey(recIdx)) "suye-mobi://$recIdx" else ""
            }

        val initialParts = rawHtml.split(Regex("<mbp:pagebreak\\s*/?>", RegexOption.IGNORE_CASE))
            .filter { it.isNotBlank() }
            .ifEmpty { listOf(rawHtml) }

        // Split oversized single-stream HTML on <h1>/<h2> markers if <mbp:pagebreak/> was absent
        val candidateParts = if (initialParts.size == 1 && initialParts[0].length > 16000) {
            val hSplit = initialParts[0].split(Regex("(?=(?is)<h[12]\\b)"))
                .filter { it.isNotBlank() }
            if (hSplit.size > 1) {
                val merged = mutableListOf<String>()
                val chunkBuf = StringBuilder()
                for (piece in hSplit) {
                    if (chunkBuf.length > 1200) {
                        merged.add(chunkBuf.toString())
                        chunkBuf.clear()
                    }
                    chunkBuf.append(piece)
                }
                if (chunkBuf.isNotEmpty()) merged.add(chunkBuf.toString())
                merged
            } else {
                initialParts
            }
        } else {
            initialParts
        }

        // Filter empty/tag-only chunks upfront so part indices align 1:1 with sections
        val rawParts = candidateParts.filter { part ->
            Regex("(?is)<img\\b").containsMatchIn(part) ||
                Html.fromHtml(
                    part.replace(Regex("(?is)<(script|style|head)[^>]*>.*?</\\1>"), ""),
                    Html.FROM_HTML_MODE_COMPACT
                ).toString().trim().isNotEmpty()
        }.ifEmpty { listOf(rawHtml) }

        // Compute approximate byte ranges and anchor map across sections
        val partByteRanges = mutableListOf<IntRange>()
        val anchorToUnitMap = mutableMapOf<String, Int>()
        var byteCursor = 0
        rawParts.forEachIndexed { idx, part ->
            val partBytesLen = part.toByteArray(header.charset).size
            partByteRanges.add(byteCursor until (byteCursor + partBytesLen))
            byteCursor += partBytesLen
            Regex("(?is)\\b(?:id|name)\\s*=\\s*[\"']([^\"']+)[\"']").findAll(part).forEach { m ->
                val aId = m.groupValues[1].trim()
                if (aId.isNotEmpty() && !anchorToUnitMap.containsKey(aId)) {
                    anchorToUnitMap[aId] = idx
                }
            }
        }

        val dataCounter = intArrayOf(0)
        val sections = mutableListOf<DocumentSection>()
        val outline = mutableListOf<OutlineNode>()
        rawParts.forEachIndexed { partIdx, part ->
            val targetSectionIndex = sections.size
            val (blocks, paras) = DocumentParser.extractHtmlBlocks(
                rawHtml = part,
                linkResolver = { rawHref ->
                    when {
                        rawHref.startsWith("filepos:") -> {
                            val pos = rawHref.removePrefix("filepos:").toIntOrNull()
                            val unit = if (pos != null) {
                                partByteRanges.indexOfFirst { pos in it }
                                    .takeIf { it >= 0 }
                            } else null
                            unit to null
                        }
                        rawHref.startsWith("#") -> {
                            val anchor = rawHref.removePrefix("#").trim()
                            val unit = anchorToUnitMap[anchor] ?: partIdx
                            unit to anchor.takeIf { it.isNotEmpty() }
                        }
                        else -> null to null
                    }
                },
                imageResolver = { src ->
                    when {
                        src.startsWith("suye-mobi://") -> {
                            val idx = src.removePrefix("suye-mobi://").toIntOrNull()
                            idx?.let { mobiImageMap[it] }
                        }
                        src.startsWith("data:image/", ignoreCase = true) -> {
                            DocumentParser.saveDataUriImage(src, imgDir, dataCounter)
                        }
                        else -> null
                    }
                }
            )
            val plain = paras.joinToString("\n\n")
            val secTitle = blocks.firstOrNull {
                it.kind == BlockKind.HEADING_1 || it.kind == BlockKind.HEADING_2
            }?.text?.take(42) ?: paras.firstOrNull()?.take(36) ?: "第 ${targetSectionIndex + 1} 节"
            blocks.filter {
                it.kind == BlockKind.HEADING_1 || it.kind == BlockKind.HEADING_2 || it.kind == BlockKind.HEADING_3
            }.forEach { blk ->
                val lvl = when (blk.kind) {
                    BlockKind.HEADING_1 -> 1
                    BlockKind.HEADING_2 -> 2
                    else -> 3
                }
                outline.add(OutlineNode(blk.text, lvl, targetSectionIndex, blk.anchorId))
            }
            sections.add(
                DocumentSection(
                    title = secTitle,
                    paragraphs = paras,
                    plainText = plain,
                    blocks = blocks
                )
            )
        }

        if (sections.isEmpty()) {
            sections.add(DocumentSection(title = header.title, paragraphs = listOf("未解析到正文文本。"), plainText = ""))
        }

        val finalOutline = outline.ifEmpty {
            sections.mapIndexed { index, sec ->
                OutlineNode(title = sec.title, level = 1, unitIndex = index)
            }
        }

        return ParsedBookContent(
            format = targetFormat,
            title = header.title,
            author = header.author,
            outline = finalOutline,
            sections = sections,
            plainChunks = sections.map { it.title to it.plainText },
            cleanup = { runCatching { imgDir.deleteRecursively() } }
        )
    }
}
