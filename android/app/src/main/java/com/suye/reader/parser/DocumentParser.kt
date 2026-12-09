package com.suye.reader.parser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.Html
import android.util.Base64
import android.util.Xml
import com.suye.reader.model.BlockKind
import com.suye.reader.model.BookEntity
import com.suye.reader.model.DocumentBlock
import com.suye.reader.model.DocumentFormat
import com.suye.reader.model.DocumentSection
import com.suye.reader.model.OutlineNode
import com.suye.reader.model.ParsedBookContent
import com.suye.reader.model.SheetTable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.nio.charset.Charset
import java.util.zip.ZipInputStream

object DocumentParser {

    fun defaultSamples(): List<BookEntity> {
        val now = System.currentTimeMillis()
        return listOf(
            BookEntity(
                id = "sample-arch-md",
                title = "建筑与光的诗学：纸本随笔集",
                author = "林微之 著",
                formatName = DocumentFormat.MARKDOWN.name,
                extension = "md",
                uriString = "",
                fileSize = 18420L,
                addedAt = now - 86400000L * 3,
                lastReadAt = now - 3600000L,
                progress = 30,
                currentUnitIndex = 0,
                totalUnits = 3,
                isSample = true,
                sampleKey = "arch-md"
            ),
            BookEntity(
                id = "sample-botanical-txt",
                title = "银杏手札：四时草木读本",
                author = "沈清秋 辑",
                formatName = DocumentFormat.TXT.name,
                extension = "txt",
                uriString = "",
                fileSize = 12650L,
                addedAt = now - 86400000L * 2,
                lastReadAt = now - 7200000L,
                progress = 25,
                currentUnitIndex = 0,
                totalUnits = 4,
                isSample = true,
                sampleKey = "botanical-txt"
            ),
            BookEntity(
                id = "sample-stats-csv",
                title = "2026 年度馆藏统计表",
                author = "文献整理处",
                formatName = DocumentFormat.CSV.name,
                extension = "csv",
                uriString = "",
                fileSize = 4280L,
                addedAt = now - 86400000L,
                lastReadAt = now - 14400000L,
                progress = 100,
                currentUnitIndex = 0,
                totalUnits = 1,
                isSample = true,
                sampleKey = "stats-csv"
            )
        )
    }

    suspend fun parse(context: Context, book: BookEntity): ParsedBookContent =
        withContext(Dispatchers.IO) {
            if (book.isSample && book.sampleKey != null) {
                return@withContext parseSample(book.sampleKey, book.title, book.author)
            }

            val uri = Uri.parse(book.uriString)
            return@withContext when (book.format) {
                DocumentFormat.PDF -> parsePdf(context, uri, book.title, book.author)
                DocumentFormat.EPUB -> parseEpub(context, uri, book.title, book.author)
                DocumentFormat.MOBI -> MobiParser.parse(context, uri, book.title, book.author, DocumentFormat.MOBI)
                DocumentFormat.AZW3 -> MobiParser.parse(context, uri, book.title, book.author, DocumentFormat.AZW3)
                DocumentFormat.DOCX -> parseDocx(context, uri, book.title, book.author)
                DocumentFormat.XLSX -> parseXlsx(context, uri, book.title, book.author)
                DocumentFormat.CSV -> parseCsv(context, uri, book.title, book.author, book.extension)
                DocumentFormat.CBZ -> parseCbz(context, uri, book.title, book.author)
                DocumentFormat.IMAGE -> parseSingleImage(context, uri, book.title, book.author)
                DocumentFormat.MARKDOWN -> parseMarkdown(context, uri, book.title, book.author)
                DocumentFormat.TXT -> parseTxt(context, uri, book.title, book.author)
                DocumentFormat.HTML -> parseHtml(context, uri, book.title, book.author)
                DocumentFormat.JSON -> parseJson(context, uri, book.title, book.author)
                DocumentFormat.CODE -> parseCode(context, uri, book.title, book.author)
            }
        }

    private fun readBytes(context: Context, uri: Uri): ByteArray {
        return context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("无法读取该文件，请确认文件权限或重新导入。")
    }

    private fun decodeSmartText(bytes: ByteArray): String {
        val utf8 = bytes.toString(Charsets.UTF_8)
        val replacementCount = utf8.count { it == '\uFFFD' }
        return if (replacementCount > 3) {
            runCatching { bytes.toString(Charset.forName("GB18030")) }.getOrDefault(utf8)
        } else {
            utf8
        }
    }

    internal fun saveDataUriImage(dataUri: String, imgDir: File, counter: IntArray): String? {
        if (!dataUri.startsWith("data:image/", ignoreCase = true)) return null
        val commaIdx = dataUri.indexOf(',')
        if (commaIdx <= 0) return null
        val header = dataUri.substring(0, commaIdx).lowercase()
        if (!header.contains(";base64")) return null
        val ext = when {
            header.contains("png") -> "png"
            header.contains("webp") -> "webp"
            header.contains("gif") -> "gif"
            else -> "jpg"
        }
        val b64 = dataUri.substring(commaIdx + 1).replace(Regex("\\s+"), "")
        val bytes = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        val outFile = File(imgDir, "data_${counter[0]++}.$ext")
        return runCatching {
            FileOutputStream(outFile).use { it.write(bytes) }
            outFile.absolutePath
        }.getOrNull()
    }

    private fun parsePdf(
        context: Context,
        uri: Uri,
        title: String,
        author: String
    ): ParsedBookContent {
        val tempFile = File(context.cacheDir, "pdf_${System.currentTimeMillis()}.pdf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("无法打开 PDF 文件。")

        val pfd = ParcelFileDescriptor.open(tempFile, ParcelFileDescriptor.MODE_READ_ONLY)
        val renderer = PdfRenderer(pfd)
        val pageCount = renderer.pageCount
        val mutex = Mutex()

        val outline = (0 until pageCount).map { idx ->
            OutlineNode(title = "第 ${idx + 1} 页", level = 1, unitIndex = idx)
        }

        val loader: suspend (Int) -> Bitmap? = { pageIndex ->
            withContext(Dispatchers.IO) {
                mutex.withLock {
                    if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withLock null
                    renderer.openPage(pageIndex).use { page ->
                        val scale = 2
                        val width = (page.width * scale).coerceAtLeast(1)
                        val height = (page.height * scale).coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmap
                    }
                }
            }
        }

        return ParsedBookContent(
            format = DocumentFormat.PDF,
            title = title,
            author = author,
            outline = outline,
            pdfPageCount = pageCount,
            plainChunks = (0 until pageCount).map { "第 ${it + 1} 页" to "PDF 第 ${it + 1} 页内容" },
            pdfRendererLoader = loader,
            cleanup = {
                runCatching { renderer.close() }
                runCatching { pfd.close() }
                runCatching { tempFile.delete() }
            }
        )
    }

    private fun parseEpub(
        context: Context,
        uri: Uri,
        fallbackTitle: String,
        fallbackAuthor: String
    ): ParsedBookContent {
        val entries = mutableMapOf<String, ByteArray>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        entries[entry.name] = zip.readBytes()
                    }
                    entry = zip.nextEntry
                }
            }
        }

        val containerBytes = entries["META-INF/container.xml"]
            ?: throw IllegalStateException("无效的 EPUB 文件：缺少 container.xml。")
        val opfPath = parseContainerOpfPath(containerBytes) ?: "OEBPS/content.opf"
        val opfBytes = entries[opfPath] ?: entries.entries.firstOrNull { it.key.endsWith(".opf") }?.value
            ?: throw IllegalStateException("未找到 EPUB 清单文件。")

        val manifest = mutableMapOf<String, String>()
        var navPath: String? = null
        var ncxPath: String? = null
        val spine = mutableListOf<String>()
        var parsedTitle = fallbackTitle
        var parsedAuthor = fallbackAuthor

        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(ByteArrayInputStream(opfBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "title" -> parsedTitle = parser.nextText().trim().ifEmpty { parsedTitle }
                    "creator" -> parsedAuthor = parser.nextText().trim().ifEmpty { parsedAuthor }
                    "item" -> {
                        val id = parser.getAttributeValue(null, "id")
                        val href = parser.getAttributeValue(null, "href")
                        val mediaType = parser.getAttributeValue(null, "media-type") ?: ""
                        val props = parser.getAttributeValue(null, "properties") ?: ""
                        if (id != null && href != null) {
                            val resolved = resolveRelative(opfPath, href)
                            manifest[id] = resolved
                            if (props.split(Regex("\\s+")).contains("nav")) {
                                navPath = resolved
                            }
                            if (mediaType.contains("ncx", ignoreCase = true) || resolved.endsWith(".ncx", ignoreCase = true)) {
                                if (ncxPath == null) ncxPath = resolved
                            }
                        }
                    }
                    "itemref" -> {
                        val idref = parser.getAttributeValue(null, "idref")
                        if (idref != null) spine.add(idref)
                    }
                }
            }
            event = parser.next()
        }

        val imgDir = File(context.cacheDir, "epub_imgs_${System.currentTimeMillis()}").apply { mkdirs() }
        val dataCounter = intArrayOf(0)
        val localImageMap = mutableMapOf<String, String>()
        val imageByNameFallback = mutableMapOf<String, String>()
        var assetIdx = 0
        entries.forEach { (zipKey, imgBytes) ->
            val lowerKey = zipKey.lowercase()
            if (lowerKey.matches(Regex(".*\\.(png|jpe?g|webp|gif|bmp)$"))) {
                val ext = lowerKey.substringAfterLast('.', "jpg")
                val outFile = File(imgDir, "img_${assetIdx++}.$ext")
                runCatching { FileOutputStream(outFile).use { it.write(imgBytes) } }
                val absPath = outFile.absolutePath
                localImageMap[lowerKey] = absPath
                val baseName = lowerKey.substringAfterLast('/')
                if (!imageByNameFallback.containsKey(baseName)) {
                    imageByNameFallback[baseName] = absPath
                }
            }
        }

        // First pass: collect readable spine chapters and build path -> unitIndex map for TOC & in-book link resolution
        val spineItems = mutableListOf<Pair<String, String>>()
        val pathToUnitIndex = mutableMapOf<String, Int>()
        spine.forEach { idRef ->
            val path = manifest[idRef] ?: return@forEach
            val htmlBytes = entries[path]
                ?: entries.entries.firstOrNull { it.key.equals(path, ignoreCase = true) }?.value
                ?: return@forEach
            val htmlText = decodeSmartText(htmlBytes)
            val hasImg = Regex("(?is)<(?:img|image)\\b").containsMatchIn(htmlText)
            val stripped = stripTags(
                htmlText.replace(Regex("(?is)<(script|style|head)[^>]*>.*?</\\1>"), "")
            )
            if (stripped.isEmpty() && !hasImg) return@forEach
            val unitIdx = spineItems.size
            spineItems.add(path to htmlText)
            val decodedPath = runCatching { URLDecoder.decode(path, "UTF-8") }.getOrDefault(path)
            pathToUnitIndex[path.lowercase()] = unitIdx
            pathToUnitIndex[decodedPath.lowercase()] = unitIdx
        }

        fun resolveEpubLink(basePath: String, rawHref: String): Pair<Int?, String?> {
            val trimmed = rawHref.trim()
            if (trimmed.isEmpty() ||
                trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("mailto:", ignoreCase = true)
            ) {
                return null to null
            }
            val fragment = trimmed.substringAfter("#", "").trim().takeIf { it.isNotEmpty() }
            if (trimmed.startsWith("#")) {
                return pathToUnitIndex[basePath.lowercase()] to fragment
            }
            val decoded = runCatching { URLDecoder.decode(trimmed, "UTF-8") }.getOrDefault(trimmed)
            val resolved = resolveRelative(basePath, decoded).lowercase()
            val unitIdx = pathToUnitIndex[resolved]
                ?: pathToUnitIndex[decoded.substringBefore("#").removePrefix("/").lowercase()]
            return unitIdx to fragment
        }

        val sections = mutableListOf<DocumentSection>()
        spineItems.forEach { (path, htmlText) ->
            val (blocks, paragraphs) = extractHtmlBlocks(
                rawHtml = htmlText,
                linkResolver = { rawHref -> resolveEpubLink(path, rawHref) },
                imageResolver = { rawSrc ->
                    val cleanSrc = rawSrc.trim()
                    if (cleanSrc.startsWith("data:image/", ignoreCase = true)) {
                        saveDataUriImage(cleanSrc, imgDir, dataCounter)
                    } else {
                        val decoded = runCatching { URLDecoder.decode(cleanSrc, "UTF-8") }.getOrDefault(cleanSrc)
                        val resolved = resolveRelative(path, decoded).lowercase()
                        localImageMap[resolved]
                            ?: localImageMap[decoded.removePrefix("/").lowercase()]
                            ?: imageByNameFallback[resolved.substringAfterLast('/')]
                    }
                }
            )
            val plain = paragraphs.joinToString("\n\n")
            val heading = blocks.firstOrNull {
                it.kind == BlockKind.HEADING_1 || it.kind == BlockKind.HEADING_2
            }?.text?.take(42) ?: paragraphs.firstOrNull()?.take(36) ?: "第 ${sections.size + 1} 章"
            sections.add(
                DocumentSection(
                    title = heading,
                    paragraphs = paragraphs,
                    plainText = plain,
                    blocks = blocks
                )
            )
        }

        if (sections.isEmpty()) {
            sections.add(DocumentSection(title = parsedTitle, paragraphs = listOf("未能提取章节正文。"), plainText = ""))
        }

        val resolvedNavPath = navPath
        val resolvedNcxPath = ncxPath
        val navBytes = resolvedNavPath?.let { p ->
            entries[p] ?: entries.entries.firstOrNull { it.key.equals(p, ignoreCase = true) }?.value
        }
        val ncxBytes = resolvedNcxPath?.let { p ->
            entries[p] ?: entries.entries.firstOrNull { it.key.equals(p, ignoreCase = true) }?.value
        }
        val parsedOutline = when {
            resolvedNavPath != null && navBytes != null ->
                parseEpubNavOutline(navBytes) { href -> resolveEpubLink(resolvedNavPath, href) }
            resolvedNcxPath != null && ncxBytes != null ->
                parseEpubNcxOutline(ncxBytes) { src -> resolveEpubLink(resolvedNcxPath, src) }
            else -> emptyList()
        }

        val headingFallbackOutline = mutableListOf<OutlineNode>()
        if (parsedOutline.isEmpty()) {
            sections.forEachIndexed { sIdx, sec ->
                val secHeadings = sec.blocks.filter {
                    it.kind == BlockKind.HEADING_1 || it.kind == BlockKind.HEADING_2 || it.kind == BlockKind.HEADING_3
                }
                if (secHeadings.isNotEmpty()) {
                    secHeadings.forEach { blk ->
                        val lvl = when (blk.kind) {
                            BlockKind.HEADING_1 -> 1
                            BlockKind.HEADING_2 -> 2
                            else -> 3
                        }
                        headingFallbackOutline.add(OutlineNode(blk.text, lvl, sIdx, blk.anchorId))
                    }
                } else {
                    headingFallbackOutline.add(OutlineNode(sec.title, 1, sIdx))
                }
            }
        }

        val finalOutline = parsedOutline.ifEmpty { headingFallbackOutline }
            .ifEmpty { sections.mapIndexed { index, sec -> OutlineNode(sec.title, 1, index) } }

        return ParsedBookContent(
            format = DocumentFormat.EPUB,
            title = parsedTitle,
            author = parsedAuthor,
            outline = finalOutline,
            sections = sections,
            plainChunks = sections.map { it.title to it.plainText },
            cleanup = { runCatching { imgDir.deleteRecursively() } }
        )
    }

    private fun parseEpubNavOutline(
        navBytes: ByteArray,
        linkResolver: (String) -> Pair<Int?, String?>
    ): List<OutlineNode> {
        val html = decodeSmartText(navBytes)
        val tocNavMatch = Regex("(?is)<nav\\b[^>]*(?:epub:type\\s*=\\s*[\"']toc[\"']|id\\s*=\\s*[\"']toc[\"'])[^>]*>(.*?)</nav>").find(html)
            ?: Regex("(?is)<nav\\b[^>]*>(.*?)</nav>").find(html)
            ?: return emptyList()
        val body = tocNavMatch.groupValues[1]
        val tokens = Regex("(?is)<ol\\b[^>]*>|</ol>|<ul\\b[^>]*>|</ul>|<a\\b([^>]*)>(.*?)</a>")
        val nodes = mutableListOf<OutlineNode>()
        var listDepth = 0
        for (m in tokens.findAll(body)) {
            val tag = m.value.lowercase()
            when {
                tag.startsWith("<ol") || tag.startsWith("<ul") -> listDepth++
                tag.startsWith("</ol") || tag.startsWith("</ul") -> if (listDepth > 0) listDepth--
                else -> {
                    val attrs = m.groupValues[1]
                    val label = stripTags(m.groupValues[2])
                    val href = Regex("(?is)\\bhref\\s*=\\s*[\"']([^\"']+)[\"']").find(attrs)?.groupValues?.get(1)
                    if (label.isNotEmpty() && !href.isNullOrBlank()) {
                        val (unitIdx, anchorId) = linkResolver(href)
                        if (unitIdx != null) {
                            nodes.add(
                                OutlineNode(
                                    title = label,
                                    level = listDepth.coerceIn(1, 3),
                                    unitIndex = unitIdx,
                                    anchorId = anchorId
                                )
                            )
                        }
                    }
                }
            }
        }
        return nodes
    }

    private fun parseEpubNcxOutline(
        ncxBytes: ByteArray,
        linkResolver: (String) -> Pair<Int?, String?>
    ): List<OutlineNode> {
        val nodes = mutableListOf<OutlineNode>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setInput(ByteArrayInputStream(ncxBytes), "UTF-8")
            var depth = 0
            var inNavLabel = false
            var currentLabel = ""
            var currentSrc = ""
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "navPoint" -> {
                                if (currentLabel.isNotEmpty() && currentSrc.isNotEmpty()) {
                                    val (uIdx, anchor) = linkResolver(currentSrc)
                                    if (uIdx != null) {
                                        nodes.add(OutlineNode(currentLabel, depth.coerceIn(1, 3), uIdx, anchor))
                                    }
                                    currentLabel = ""
                                    currentSrc = ""
                                }
                                depth++
                            }
                            "navLabel" -> inNavLabel = true
                            "text" -> if (inNavLabel) currentLabel = parser.nextText().trim()
                            "content" -> currentSrc = parser.getAttributeValue(null, "src").orEmpty()
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        when (parser.name) {
                            "navLabel" -> inNavLabel = false
                            "navPoint" -> {
                                if (currentLabel.isNotEmpty() && currentSrc.isNotEmpty()) {
                                    val (uIdx, anchor) = linkResolver(currentSrc)
                                    if (uIdx != null) {
                                        nodes.add(OutlineNode(currentLabel, depth.coerceIn(1, 3), uIdx, anchor))
                                    }
                                    currentLabel = ""
                                    currentSrc = ""
                                }
                                if (depth > 0) depth--
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }
        return nodes
    }

    private fun parseContainerOpfPath(bytes: ByteArray): String? {
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "rootfile") {
                return parser.getAttributeValue(null, "full-path")
            }
            event = parser.next()
        }
        return null
    }

    private fun resolveRelative(baseFile: String, relative: String): String {
        val clean = relative.substringBefore("#").substringBefore("?").trim()
        val combined = if (clean.startsWith("/")) {
            clean.removePrefix("/")
        } else {
            val parent = baseFile.substringBeforeLast("/", "")
            if (parent.isEmpty()) clean else "$parent/$clean"
        }
        val stack = mutableListOf<String>()
        for (segment in combined.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
                else -> stack.add(segment)
            }
        }
        return stack.joinToString("/")
    }

    private fun parseDocx(
        context: Context,
        uri: Uri,
        title: String,
        author: String
    ): ParsedBookContent {
        val entries = mutableMapOf<String, ByteArray>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        entries[entry.name] = zip.readBytes()
                    }
                    entry = zip.nextEntry
                }
            }
        }
        val xmlBytes = entries["word/document.xml"]
            ?: throw IllegalStateException("未找到 DOCX 正文内容 (word/document.xml)。")

        val imgDir = File(context.cacheDir, "docx_imgs_${System.currentTimeMillis()}").apply { mkdirs() }
        val relImageMap = mutableMapOf<String, String>()
        entries["word/_rels/document.xml.rels"]?.let { relsBytes ->
            val relParser = Xml.newPullParser()
            relParser.setInput(ByteArrayInputStream(relsBytes), "UTF-8")
            var relEvent = relParser.eventType
            var idx = 0
            while (relEvent != XmlPullParser.END_DOCUMENT) {
                if (relEvent == XmlPullParser.START_TAG && relParser.name == "Relationship") {
                    val rId = relParser.getAttributeValue(null, "Id")
                    val target = relParser.getAttributeValue(null, "Target")
                    if (!rId.isNullOrBlank() && !target.isNullOrBlank()) {
                        val zipPath = resolveRelative("word/document.xml", target)
                        val mediaBytes = entries[zipPath]
                            ?: entries.entries.firstOrNull { it.key.equals(zipPath, ignoreCase = true) }?.value
                        if (mediaBytes != null && zipPath.lowercase().matches(Regex(".*\\.(png|jpe?g|webp|gif|bmp)$"))) {
                            val ext = zipPath.substringAfterLast('.', "jpg").lowercase()
                            val outFile = File(imgDir, "docx_${idx++}.$ext")
                            runCatching { FileOutputStream(outFile).use { it.write(mediaBytes) } }
                            relImageMap[rId] = outFile.absolutePath
                        }
                    }
                }
                relEvent = relParser.next()
            }
        }

        val paragraphs = mutableListOf<String>()
        val blocks = mutableListOf<DocumentBlock>()
        val outline = mutableListOf<OutlineNode>()
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        val currentPara = StringBuilder()
        var currentStyle = ""
        val pendingParaImages = mutableListOf<String>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "p" -> {
                            currentPara.clear()
                            currentStyle = ""
                            pendingParaImages.clear()
                        }
                        "pStyle" -> {
                            currentStyle = parser.getAttributeValue(null, "val") ?: ""
                        }
                        "t" -> {
                            currentPara.append(parser.nextText())
                        }
                        "blip", "imagedata" -> {
                            for (a in 0 until parser.attributeCount) {
                                val attrName = parser.getAttributeName(a)
                                if (attrName == "embed" || attrName == "id") {
                                    val rId = parser.getAttributeValue(a)
                                    val localImg = relImageMap[rId]
                                    if (localImg != null) {
                                        pendingParaImages.add(localImg)
                                    }
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "p") {
                        val line = currentPara.toString().trim()
                        if (line.isNotEmpty()) {
                            paragraphs.add(line)
                            val kind = when {
                                currentStyle.contains("Heading1", ignoreCase = true) ||
                                    currentStyle == "1" ||
                                    currentStyle.contains("Title", ignoreCase = true) -> BlockKind.HEADING_1
                                currentStyle.contains("Heading2", ignoreCase = true) ||
                                    currentStyle == "2" -> BlockKind.HEADING_2
                                currentStyle.contains("Heading", ignoreCase = true) ||
                                    currentStyle.startsWith("3") -> BlockKind.HEADING_3
                                currentStyle.contains("Quote", ignoreCase = true) -> BlockKind.QUOTE
                                else -> BlockKind.BODY
                            }
                            val headingAnchor = if (kind == BlockKind.HEADING_1 || kind == BlockKind.HEADING_2 || kind == BlockKind.HEADING_3) {
                                "docx-h-${blocks.size}"
                            } else null
                            blocks.add(DocumentBlock(kind = kind, text = line, anchorId = headingAnchor))
                            if (headingAnchor != null) {
                                val lvl = when (kind) {
                                    BlockKind.HEADING_1 -> 1
                                    BlockKind.HEADING_2 -> 2
                                    else -> 3
                                }
                                outline.add(OutlineNode(title = line, level = lvl, unitIndex = 0, anchorId = headingAnchor))
                            }
                        }
                        pendingParaImages.forEach { imgPath ->
                            blocks.add(DocumentBlock(kind = BlockKind.IMAGE, text = "", imagePath = imgPath))
                        }
                    }
                }
            }
            event = parser.next()
        }

        val fullText = paragraphs.joinToString("\n\n")
        val section = DocumentSection(
            title = title,
            paragraphs = paragraphs,
            plainText = fullText,
            blocks = blocks
        )
        return ParsedBookContent(
            format = DocumentFormat.DOCX,
            title = title,
            author = author,
            outline = outline.ifEmpty { listOf(OutlineNode(title, 1, 0)) },
            sections = listOf(section),
            plainChunks = listOf("正文" to fullText),
            cleanup = { runCatching { imgDir.deleteRecursively() } }
        )
    }

    private fun parseXlsx(
        context: Context,
        uri: Uri,
        title: String,
        author: String
    ): ParsedBookContent {
        val entries = mutableMapOf<String, ByteArray>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) entries[entry.name] = zip.readBytes()
                    entry = zip.nextEntry
                }
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetNames = entries["xl/workbook.xml"]?.let { parseWorkbookSheetNames(it) } ?: emptyList()
        val sheetPaths = entries.keys
            .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            .sorted()

        val tables = sheetPaths.mapIndexed { idx, path ->
            val rows = parseWorksheetRows(entries[path]!!, sharedStrings)
            val headers = rows.firstOrNull() ?: emptyList()
            val body = if (rows.size > 1) rows.drop(1) else emptyList()
            val name = sheetNames.getOrElse(idx) { "工作表 ${idx + 1}" }
            SheetTable(name = name, headers = headers, rows = body)
        }

        return ParsedBookContent(
            format = DocumentFormat.XLSX,
            title = title,
            author = author,
            outline = tables.mapIndexed { idx, t -> OutlineNode(t.name, 1, idx) },
            sheets = tables,
            plainChunks = tables.map { t ->
                t.name to (listOf(t.headers.joinToString("，")) + t.rows.map { it.joinToString("，") }).joinToString("\n")
            }
        )
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        val sb = StringBuilder()
        var inSi = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        inSi = true
                        sb.clear()
                    } else if (inSi && parser.name == "t") {
                        sb.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        list.add(sb.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorkbookSheetNames(bytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                val name = parser.getAttributeValue(null, "name")
                if (name != null) names.add(name)
            }
            event = parser.next()
        }
        return names
    }

    private fun parseWorksheetRows(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var currentRow = mutableListOf<String>()
        var cellType: String? = null
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> cellType = parser.getAttributeValue(null, "t")
                        "v" -> {
                            val raw = parser.nextText()
                            val value = if (cellType == "s") {
                                val idx = raw.toIntOrNull() ?: -1
                                sharedStrings.getOrElse(idx) { raw }
                            } else {
                                raw
                            }
                            currentRow.add(value)
                        }
                        "t" -> currentRow.add(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "row" && currentRow.isNotEmpty()) {
                        rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun parseCsv(
        context: Context,
        uri: Uri,
        title: String,
        author: String,
        extension: String
    ): ParsedBookContent {
        val raw = decodeSmartText(readBytes(context, uri))
        val delimiter = if (extension.equals("tsv", ignoreCase = true)) '\t' else ','
        val table = parseCsvString(raw, delimiter)
        return ParsedBookContent(
            format = DocumentFormat.CSV,
            title = title,
            author = author,
            outline = listOf(OutlineNode(table.name, 1, 0)),
            sheets = listOf(table),
            plainChunks = listOf(
                table.name to (listOf(table.headers.joinToString("，")) + table.rows.map { it.joinToString("，") }).joinToString("\n")
            )
        )
    }

    private fun parseCsvString(raw: String, delimiter: Char): SheetTable {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            val next = if (i + 1 < raw.length) raw[i + 1] else '\u0000'
            when {
                ch == '"' -> {
                    if (inQuotes && next == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    row.add(cell.toString().trim())
                    cell.clear()
                }
                (ch == '\n' || ch == '\r') && !inQuotes -> {
                    if (ch == '\r' && next == '\n') i++
                    row.add(cell.toString().trim())
                    if (row.any { it.isNotEmpty() }) rows.add(row)
                    row = mutableListOf()
                    cell.clear()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString().trim())
            if (row.any { it.isNotEmpty() }) rows.add(row)
        }
        val headers = rows.firstOrNull() ?: emptyList()
        val body = if (rows.size > 1) rows.drop(1) else emptyList()
        return SheetTable(name = "数据表", headers = headers, rows = body)
    }

    private fun parseCbz(
        context: Context,
        uri: Uri,
        title: String,
        author: String
    ): ParsedBookContent {
        val dir = File(context.cacheDir, "cbz_${System.currentTimeMillis()}")
        dir.mkdirs()
        val imageFiles = mutableListOf<File>()

        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && !name.contains("__MACOSX") &&
                        name.matches(Regex(".*\\.(png|jpe?g|webp|gif|bmp)$", RegexOption.IGNORE_CASE))
                    ) {
                        val outFile = File(dir, name.replace("/", "_"))
                        FileOutputStream(outFile).use { out -> zip.copyTo(out) }
                        imageFiles.add(outFile)
                    }
                    entry = zip.nextEntry
                }
            }
        }

        imageFiles.sortBy { it.name }
        val paths = imageFiles.map { it.absolutePath }
        return ParsedBookContent(
            format = DocumentFormat.CBZ,
            title = title,
            author = author,
            outline = paths.mapIndexed { idx, _ -> OutlineNode("第 ${idx + 1} 页", 1, idx) },
            comicImagePaths = paths,
            plainChunks = paths.mapIndexed { idx, _ -> "第 ${idx + 1} 页" to "漫画第 ${idx + 1} 页" },
            cleanup = { runCatching { dir.deleteRecursively() } }
        )
    }

    private fun parseSingleImage(
        context: Context,
        uri: Uri,
        title: String,
        author: String
    ): ParsedBookContent {
        val file = File(context.cacheDir, "img_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(file).use { output -> input.copyTo(output) }
        }
        return ParsedBookContent(
            format = DocumentFormat.IMAGE,
            title = title,
            author = author,
            outline = listOf(OutlineNode(title, 1, 0)),
            comicImagePaths = listOf(file.absolutePath),
            plainChunks = listOf("图像" to title),
            cleanup = { runCatching { file.delete() } }
        )
    }

    private fun parseMarkdown(
        context: Context,
        uri: Uri,
        title: String,
        author: String
    ): ParsedBookContent {
        val raw = decodeSmartText(readBytes(context, uri))
        val imgDir = File(context.cacheDir, "md_imgs_${System.currentTimeMillis()}").apply { mkdirs() }
        return buildMarkdownContent(raw, title, author, imgDir)
    }

    internal fun extractHtmlBlocks(
        rawHtml: String,
        linkResolver: (String) -> Pair<Int?, String?> = { null to null },
        imageResolver: (String) -> String? = { null }
    ): Pair<List<DocumentBlock>, List<String>> {
        val cleanedHtml = rawHtml
            .replace(Regex("(?is)<(script|style|head)[^>]*>.*?</\\1>"), "")

        val svgResolved = cleanedHtml.replace(
            Regex("(?is)<svg\\b[^>]*>.*?<(?:image|img)\\b[^>]*?(?:xlink:href|href|src)\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>.*?</svg>")
        ) { match ->
            val src = match.groupValues[1].replace("&amp;", "&").trim()
            "\n@@IMG@@$src@@ALT@@插图@@ENDIMG@@\n"
        }

        val withAnchors = svgResolved
            .replace(Regex("(?is)<(p|div|li|span|section|dt|dd)\\b([^>]*)>")) { m ->
                val attrs = m.groupValues[2]
                val idVal = Regex("(?is)\\b(?:id|name)\\s*=\\s*[\"']([^\"']+)[\"']").find(attrs)?.groupValues?.get(1)?.trim()
                if (!idVal.isNullOrEmpty()) "@@ANCHOR@@$idVal@@ENDANCHOR@@${m.value}" else m.value
            }
            .replace(Regex("(?is)<a\\b([^>]*)>(.*?)</a>")) { m ->
                val attrs = m.groupValues[1]
                val inner = m.groupValues[2]
                val idVal = Regex("(?is)\\b(?:id|name)\\s*=\\s*[\"']([^\"']+)[\"']").find(attrs)?.groupValues?.get(1)?.trim()
                val hrefVal = Regex("(?is)\\bhref\\s*=\\s*[\"']([^\"']+)[\"']").find(attrs)?.groupValues?.get(1)?.replace("&amp;", "&")?.trim()
                val fileposVal = Regex("(?is)\\bfilepos\\s*=\\s*[\"']?(\\d+)[\"']?").find(attrs)?.groupValues?.get(1)?.trim()
                val target = hrefVal ?: fileposVal?.let { "filepos:$it" }
                val label = stripTags(inner)
                val anchorPrefix = if (!idVal.isNullOrEmpty()) "@@ANCHOR@@$idVal@@ENDANCHOR@@" else ""
                if (!target.isNullOrEmpty() && label.isNotEmpty()) {
                    val safeTarget = target.replace("@@", "")
                    val safeLabel = label.replace("@@", "")
                    "$anchorPrefix@@LINK_INLINE@@$safeTarget@@LBL@@$safeLabel@@ENDLINK_INLINE@@"
                } else {
                    "$anchorPrefix$inner"
                }
            }

        val tagged = withAnchors
            .replace(Regex("(?is)<img\\b([^>]*)>")) { match ->
                val attrs = match.groupValues[1]
                val srcMatch = Regex("(?is)(?:\\bsrc|\\bdata-src|\\bxlink:href)\\s*=\\s*[\"']([^\"']+)[\"']").find(attrs)
                val altMatch = Regex("(?is)\\balt\\s*=\\s*[\"']([^\"']*)[\"']").find(attrs)
                val src = srcMatch?.groupValues?.get(1)?.replace("&amp;", "&")?.trim().orEmpty()
                val alt = altMatch?.groupValues?.get(1)?.trim().orEmpty()
                if (src.isNotEmpty()) "\n@@IMG@@$src@@ALT@@$alt@@ENDIMG@@\n" else ""
            }
            .replace(Regex("(?is)<h1\\b([^>]*)>(.*?)</h1>")) { m ->
                val idVal = Regex("(?is)\\b(?:id|name)\\s*=\\s*[\"']([^\"']+)[\"']").find(m.groupValues[1])?.groupValues?.get(1)?.trim().orEmpty()
                "\n@@H1@@[id=$idVal]" + stripLinkMarkers(stripTags(m.groupValues[2])) + "\n"
            }
            .replace(Regex("(?is)<h2\\b([^>]*)>(.*?)</h2>")) { m ->
                val idVal = Regex("(?is)\\b(?:id|name)\\s*=\\s*[\"']([^\"']+)[\"']").find(m.groupValues[1])?.groupValues?.get(1)?.trim().orEmpty()
                "\n@@H2@@[id=$idVal]" + stripLinkMarkers(stripTags(m.groupValues[2])) + "\n"
            }
            .replace(Regex("(?is)<h[3-6]\\b([^>]*)>(.*?)</h[3-6]>")) { m ->
                val idVal = Regex("(?is)\\b(?:id|name)\\s*=\\s*[\"']([^\"']+)[\"']").find(m.groupValues[1])?.groupValues?.get(1)?.trim().orEmpty()
                "\n@@H3@@[id=$idVal]" + stripLinkMarkers(stripTags(m.groupValues[2])) + "\n"
            }
            .replace(Regex("(?is)<blockquote[^>]*>(.*?)</blockquote>")) {
                "\n@@QUOTE@@" + stripLinkMarkers(stripTags(it.groupValues[1])) + "\n"
            }
            .replace(Regex("(?is)<pre[^>]*>(.*?)</pre>")) {
                "\n@@CODE@@" + stripLinkMarkers(stripTags(it.groupValues[1])) + "\n"
            }
            .replace(Regex("(?is)<br\\s*/?>"), "\n")
            .replace(Regex("(?is)</(?:p|div|li|dt|dd|tr)>"), "\n</p>")

        val plain = Html.fromHtml(tagged, Html.FROM_HTML_MODE_COMPACT).toString()
        val blocks = mutableListOf<DocumentBlock>()
        val paragraphs = mutableListOf<String>()
        var pendingAnchor: String? = null
        val anchorRegex = Regex("@@ANCHOR@@(.*?)@@ENDANCHOR@@")
        val linkRegex = Regex("@@LINK_INLINE@@(.*?)@@LBL@@(.*?)@@ENDLINK_INLINE@@")

        plain.split(Regex("\n+")).forEach { rawLine ->
            var line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            val anchorMatches = anchorRegex.findAll(line).toList()
            if (anchorMatches.isNotEmpty() && pendingAnchor == null) {
                pendingAnchor = anchorMatches.first().groupValues[1].trim().takeIf { it.isNotEmpty() }
            }
            line = anchorRegex.replace(line, "").trim()
            if (line.isEmpty()) return@forEach

            if (line.startsWith("@@IMG@@")) {
                val imgPayload = line.removePrefix("@@IMG@@").removeSuffix("@@ENDIMG@@")
                val srcPart = imgPayload.substringBefore("@@ALT@@").trim()
                val altPart = imgPayload.substringAfter("@@ALT@@", "").trim()
                val localPath = imageResolver(srcPart)
                if (!localPath.isNullOrBlank()) {
                    blocks.add(
                        DocumentBlock(
                            kind = BlockKind.IMAGE,
                            text = altPart,
                            imagePath = localPath,
                            anchorId = pendingAnchor
                        )
                    )
                    pendingAnchor = null
                }
                return@forEach
            }

            if (line.startsWith("@@H1@@") || line.startsWith("@@H2@@") || line.startsWith("@@H3@@")) {
                val kind = when {
                    line.startsWith("@@H1@@") -> BlockKind.HEADING_1
                    line.startsWith("@@H2@@") -> BlockKind.HEADING_2
                    else -> BlockKind.HEADING_3
                }
                val rest = line.substringAfter("@@H1@@")
                    .let { if (line.startsWith("@@H2@@")) line.substringAfter("@@H2@@") else it }
                    .let { if (line.startsWith("@@H3@@")) line.substringAfter("@@H3@@") else it }
                val inlineId = Regex("^\\[id=([^\\]]*)\\]").find(rest)?.groupValues?.get(1)?.trim().orEmpty()
                val cleanHeading = stripLinkMarkers(rest.replace(Regex("^\\[id=[^\\]]*\\]"), "")).trim()
                val resolvedAnchor = inlineId.ifEmpty { pendingAnchor } ?: "h-auto-${blocks.size}"
                pendingAnchor = null
                if (cleanHeading.isNotEmpty()) {
                    blocks.add(DocumentBlock(kind = kind, text = cleanHeading, anchorId = resolvedAnchor))
                    paragraphs.add(cleanHeading)
                }
                return@forEach
            }

            if (line.startsWith("@@QUOTE@@") || line.startsWith("@@CODE@@")) {
                val kind = if (line.startsWith("@@QUOTE@@")) BlockKind.QUOTE else BlockKind.CODE
                val prefix = if (kind == BlockKind.QUOTE) "@@QUOTE@@" else "@@CODE@@"
                val bodyText = stripLinkMarkers(line.removePrefix(prefix)).trim()
                val anchor = pendingAnchor
                pendingAnchor = null
                if (bodyText.isNotEmpty()) {
                    blocks.add(DocumentBlock(kind = kind, text = bodyText, anchorId = anchor))
                    paragraphs.add(bodyText)
                }
                return@forEach
            }

            // Check if line represents clickable TOC / navigation link(s)
            val linkMatches = linkRegex.findAll(line).toList()
            if (linkMatches.isNotEmpty()) {
                val nonLinkText = linkRegex.replace(line, "").trim()
                val totalLinkChars = linkMatches.sumOf { it.groupValues[2].trim().length }
                val treatAsTocLinks = nonLinkText.length <= 10 || totalLinkChars >= nonLinkText.length
                if (treatAsTocLinks) {
                    val anchor = pendingAnchor
                    pendingAnchor = null
                    if (linkMatches.size == 1) {
                        val m = linkMatches.first()
                        val target = m.groupValues[1].trim()
                        val label = line.replace(m.value, m.groupValues[2].trim()).let { linkRegex.replace(it, "$2") }.trim()
                        val (destUnit, destAnchor) = linkResolver(target)
                        if (label.isNotEmpty()) {
                            blocks.add(
                                DocumentBlock(
                                    kind = BlockKind.TOC_LINK,
                                    text = label,
                                    anchorId = anchor,
                                    linkUnitIndex = destUnit,
                                    linkAnchorId = destAnchor ?: target.takeIf { it.startsWith("#") || it.startsWith("filepos:") }
                                )
                            )
                            paragraphs.add(label)
                        }
                    } else {
                        linkMatches.forEachIndexed { idx, m ->
                            val target = m.groupValues[1].trim()
                            val label = m.groupValues[2].trim()
                            val (destUnit, destAnchor) = linkResolver(target)
                            if (label.isNotEmpty()) {
                                blocks.add(
                                    DocumentBlock(
                                        kind = BlockKind.TOC_LINK,
                                        text = label,
                                        anchorId = if (idx == 0) anchor else null,
                                        linkUnitIndex = destUnit,
                                        linkAnchorId = destAnchor ?: target.takeIf { it.startsWith("#") || it.startsWith("filepos:") }
                                    )
                                )
                                paragraphs.add(label)
                            }
                        }
                    }
                    return@forEach
                }
            }

            val cleanBody = stripLinkMarkers(line).trim()
            val anchor = pendingAnchor
            pendingAnchor = null
            if (cleanBody.isNotEmpty()) {
                blocks.add(DocumentBlock(kind = BlockKind.BODY, text = cleanBody, anchorId = anchor))
                paragraphs.add(cleanBody)
            }
        }
        return blocks to paragraphs
    }

    private fun stripLinkMarkers(text: String): String {
        return text.replace(Regex("@@LINK_INLINE@@.*?@@LBL@@(.*?)@@ENDLINK_INLINE@@"), "$1")
            .replace(Regex("@@ANCHOR@@.*?@@ENDANCHOR@@"), "")
    }

    private fun stripTags(fragment: String): String {
        return Html.fromHtml(fragment, Html.FROM_HTML_MODE_COMPACT)
            .toString()
            .replace("\n", " ")
            .trim()
    }

    private fun buildMarkdownContent(
        raw: String,
        title: String,
        author: String,
        imgDir: File? = null
    ): ParsedBookContent {
        val dataCounter = intArrayOf(0)
        val lines = raw.replace("\r\n", "\n").split("\n")
        val outline = mutableListOf<OutlineNode>()
        val sections = mutableListOf<DocumentSection>()

        var currentSectionTitle = title
        val currentBlocks = mutableListOf<DocumentBlock>()
        val currentParagraphs = mutableListOf<String>()
        var inCodeBlock = false
        val codeBuffer = StringBuilder()

        fun flushSection() {
            if (currentBlocks.isNotEmpty()) {
                val plain = currentParagraphs.joinToString("\n\n")
                sections.add(
                    DocumentSection(
                        title = currentSectionTitle,
                        paragraphs = currentParagraphs.toList(),
                        plainText = plain,
                        blocks = currentBlocks.toList()
                    )
                )
                currentBlocks.clear()
                currentParagraphs.clear()
            }
        }

        val h2Count = lines.count { it.trim().startsWith("## ") }

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("```")) {
                if (inCodeBlock) {
                    val codeText = codeBuffer.toString().trimEnd()
                    if (codeText.isNotEmpty()) {
                        currentBlocks.add(DocumentBlock(BlockKind.CODE, codeText))
                        currentParagraphs.add(codeText)
                    }
                    codeBuffer.clear()
                    inCodeBlock = false
                } else {
                    inCodeBlock = true
                }
                continue
            }
            if (inCodeBlock) {
                codeBuffer.appendLine(line)
                continue
            }

            when {
                trimmed.startsWith("###") -> {
                    val heading = trimmed.dropWhile { it == '#' }.trim()
                    if (heading.isNotEmpty()) {
                        val anchor = "md-h-${sections.size}-${currentBlocks.size}"
                        outline.add(OutlineNode(heading, 3, sections.size, anchor))
                        currentBlocks.add(DocumentBlock(BlockKind.HEADING_3, heading, anchorId = anchor))
                        currentParagraphs.add(heading)
                    }
                }
                trimmed.startsWith("##") -> {
                    val heading = trimmed.dropWhile { it == '#' }.trim()
                    if (heading.isNotEmpty()) {
                        if (h2Count >= 2 && currentBlocks.isNotEmpty()) {
                            flushSection()
                        }
                        if (h2Count >= 2) {
                            currentSectionTitle = heading
                        }
                        val anchor = "md-h-${sections.size}-${currentBlocks.size}"
                        outline.add(OutlineNode(heading, 2, sections.size, anchor))
                        currentBlocks.add(DocumentBlock(BlockKind.HEADING_2, heading, anchorId = anchor))
                        currentParagraphs.add(heading)
                    }
                }
                trimmed.startsWith("#") -> {
                    val heading = trimmed.dropWhile { it == '#' }.trim()
                    if (heading.isNotEmpty()) {
                        val anchor = "md-h-${sections.size}-${currentBlocks.size}"
                        outline.add(OutlineNode(heading, 1, sections.size, anchor))
                        currentBlocks.add(DocumentBlock(BlockKind.HEADING_1, heading, anchorId = anchor))
                        currentParagraphs.add(heading)
                    }
                }
                trimmed.startsWith(">") -> {
                    val quote = trimmed.dropWhile { it == '>' || it == ' ' }
                        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
                        .replace(Regex("\\*(.+?)\\*"), "$1")
                        .trim()
                    if (quote.isNotEmpty()) {
                        currentBlocks.add(DocumentBlock(BlockKind.QUOTE, quote))
                        currentParagraphs.add(quote)
                    }
                }
                trimmed == "---" || trimmed == "***" -> {
                    // visual separator handled by layout spacing
                }
                trimmed.startsWith("![") -> {
                    val imgMatch = Regex("^!\\[([^\\]]*)]\\(([^)\\s]+)(?:\\s+\"[^\"]*\")?\\)").find(trimmed)
                    if (imgMatch != null && imgDir != null) {
                        val alt = imgMatch.groupValues[1].trim()
                        val src = imgMatch.groupValues[2].trim()
                        val localPath = saveDataUriImage(src, imgDir, dataCounter)
                        if (localPath != null) {
                            currentBlocks.add(DocumentBlock(BlockKind.IMAGE, alt, imagePath = localPath))
                        } else if (alt.isNotEmpty()) {
                            currentBlocks.add(DocumentBlock(BlockKind.BODY, alt))
                            currentParagraphs.add(alt)
                        }
                    }
                }
                trimmed.isNotEmpty() -> {
                    val cleaned = trimmed
                        .replace(Regex("!\\[([^\\]]*)]\\([^)]*\\)"), "$1")
                        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
                        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
                        .replace(Regex("__(.+?)__"), "$1")
                        .replace(Regex("`([^`]+)`"), "$1")
                        .trim()
                    if (cleaned.isNotEmpty()) {
                        currentBlocks.add(DocumentBlock(BlockKind.BODY, cleaned))
                        currentParagraphs.add(cleaned)
                    }
                }
            }
        }
        flushSection()

        if (sections.isEmpty()) {
            sections.add(DocumentSection(title = title, paragraphs = listOf(raw), plainText = raw))
        }

        return ParsedBookContent(
            format = DocumentFormat.MARKDOWN,
            title = title,
            author = author,
            outline = outline.ifEmpty {
                sections.mapIndexed { idx, s -> OutlineNode(s.title, 1, idx) }
            },
            sections = sections,
            plainChunks = sections.map { it.title to it.plainText },
            cleanup = { imgDir?.let { runCatching { it.deleteRecursively() } } }
        )
    }

    private fun parseTxt(
        context: Context,
        uri: Uri,
        title: String,
        author: String
    ): ParsedBookContent {
        val raw = decodeSmartText(readBytes(context, uri))
        return buildTxtContent(raw, title, author)
    }

    private fun buildTxtContent(raw: String, title: String, author: String): ParsedBookContent {
        val chapterRegex = Regex("^\\s*(第[零一二三四五六七八九十百千万\\d]+[章节回卷集篇部].*|Chapter\\s+\\d+.*|序[章言]?|楔子|后记)\\s*$")
        val lines = raw.replace("\r\n", "\n").split("\n")
        val sections = mutableListOf<DocumentSection>()
        var currentTitle = title
        val currentParas = mutableListOf<String>()

        for (line in lines) {
            val t = line.trim()
            if (chapterRegex.matches(t) && t.length <= 42) {
                if (currentParas.isNotEmpty()) {
                    sections.add(
                        DocumentSection(
                            title = currentTitle,
                            paragraphs = currentParas.toList(),
                            plainText = currentParas.joinToString("\n\n"),
                            blocks = currentParas.map { DocumentBlock(BlockKind.BODY, it) }
                        )
                    )
                    currentParas.clear()
                }
                currentTitle = t
            } else if (t.isNotEmpty()) {
                currentParas.add(t)
            }
        }
        if (currentParas.isNotEmpty() || sections.isEmpty()) {
            sections.add(
                DocumentSection(
                    title = currentTitle,
                    paragraphs = currentParas.toList(),
                    plainText = currentParas.joinToString("\n\n"),
                    blocks = currentParas.map { DocumentBlock(BlockKind.BODY, it) }
                )
            )
        }

        return ParsedBookContent(
            format = DocumentFormat.TXT,
            title = title,
            author = author,
            outline = sections.mapIndexed { idx, s -> OutlineNode(s.title, 1, idx) },
            sections = sections,
            plainChunks = sections.map { it.title to "${it.title}\n${it.plainText}" }
        )
    }

    private fun parseHtml(
        context: Context,
        uri: Uri,
        title: String,
        author: String
    ): ParsedBookContent {
        val raw = decodeSmartText(readBytes(context, uri))
        val imgDir = File(context.cacheDir, "html_imgs_${System.currentTimeMillis()}").apply { mkdirs() }
        val dataCounter = intArrayOf(0)
        val htmlBlocksAndParas = extractHtmlBlocks(
            rawHtml = raw,
            linkResolver = { rawHref ->
                val trimmedHref = rawHref.trim()
                if (trimmedHref.startsWith("#") && trimmedHref.length > 1) {
                    0 to trimmedHref.removePrefix("#")
                } else {
                    null to null
                }
            },
            imageResolver = { src ->
                saveDataUriImage(src, imgDir, dataCounter)
            }
        )
        val blocks = htmlBlocksAndParas.first
        val paras = htmlBlocksAndParas.second
        val plain = paras.joinToString("\n\n")
        return ParsedBookContent(
            format = DocumentFormat.HTML,
            title = title,
            author = author,
            outline = blocks.filter {
                it.kind == BlockKind.HEADING_1 || it.kind == BlockKind.HEADING_2 || it.kind == BlockKind.HEADING_3
            }.map {
                val lvl = when (it.kind) {
                    BlockKind.HEADING_1 -> 1
                    BlockKind.HEADING_2 -> 2
                    else -> 3
                }
                OutlineNode(it.text, lvl, 0, it.anchorId)
            }.ifEmpty { listOf(OutlineNode(title, 1, 0)) },
            sections = listOf(DocumentSection(title, paras, plain, blocks)),
            plainChunks = listOf("网页正文" to plain),
            cleanup = { runCatching { imgDir.deleteRecursively() } }
        )
    }

    private fun parseJson(
        context: Context,
        uri: Uri,
        title: String,
        author: String
    ): ParsedBookContent {
        val raw = decodeSmartText(readBytes(context, uri)).trim()
        val pretty = runCatching {
            when {
                raw.startsWith("{") -> JSONObject(raw).toString(2)
                raw.startsWith("[") -> JSONArray(raw).toString(2)
                else -> raw
            }
        }.getOrDefault(raw)
        val lines = pretty.split("\n")
        return ParsedBookContent(
            format = DocumentFormat.JSON,
            title = title,
            author = author,
            outline = listOf(OutlineNode("JSON 结构", 1, 0)),
            codeLines = lines,
            plainChunks = listOf("JSON" to pretty)
        )
    }

    private fun parseCode(
        context: Context,
        uri: Uri,
        title: String,
        author: String
    ): ParsedBookContent {
        val raw = decodeSmartText(readBytes(context, uri))
        val lines = raw.replace("\r\n", "\n").split("\n")
        return ParsedBookContent(
            format = DocumentFormat.CODE,
            title = title,
            author = author,
            outline = listOf(OutlineNode(title, 1, 0)),
            codeLines = lines,
            plainChunks = listOf("源码" to raw)
        )
    }

    private fun parseSample(key: String, title: String, author: String): ParsedBookContent {
        return when (key) {
            "arch-md" -> buildMarkdownContent(
                """
                # 建筑与光的诗学：纸本随笔集

                > 光不是照亮物体的附属物，而是勾勒体量边界、赋予空间以时间维度的无形材料。

                ## 一、 黎明中的拱券与阴影
                当我们步入一座由暖色石灰岩砌筑的回廊，清晨第一缕斜射光掠过券顶的倒角，地面上便浮现出与建筑本身同样严密的几何秩序。真正的阅读空间亦复如是：空白页边距并非浪费，而是让目光得以喘息的庭院。

                ## 二、 材质的触感与阅读耐力
                手工纸张表面细微的纤维起伏，使光线产生柔和的漫反射。在移动端高分屏上模拟这种温润质感，核心在于抑制纯黑与纯白之间的生硬对撞，改用深炭墨色配以微暖米白纸底。

                ## 三、 听觉维度的延展
                在通勤途中或闭目养神时，借助原生 TextToSpeech 与后台锁屏媒体控制，可将书页逐句朗读出来，支持语速、音调调节与定时停止。
                """.trimIndent(),
                title,
                author
            )
            "botanical-txt" -> buildTxtContent(
                """
                第一章 春霖与新芽
                清明过后，连日细雨润透了庭前青石。老银杏树的枝梢悄然抽出淡黄绿色的小叶，折扇般的轮廓在微风里轻轻舒展。

                第二章 盛夏竹影
                入伏之后，日影正午时分几乎垂直落下。午后最宜在羊皮纸色底的书卷前静坐半晌，泡一盏清茶，听窗外蝉鸣。

                第三章 秋霜染金
                十月下旬，北风微凉，银杏叶自边缘开始转作澄明金黄。此刻开启语音朗读，设定三十分钟后自动停止，别有一番静气。

                第四章 冬夜炉火
                大雪节气一过，案头切换至深邃夜读主题，暖灰色的文字安静浮现于炭黑纸面之上。
                """.trimIndent(),
                title,
                author
            )
            else -> {
                val csv = """
                    编号,书目名称,格式分类,当前进度,所属专题
                    CAT-01,建筑与光的诗学,Markdown,30%,空间与排版
                    CAT-02,银杏手札,TXT 纯文本,25%,古典随笔
                    CAT-03,近代字体排印史论,EPUB 电子书,78%,出版史料
                    CAT-04,数字文献保存规范,PDF 版式文档,45%,工程标准
                """.trimIndent()
                val table = parseCsvString(csv, ',')
                ParsedBookContent(
                    format = DocumentFormat.CSV,
                    title = title,
                    author = author,
                    outline = listOf(OutlineNode(table.name, 1, 0)),
                    sheets = listOf(table),
                    plainChunks = listOf(table.name to csv)
                )
            }
        }
    }
}
