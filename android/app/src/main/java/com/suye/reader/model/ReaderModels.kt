package com.suye.reader.model

import android.graphics.Bitmap
import androidx.room.Entity
import androidx.room.PrimaryKey

enum class DocumentFormat(val label: String) {
    PDF("PDF"),
    EPUB("EPUB"),
    MOBI("MOBI"),
    AZW3("AZW3"),
    DOCX("DOCX"),
    XLSX("XLSX"),
    CSV("CSV"),
    CBZ("CBZ"),
    IMAGE("图像"),
    MARKDOWN("Markdown"),
    TXT("TXT"),
    HTML("HTML"),
    JSON("JSON"),
    CODE("代码");

    companion object {
        fun fromExtension(ext: String): DocumentFormat? {
            return when (ext.lowercase()) {
                "pdf" -> PDF
                "epub" -> EPUB
                "mobi", "prc" -> MOBI
                "azw3", "azw" -> AZW3
                "docx" -> DOCX
                "xlsx", "xls" -> XLSX
                "csv", "tsv" -> CSV
                "cbz" -> CBZ
                "png", "jpg", "jpeg", "webp", "gif", "bmp" -> IMAGE
                "md", "markdown" -> MARKDOWN
                "txt", "log" -> TXT
                "html", "htm" -> HTML
                "json" -> JSON
                "xml", "yaml", "yml", "kt", "java", "ts", "tsx", "js", "py", "rs", "go", "c", "cpp", "css", "sql", "sh" -> CODE
                else -> null
            }
        }
    }
}

enum class ThemeMode(val label: String) {
    DAY("日间纸白"),
    SEPIA("羊皮纸"),
    NIGHT("深邃夜间")
}

enum class ReaderFontFamily(val label: String) {
    SERIF("宋体"),
    SANS("黑体"),
    KAI("楷韵"),
    MONO("等宽")
}

enum class MarginPreset(val label: String, val horizontalDp: Int) {
    NARROW("窄边距", 14),
    MEDIUM("适中", 24),
    WIDE("宽留白", 36)
}

enum class PageLayoutMode(val label: String) {
    PAGINATED("左右分页"),
    SCROLL("连续滚动")
}

enum class ComicViewMode(val label: String) {
    SINGLE("单页翻阅"),
    WEBTOON("条漫长图")
}

enum class HighlightColor(val key: String, val label: String, val argb: Long) {
    AMBER("amber", "琥珀", 0x59F59E0B),
    SAGE("sage", "青绿", 0x4A22C55E),
    SKY("sky", "天青", 0x4A38BDF8),
    TERRACOTTA("terracotta", "赤陶", 0x4AEA580C);

    companion object {
        fun fromKey(key: String?): HighlightColor {
            return entries.firstOrNull { it.key == key } ?: AMBER
        }
    }
}

enum class BlockKind {
    HEADING_1,
    HEADING_2,
    HEADING_3,
    QUOTE,
    CODE,
    IMAGE,
    TOC_LINK,
    BODY
}

data class DocumentBlock(
    val kind: BlockKind,
    val text: String,
    val imagePath: String? = null,
    val anchorId: String? = null,
    val linkUnitIndex: Int? = null,
    val linkAnchorId: String? = null
)

@Entity(tableName = "books")
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val formatName: String,
    val extension: String,
    val uriString: String,
    val fileSize: Long,
    val addedAt: Long,
    val lastReadAt: Long,
    val progress: Int = 0,
    val currentUnitIndex: Int = 0,
    val currentOffset: Int = 0,
    val totalUnits: Int = 1,
    val isSample: Boolean = false,
    val sampleKey: String? = null
) {
    val format: DocumentFormat
        get() = runCatching { DocumentFormat.valueOf(formatName) }.getOrDefault(DocumentFormat.TXT)
}

@Entity(tableName = "annotations")
data class AnnotationEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val kind: String, // "bookmark", "highlight", "note"
    val unitIndex: Int,
    val unitLabel: String,
    val quote: String,
    val note: String? = null,
    val colorKey: String = "amber",
    val createdAt: Long
)

data class ReaderSettings(
    val theme: ThemeMode = ThemeMode.DAY,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.SERIF,
    val fontSizeSp: Float = 18f,
    val lineHeightMultiplier: Float = 1.75f,
    val paragraphSpacingDp: Float = 14f,
    val marginPreset: MarginPreset = MarginPreset.MEDIUM,
    val firstLineIndent: Boolean = false,
    val pageLayout: PageLayoutMode = PageLayoutMode.PAGINATED,
    val comicViewMode: ComicViewMode = ComicViewMode.SINGLE,
    val volumeKeyTurnPage: Boolean = true,
    val keepScreenOn: Boolean = false,
    val brightness: Float = 1f,
    val ttsRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val ttsSleepMinutes: Int = 0,
    val ttsStopAfterChapter: Boolean = false,
    val ttsEnginePackage: String = "",
    val ttsVoiceName: String = "",
    val bookshelfGridView: Boolean = true
)

data class OutlineNode(
    val title: String,
    val level: Int,
    val unitIndex: Int,
    val anchorId: String? = null
)

data class DocumentSection(
    val title: String,
    val paragraphs: List<String>,
    val plainText: String,
    val blocks: List<DocumentBlock> = paragraphs.map { DocumentBlock(BlockKind.BODY, it) }
)

data class SheetTable(
    val name: String,
    val headers: List<String>,
    val rows: List<List<String>>
)

data class ParsedBookContent(
    val format: DocumentFormat,
    val title: String,
    val author: String,
    val outline: List<OutlineNode>,
    val sections: List<DocumentSection> = emptyList(),
    val sheets: List<SheetTable> = emptyList(),
    val pdfPageCount: Int = 0,
    val comicImagePaths: List<String> = emptyList(),
    val codeLines: List<String> = emptyList(),
    val plainChunks: List<Pair<String, String>> = emptyList(),
    val pdfRendererLoader: (suspend (Int) -> Bitmap?)? = null,
    val cleanup: () -> Unit = {}
)

data class TtsEngineInfo(
    val packageName: String,
    val label: String,
    val isSystemDefault: Boolean = false
)

data class TtsVoiceInfo(
    val name: String,
    val localeLabel: String,
    val isNetworkRequired: Boolean = false
)

data class TtsPlaybackState(
    val isPlaying: Boolean = false,
    val bookId: String = "",
    val bookTitle: String = "",
    val currentSentenceIndex: Int = 0,
    val totalSentences: Int = 0,
    val currentUnitIndex: Int = 0,
    val currentUnitLabel: String = "",
    val currentSentenceText: String = "",
    val currentSentenceCharOffset: Int = 0,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val sleepRemainingSeconds: Int = 0,
    val stopAfterChapter: Boolean = false,
    val availableEngines: List<TtsEngineInfo> = emptyList(),
    val selectedEnginePackage: String = "",
    val activeEnginePackage: String = "",
    val activeEngineLabel: String = "",
    val availableVoices: List<TtsVoiceInfo> = emptyList(),
    val selectedVoiceName: String = ""
)
