package com.suye.reader.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suye.reader.model.AnnotationEntity
import com.suye.reader.model.BlockKind
import com.suye.reader.model.BookEntity
import com.suye.reader.model.ComicViewMode
import com.suye.reader.model.DocumentBlock
import com.suye.reader.model.DocumentFormat
import com.suye.reader.model.HighlightColor
import com.suye.reader.model.MarginPreset
import com.suye.reader.model.PageLayoutMode
import com.suye.reader.model.ParsedBookContent
import com.suye.reader.model.ReaderFontFamily
import com.suye.reader.model.ReaderSettings
import com.suye.reader.model.ThemeMode
import com.suye.reader.model.TtsPlaybackState
import com.suye.reader.ui.theme.LocalPaperColors
import com.suye.reader.ui.theme.PaperColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.roundToInt

private data class SelectionToolbarPayload(
    val anchorRect: Rect,
    val onCopyRequested: (() -> Unit)?,
    val onSelectAllRequested: (() -> Unit)?
)

private class SuyeCustomTextToolbar(
    private val onShow: (SelectionToolbarPayload) -> Unit,
    private val onHide: () -> Unit
) : TextToolbar {
    private var _status by mutableStateOf(TextToolbarStatus.Hidden)
    override val status: TextToolbarStatus
        get() = _status

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        _status = TextToolbarStatus.Shown
        onShow(SelectionToolbarPayload(rect, onCopyRequested, onSelectAllRequested))
    }

    override fun hide() {
        _status = TextToolbarStatus.Hidden
        onHide()
    }
}

private data class ReaderPageSlice(
    val sectionIndex: Int,
    val sectionTitle: String,
    val blocks: List<DocumentBlock>,
    val pageInSection: Int,
    val sectionTotalPages: Int,
    val startCharOffset: Int = 0,
    val endCharOffset: Int = 0
)

private data class AnchorJumpTarget(
    val unitIndex: Int,
    val anchorId: String? = null,
    val title: String? = null
)

private data class VisibleTtsAnchor(
    val unitIndex: Int = 0,
    val anchorText: String? = null,
    val charOffsetHint: Int = -1
)

private data class NoteComposerState(
    val existingId: String? = null,
    val unitIndex: Int,
    val quote: String,
    val draft: String,
    val colorKey: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    book: BookEntity,
    content: ParsedBookContent,
    annotations: List<AnnotationEntity>,
    settings: ReaderSettings,
    ttsState: TtsPlaybackState,
    volumeKeyEvents: SharedFlow<Int>,
    onBack: () -> Unit,
    onProgressChange: (unitIndex: Int, offset: Int, progressPercent: Int, totalUnits: Int) -> Unit,
    onSettingsChange: (ReaderSettings) -> Unit,
    onToggleBookmark: (unitIndex: Int, unitLabel: String, preview: String) -> Unit,
    onAddHighlightOrNote: (unitIndex: Int, unitLabel: String, quote: String, note: String?, colorKey: String) -> Unit,
    onUpdateAnnotation: (id: String, note: String?, colorKey: String) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onOpenTts: (startUnitIndex: Int, anchorText: String?, charHint: Int, autoPlay: Boolean) -> Unit,
    onTtsPlayPause: () -> Unit,
    onTtsPrev: () -> Unit,
    onTtsNext: () -> Unit,
    onTtsRateChange: (Float) -> Unit,
    onTtsPitchChange: (Float) -> Unit,
    onTtsSleepMinutes: (Int) -> Unit,
    onTtsStopAfterChapter: (Boolean) -> Unit,
    onSelectTtsEngine: (String) -> Unit,
    onSelectTtsVoice: (String) -> Unit,
    onRefreshTtsEngines: () -> Unit,
    onOpenSystemTtsSettings: () -> Unit
) {
    val paper = LocalPaperColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val clipboardManager = LocalClipboardManager.current

    val totalUnits = remember(content) {
        when (content.format) {
            DocumentFormat.PDF -> content.pdfPageCount.coerceAtLeast(1)
            DocumentFormat.CBZ, DocumentFormat.IMAGE -> content.comicImagePaths.size.coerceAtLeast(1)
            DocumentFormat.XLSX, DocumentFormat.CSV -> content.sheets.size.coerceAtLeast(1)
            DocumentFormat.JSON, DocumentFormat.CODE -> 1
            else -> content.sections.size.coerceAtLeast(1)
        }
    }

    var currentUnitIndex by remember(book.id) {
        mutableIntStateOf(book.currentUnitIndex.coerceIn(0, (totalUnits - 1).coerceAtLeast(0)))
    }
    var currentOffset by remember(book.id) {
        mutableIntStateOf(book.currentOffset.coerceAtLeast(0))
    }
    var anchorJumpTarget by remember(book.id) { mutableStateOf<AnchorJumpTarget?>(null) }
    var anchorJumpNonce by remember(book.id) { mutableIntStateOf(0) }
    var visibleTtsAnchor by remember(book.id) {
        mutableStateOf(VisibleTtsAnchor(unitIndex = currentUnitIndex))
    }

    // Immersive reading bars visibility (default true on non-prose sheets/code, false/toggleable on books)
    var showBars by remember(book.id) { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var initialTocTab by remember { mutableIntStateOf(0) }
    var showTypographySheet by remember { mutableStateOf(false) }
    var showTtsBar by remember { mutableStateOf(false) }
    var showTtsEngineSheet by remember { mutableStateOf(false) }

    var noteComposer by remember { mutableStateOf<NoteComposerState?>(null) }
    var activeSelectionPayload by remember { mutableStateOf<SelectionToolbarPayload?>(null) }
    var previewImagePath by remember { mutableStateOf<String?>(null) }
    var readerViewportWidthPx by remember { mutableIntStateOf(1080) }
    var readerViewportHeightPx by remember { mutableIntStateOf(1920) }

    // Edge-swipe reading adjustments: left edge = brightness, right edge = font size.
    // Kept in step with the latest settings so drag callbacks never use a stale copy.
    val latestSettings by rememberUpdatedState(settings)
    var edgeHint by remember { mutableStateOf<String?>(null) }
    var dragBrightness by remember { mutableFloatStateOf(1f) }
    var dragFontSize by remember { mutableFloatStateOf(18f) }
    // Gestures stay off while any sheet / composer / selection toolbar is open, so a
    // vertical drag there never leaks into a brightness or font-size change.
    val edgeGesturesEnabled =
        previewImagePath == null &&
            !showTypographySheet &&
            !showTocSheet &&
            !showTtsEngineSheet &&
            noteComposer == null &&
            activeSelectionPayload == null
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp

    val customToolbar = remember {
        SuyeCustomTextToolbar(
            onShow = { payload -> activeSelectionPayload = payload },
            onHide = { activeSelectionPayload = null }
        )
    }

    val isProseFormat = content.format in setOf(
        DocumentFormat.EPUB,
        DocumentFormat.MOBI,
        DocumentFormat.AZW3,
        DocumentFormat.DOCX,
        DocumentFormat.MARKDOWN,
        DocumentFormat.TXT,
        DocumentFormat.HTML
    )
    val isComicFormat = content.format == DocumentFormat.CBZ || content.format == DocumentFormat.IMAGE
    val isCodeFormat = content.format == DocumentFormat.JSON || content.format == DocumentFormat.CODE

    val hasBookmarkHere = annotations.any { it.kind == "bookmark" && it.unitIndex == currentUnitIndex }
    val progressPercent = remember(currentUnitIndex, currentOffset, totalUnits, isProseFormat, isCodeFormat, content) {
        when {
            isProseFormat -> {
                val secLen = content.sections.getOrNull(currentUnitIndex)?.plainText?.length?.coerceAtLeast(1) ?: 1
                val intra = (currentOffset.toFloat() / secLen).coerceIn(0f, 1f)
                if (totalUnits <= 1) {
                    (intra * 100f).roundToInt().coerceIn(if (currentOffset > 0) 1 else 0, 100)
                } else {
                    (((currentUnitIndex + intra) / totalUnits) * 100f).roundToInt().coerceIn(if (currentUnitIndex > 0 || currentOffset > 0) 1 else 0, 100)
                }
            }
            isCodeFormat -> {
                val totalLines = content.codeLines.size.coerceAtLeast(1)
                ((currentOffset.toFloat() / totalLines) * 100f).roundToInt().coerceIn(if (currentOffset > 0) 1 else 0, 100)
            }
            totalUnits <= 1 -> 100
            else -> (((currentUnitIndex + 1) * 100f) / totalUnits).roundToInt().coerceIn(0, 100)
        }
    }

    val latestUnitIndex by rememberUpdatedState(currentUnitIndex)
    val latestOffset by rememberUpdatedState(currentOffset)
    val latestProgress by rememberUpdatedState(progressPercent)
    val latestOnProgressChange by rememberUpdatedState(onProgressChange)

    LaunchedEffect(currentUnitIndex, currentOffset, progressPercent) {
        onProgressChange(currentUnitIndex, currentOffset, progressPercent, totalUnits)
    }

    DisposableEffect(book.id) {
        onDispose {
            latestOnProgressChange(latestUnitIndex, latestOffset, latestProgress, totalUnits)
        }
    }

    fun exitReaderWithSave() {
        latestOnProgressChange(latestUnitIndex, latestOffset, latestProgress, totalUnits)
        onBack()
    }

    fun jumpToTarget(targetUnit: Int?, anchorId: String?, title: String?) {
        var resolvedUnit = targetUnit?.coerceIn(0, (totalUnits - 1).coerceAtLeast(0))
        if (resolvedUnit == null && !anchorId.isNullOrBlank()) {
            val byAnchorSec = content.sections.indexOfFirst { sec ->
                sec.blocks.any { it.anchorId == anchorId }
            }
            if (byAnchorSec >= 0) resolvedUnit = byAnchorSec
        }
        if (resolvedUnit == null && !title.isNullOrBlank()) {
            val clean = title.trim()
            val byOutline = content.outline.firstOrNull {
                it.title.trim().equals(clean, ignoreCase = true) ||
                    it.title.trim().contains(clean, ignoreCase = true) ||
                    clean.contains(it.title.trim(), ignoreCase = true)
            }
            if (byOutline != null) {
                resolvedUnit = byOutline.unitIndex.coerceIn(0, (totalUnits - 1).coerceAtLeast(0))
            } else {
                val bySection = content.sections.indexOfFirst { sec ->
                    sec.title.trim().equals(clean, ignoreCase = true) ||
                        sec.title.trim().contains(clean, ignoreCase = true)
                }
                if (bySection >= 0) resolvedUnit = bySection
            }
        }
        val finalUnit = (resolvedUnit ?: currentUnitIndex).coerceIn(0, (totalUnits - 1).coerceAtLeast(0))
        currentUnitIndex = finalUnit
        anchorJumpTarget = AnchorJumpTarget(unitIndex = finalUnit, anchorId = anchorId, title = title)
        anchorJumpNonce++
    }

    LaunchedEffect(currentUnitIndex, isProseFormat) {
        if (!isProseFormat) {
            visibleTtsAnchor = VisibleTtsAnchor(unitIndex = currentUnitIndex)
        }
    }

    LaunchedEffect(ttsState.isPlaying, ttsState.currentUnitIndex, ttsState.bookId, isProseFormat) {
        if (!isProseFormat && ttsState.isPlaying && ttsState.bookId == book.id) {
            val targetUnit = ttsState.currentUnitIndex.coerceIn(0, (totalUnits - 1).coerceAtLeast(0))
            if (currentUnitIndex != targetUnit) {
                currentUnitIndex = targetUnit
            }
        }
    }

    // Volume-key page turn support
    var pendingPageTurnStep by remember { mutableIntStateOf(0) }
    var pageTurnNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        volumeKeyEvents.collect { delta ->
            pendingPageTurnStep = delta
            pageTurnNonce++
        }
    }

    BackHandler(enabled = true) {
        when {
            previewImagePath != null -> previewImagePath = null
            noteComposer != null -> noteComposer = null
            activeSelectionPayload != null -> customToolbar.hide()
            showTypographySheet -> showTypographySheet = false
            showTocSheet -> showTocSheet = false
            showTtsEngineSheet -> showTtsEngineSheet = false
            showTtsBar -> showTtsBar = false
            showBars -> showBars = false
            else -> exitReaderWithSave()
        }
    }

    fun triggerEdgeTap(globalX: Float, globalY: Float) {
        if (activeSelectionPayload != null) {
            customToolbar.hide()
            return
        }
        val width = readerViewportWidthPx.toFloat().coerceAtLeast(1f)
        val height = readerViewportHeightPx.toFloat().coerceAtLeast(1f)
        val rx = (globalX / width).coerceIn(0f, 1f)
        val ry = (globalY / height).coerceIn(0f, 1f)
        val isPrevZone = rx < 0.22f || (ry >= 0.55f && rx < 0.44f)
        val isNextZone = rx > 0.78f || (ry >= 0.55f && rx > 0.56f)
        when {
            isPrevZone -> {
                pendingPageTurnStep = -1
                pageTurnNonce++
            }
            isNextZone -> {
                pendingPageTurnStep = 1
                pageTurnNonce++
            }
            else -> {
                showBars = !showBars
            }
        }
    }

    fun extractSelectionAndRun(payload: SelectionToolbarPayload, action: (String) -> Unit) {
        payload.onCopyRequested?.invoke()
        val copied = clipboardManager.getText()?.text?.trim().orEmpty()
        customToolbar.hide()
        if (copied.isNotEmpty()) {
            action(copied)
        }
    }

    Scaffold(
        containerColor = paper.background
    ) { _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(paper.background)
                .onSizeChanged {
                    readerViewportWidthPx = it.width
                    readerViewportHeightPx = it.height
                }
        ) {
            // Main Reading Canvas (full-bleed paper, respects status/nav bars cleanly)
            CompositionLocalProvider(LocalTextToolbar provides customToolbar) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    when {
                        content.format == DocumentFormat.PDF -> {
                            PdfReaderCanvas(
                                content = content,
                                currentUnitIndex = currentUnitIndex,
                                totalUnits = totalUnits,
                                pageTurnNonce = pageTurnNonce,
                                pendingStep = pendingPageTurnStep,
                                onUnitChanged = { currentUnitIndex = it },
                                onTapZone = { gx, gy -> triggerEdgeTap(gx, gy) }
                            )
                        }

                        isComicFormat -> {
                            ComicReaderCanvas(
                                content = content,
                                currentUnitIndex = currentUnitIndex,
                                totalUnits = totalUnits,
                                viewMode = settings.comicViewMode,
                                pageTurnNonce = pageTurnNonce,
                                pendingStep = pendingPageTurnStep,
                                onUnitChanged = { currentUnitIndex = it },
                                onTapZone = { gx, gy -> triggerEdgeTap(gx, gy) }
                            )
                        }

                        content.format == DocumentFormat.XLSX || content.format == DocumentFormat.CSV -> {
                            SheetReaderCanvas(
                                content = content,
                                currentUnitIndex = currentUnitIndex,
                                onUnitChanged = { currentUnitIndex = it },
                                onHeaderTap = { showBars = !showBars }
                            )
                        }

                        isCodeFormat -> {
                            CodeReaderCanvas(
                                content = content,
                                settings = settings,
                                initialLineOffset = currentOffset,
                                onOffsetChanged = { currentOffset = it },
                                onTapCenter = { showBars = !showBars }
                            )
                        }

                        else -> {
                            ProseReaderCanvas(
                                bookId = book.id,
                                content = content,
                                annotations = annotations,
                                settings = settings,
                                ttsState = ttsState,
                                currentUnitIndex = currentUnitIndex,
                                initialOffset = currentOffset,
                                anchorJumpTarget = anchorJumpTarget,
                                anchorJumpNonce = anchorJumpNonce,
                                pageTurnNonce = pageTurnNonce,
                                pendingStep = pendingPageTurnStep,
                                onUnitChanged = { currentUnitIndex = it },
                                onOffsetChanged = { currentOffset = it },
                                onTocLinkClick = { linkBlock ->
                                    jumpToTarget(
                                        targetUnit = linkBlock.linkUnitIndex,
                                        anchorId = linkBlock.linkAnchorId,
                                        title = linkBlock.text
                                    )
                                },
                                onVisibleAnchorChanged = { visibleTtsAnchor = it },
                                onTapZone = { gx, gy -> triggerEdgeTap(gx, gy) },
                                onImageClick = { path -> previewImagePath = path },
                                onParagraphQuickNote = { unitIdx, quote ->
                                    noteComposer = NoteComposerState(
                                        existingId = null,
                                        unitIndex = unitIdx,
                                        quote = quote.take(180),
                                        draft = "",
                                        colorKey = HighlightColor.AMBER.key
                                    )
                                },
                                onEditExistingAnnotation = { ann ->
                                    noteComposer = NoteComposerState(
                                        existingId = ann.id,
                                        unitIndex = ann.unitIndex,
                                        quote = ann.quote,
                                        draft = ann.note.orEmpty(),
                                        colorKey = ann.colorKey
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // In-app brightness dimming (left-edge swipe). Plain overlay with no pointer
            // input, so taps and page turns pass straight through to the canvas below.
            val dimAlpha = (1f - settings.brightness).coerceIn(0f, 0.7f)
            if (dimAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = dimAlpha))
                )
            }

            // Edge-swipe zones: left edge adjusts brightness, right edge adjusts font size.
            // detectVerticalDragGestures only claims the gesture once vertical touch slop
            // is passed, so taps (page turn) and horizontal swipes still reach the
            // canvas and the top/bottom bars (which sit above these strips) untouched.
            // 240dp of drag covers the whole range (brightness 0.3..1.0, font size
            // 14..28sp); drag up to increase, down to decrease.
            if (edgeGesturesEnabled) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .width(48.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    dragBrightness = latestSettings.brightness
                                    edgeHint = "亮度 ${(dragBrightness * 100).roundToInt()}%"
                                },
                                onDragEnd = { edgeHint = null },
                                onDragCancel = { edgeHint = null },
                                onVerticalDrag = { _, dragAmount ->
                                    val deltaDp = -dragAmount / density.density
                                    dragBrightness =
                                        (dragBrightness + deltaDp / 240f * 0.7f).coerceIn(0.3f, 1f)
                                    onSettingsChange(latestSettings.copy(brightness = dragBrightness))
                                    edgeHint = "亮度 ${(dragBrightness * 100).roundToInt()}%"
                                }
                            )
                        }
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(48.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    dragFontSize = latestSettings.fontSizeSp
                                    edgeHint = "字号 ${dragFontSize.roundToInt()} sp"
                                },
                                onDragEnd = { edgeHint = null },
                                onDragCancel = { edgeHint = null },
                                onVerticalDrag = { _, dragAmount ->
                                    val deltaDp = -dragAmount / density.density
                                    dragFontSize =
                                        (dragFontSize + deltaDp / 240f * 14f).coerceIn(14f, 28f)
                                    onSettingsChange(latestSettings.copy(fontSizeSp = dragFontSize))
                                    edgeHint = "字号 ${dragFontSize.roundToInt()} sp"
                                }
                            )
                        }
                )
            }

            // Transient value pill while an edge drag is active.
            edgeHint?.let { hint ->
                Surface(
                    modifier = Modifier.align(Alignment.Center),
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = hint,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        fontSize = 14.sp,
                        color = Color.White
                    )
                }
            }

            // Quiet Edge Reading Progress Indicator when bars are hidden
            if (!showBars && !showTtsBar && isProseFormat) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "${content.outline.getOrNull(currentUnitIndex)?.title ?: content.title} · $progressPercent%",
                        fontSize = 10.sp,
                        color = paper.muted.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Immersive Top Bar
            AnimatedVisibility(
                visible = showBars,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Surface(
                    color = paper.elevated.copy(alpha = 0.96f),
                    shadowElevation = 2.dp
                ) {
                    Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { exitReaderWithSave() }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "返回书架",
                                    tint = paper.ink
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = content.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = paper.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${content.format.label} · 进度 $progressPercent%",
                                    fontSize = 11.sp,
                                    color = paper.muted
                                )
                            }
                            IconButton(onClick = {
                                val label = content.outline.getOrNull(currentUnitIndex)?.title
                                    ?: "第 ${currentUnitIndex + 1} 节"
                                val preview = content.plainChunks.getOrNull(currentUnitIndex)?.second?.take(80)
                                    ?: content.title
                                onToggleBookmark(currentUnitIndex, label, preview)
                            }) {
                                Icon(
                                    imageVector = if (hasBookmarkHere) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                    contentDescription = "书签",
                                    tint = if (hasBookmarkHere) paper.accent else paper.ink
                                )
                            }
                        }
                        HorizontalDivider(color = paper.border, thickness = 1.dp)
                    }
                }
            }

            // Immersive Bottom Quick Dock (with Chapter/Page Scrubber + 4 primary actions)
            AnimatedVisibility(
                visible = showBars && !showTtsBar,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Surface(
                    color = paper.elevated.copy(alpha = 0.96f),
                    shadowElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        HorizontalDivider(color = paper.border, thickness = 1.dp)
                        if (totalUnits > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${currentUnitIndex + 1}/$totalUnits",
                                    fontSize = 11.sp,
                                    color = paper.muted
                                )
                                Slider(
                                    value = currentUnitIndex.toFloat(),
                                    onValueChange = { idx ->
                                        val nextUnit = idx.roundToInt().coerceIn(0, totalUnits - 1)
                                        if (nextUnit != currentUnitIndex) {
                                            currentUnitIndex = nextUnit
                                            currentOffset = 0
                                        }
                                    },
                                    valueRange = 0f..(totalUnits - 1).toFloat(),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$progressPercent%",
                                    fontSize = 11.sp,
                                    color = paper.accent,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceAround,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DockActionItem(
                                icon = Icons.Rounded.MenuBook,
                                label = "目录笔记",
                                active = showTocSheet,
                                paper = paper,
                                onClick = {
                                    initialTocTab = 0
                                    showTocSheet = true
                                }
                            )
                            DockActionItem(
                                icon = Icons.Rounded.Search,
                                label = "全文搜索",
                                active = false,
                                paper = paper,
                                onClick = {
                                    initialTocTab = 2
                                    showTocSheet = true
                                }
                            )
                            DockActionItem(
                                icon = Icons.Rounded.Headphones,
                                label = if (ttsState.isPlaying) "朗读中" else "听书",
                                active = ttsState.isPlaying || showTtsBar,
                                paper = paper,
                                onClick = {
                                    showBars = false
                                    showTtsBar = true
                                    onOpenTts(
                                        visibleTtsAnchor.unitIndex,
                                        visibleTtsAnchor.anchorText,
                                        visibleTtsAnchor.charOffsetHint,
                                        true
                                    )
                                }
                            )
                            DockActionItem(
                                icon = Icons.Rounded.Tune,
                                label = "排版主题",
                                active = showTypographySheet,
                                paper = paper,
                                onClick = { showTypographySheet = true }
                            )
                        }
                    }
                }
            }

            // TTS Bottom Dock
            if (showTtsBar) {
                Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                    TtsBottomDock(
                        state = ttsState,
                        onPlayPause = onTtsPlayPause,
                        onPrev = onTtsPrev,
                        onNext = onTtsNext,
                        onRateChange = onTtsRateChange,
                        onPitchChange = onTtsPitchChange,
                        onSleepChange = onTtsSleepMinutes,
                        onStopAfterChapter = onTtsStopAfterChapter,
                        onOpenEngineSheet = {
                            onRefreshTtsEngines()
                            showTtsEngineSheet = true
                        },
                        onClose = { showTtsBar = false }
                    )
                }
            }

            // Custom Floating Text Selection Action Bar (Highlight 4 colors + Margin Note + TTS + Copy)
            val selPayload = activeSelectionPayload
            if (selPayload != null) {
                val barWidthPx = with(density) { 316.dp.toPx() }
                val barHeightPx = with(density) { 52.dp.toPx() }
                val rawX = selPayload.anchorRect.center.x - barWidthPx / 2f
                val clampedX = rawX.coerceIn(16f, (readerViewportWidthPx - barWidthPx - 16f).coerceAtLeast(16f))
                val rawY = selPayload.anchorRect.top - barHeightPx - with(density) { 14.dp.toPx() }
                val clampedY = if (rawY < with(density) { 64.dp.toPx() }) {
                    selPayload.anchorRect.bottom + with(density) { 14.dp.toPx() }
                } else {
                    rawY
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = paper.elevated,
                    border = BorderStroke(1.dp, paper.border),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                        .width(316.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HighlightColor.entries.forEach { hc ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(hc.argb).copy(alpha = 0.9f))
                                    .border(1.dp, paper.border, CircleShape)
                                    .clickable {
                                        extractSelectionAndRun(selPayload) { quote ->
                                            val label = content.outline.getOrNull(currentUnitIndex)?.title
                                                ?: "第 ${currentUnitIndex + 1} 节"
                                            onAddHighlightOrNote(
                                                currentUnitIndex,
                                                label,
                                                quote.take(180),
                                                null,
                                                hc.key
                                            )
                                        }
                                    }
                            )
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(20.dp)
                                .background(paper.border)
                        )

                        SelectionActionPill(
                            icon = Icons.Rounded.NoteAdd,
                            label = "笔记",
                            paper = paper,
                            onClick = {
                                extractSelectionAndRun(selPayload) { quote ->
                                    noteComposer = NoteComposerState(
                                        existingId = null,
                                        unitIndex = currentUnitIndex,
                                        quote = quote.take(180),
                                        draft = "",
                                        colorKey = HighlightColor.AMBER.key
                                    )
                                }
                            }
                        )

                        SelectionActionPill(
                            icon = Icons.Rounded.VolumeUp,
                            label = "朗读",
                            paper = paper,
                            onClick = {
                                selPayload.onCopyRequested?.invoke()
                                val copied = clipboardManager.getText()?.text?.trim().orEmpty()
                                customToolbar.hide()
                                showBars = false
                                showTtsBar = true
                                val hint = if (visibleTtsAnchor.unitIndex == currentUnitIndex) visibleTtsAnchor.charOffsetHint else 0
                                if (copied.isNotEmpty()) {
                                    onOpenTts(currentUnitIndex, copied, hint, true)
                                } else {
                                    onOpenTts(
                                        visibleTtsAnchor.unitIndex,
                                        visibleTtsAnchor.anchorText,
                                        visibleTtsAnchor.charOffsetHint,
                                        true
                                    )
                                }
                            }
                        )

                        IconButton(
                            onClick = {
                                selPayload.onCopyRequested?.invoke()
                                customToolbar.hide()
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "复制",
                                tint = paper.ink,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        if (selPayload.onSelectAllRequested != null) {
                            IconButton(
                                onClick = { selPayload.onSelectAllRequested.invoke() },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SelectAll,
                                    contentDescription = "全选",
                                    tint = paper.ink,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            previewImagePath?.let { imgPath ->
                ImagePreviewOverlay(
                    imagePath = imgPath,
                    onClose = { previewImagePath = null }
                )
            }
        }
    }

    // Highlight & Margin Note Composer / Editor Dialog
    val composer = noteComposer
    if (composer != null) {
        AlertDialog(
            onDismissRequest = { noteComposer = null },
            containerColor = paper.elevated,
            title = {
                Text(
                    text = if (composer.existingId != null) "编辑高亮与边注" else "高亮与阅读边注",
                    color = paper.ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        color = paper.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, paper.border)
                    ) {
                        Text(
                            text = "「${composer.quote}」",
                            fontSize = 12.sp,
                            color = paper.muted,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("标记颜色", fontSize = 12.sp, color = paper.muted)
                        HighlightColor.entries.forEach { hc ->
                            val selected = hc.key == composer.colorKey
                            Box(
                                modifier = Modifier
                                    .size(if (selected) 30.dp else 26.dp)
                                    .clip(CircleShape)
                                    .background(Color(hc.argb).copy(alpha = 0.95f))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) paper.ink else paper.border,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        noteComposer = composer.copy(colorKey = hc.key)
                                    }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = composer.draft,
                        onValueChange = { noteComposer = composer.copy(draft = it) },
                        placeholder = { Text("输入边注思考（留空则保存为纯高亮）...") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (composer.existingId != null) {
                        TextButton(
                            onClick = {
                                onDeleteAnnotation(composer.existingId)
                                noteComposer = null
                            }
                        ) {
                            Text("删除", color = Color(0xFFB91C1C))
                        }
                    }
                    Button(
                        onClick = {
                            val cleanNote = composer.draft.trim().takeIf { it.isNotEmpty() }
                            if (composer.existingId != null) {
                                onUpdateAnnotation(composer.existingId, cleanNote, composer.colorKey)
                            } else {
                                val label = content.outline.getOrNull(composer.unitIndex)?.title
                                    ?: "第 ${composer.unitIndex + 1} 节"
                                onAddHighlightOrNote(
                                    composer.unitIndex,
                                    label,
                                    composer.quote,
                                    cleanNote,
                                    composer.colorKey
                                )
                            }
                            noteComposer = null
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = paper.accent)
                    ) {
                        Text("保存", color = paper.accentInk)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { noteComposer = null }) {
                    Text("取消", color = paper.muted)
                }
            }
        )
    }

    // TOC, Bookmarks/Notes & Full-Text Search Sheet
    if (showTocSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
            sheetState = sheetState,
            containerColor = paper.elevated
        ) {
            var activeTab by remember(initialTocTab) { mutableIntStateOf(initialTocTab) }
            var searchQuery by remember { mutableStateOf("") }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(520.dp)
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = content.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = paper.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${content.format.label} · $progressPercent%",
                        fontSize = 12.sp,
                        color = paper.muted
                    )
                }

                TabRow(
                    selectedTabIndex = activeTab,
                    containerColor = paper.elevated,
                    contentColor = paper.accent
                ) {
                    Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("目录大纲") })
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1 },
                        text = { Text("书签笔记 (${annotations.size})") }
                    )
                    Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("全文检索") })
                }

                when (activeTab) {
                    0 -> LazyColumn(contentPadding = PaddingValues(16.dp)) {
                        itemsIndexed(content.outline) { _, node ->
                            val active = node.unitIndex == currentUnitIndex &&
                                (node.anchorId == null || node.anchorId == anchorJumpTarget?.anchorId)
                            val isTopLevel = node.level <= 1
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) paper.accentSoft else Color.Transparent)
                                    .clickable {
                                        jumpToTarget(
                                            targetUnit = node.unitIndex,
                                            anchorId = node.anchorId,
                                            title = node.title
                                        )
                                        showTocSheet = false
                                    }
                                    .padding(
                                        start = (10 + (node.level - 1) * 14).dp,
                                        end = 10.dp,
                                        top = if (isTopLevel) 13.dp else 10.dp,
                                        bottom = if (isTopLevel) 13.dp else 10.dp
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = node.title,
                                    color = if (active) paper.accent else if (isTopLevel) paper.ink else paper.muted,
                                    fontWeight = when {
                                        active -> FontWeight.SemiBold
                                        isTopLevel -> FontWeight.Medium
                                        else -> FontWeight.Normal
                                    },
                                    fontSize = if (isTopLevel) 14.sp else 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text("${node.unitIndex + 1}", fontSize = 12.sp, color = paper.muted)
                            }
                            HorizontalDivider(color = paper.border.copy(alpha = 0.45f))
                        }
                    }

                    1 -> LazyColumn(contentPadding = PaddingValues(16.dp)) {
                        if (annotations.isEmpty()) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(36.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "长按文字可选色高亮并添加边注，双击段落可快速批注",
                                        fontSize = 13.sp,
                                        color = paper.muted
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(annotations) { _, ann ->
                                val hc = HighlightColor.fromKey(ann.colorKey)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            currentUnitIndex = ann.unitIndex.coerceIn(0, totalUnits - 1)
                                            showTocSheet = false
                                        }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 5.dp, end = 10.dp)
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(hc.argb).copy(alpha = 0.95f))
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        val kindLabel = when (ann.kind) {
                                            "bookmark" -> "书签"
                                            "note" -> "边注"
                                            else -> "高亮"
                                        }
                                        Text(
                                            text = "${ann.unitLabel} · $kindLabel",
                                            fontSize = 11.sp,
                                            color = paper.accent
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = ann.quote,
                                            fontSize = 13.sp,
                                            color = paper.ink,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!ann.note.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "批注：${ann.note}",
                                                fontSize = 12.sp,
                                                color = paper.muted
                                            )
                                        }
                                    }
                                    if (ann.kind != "bookmark") {
                                        IconButton(onClick = {
                                            showTocSheet = false
                                            noteComposer = NoteComposerState(
                                                existingId = ann.id,
                                                unitIndex = ann.unitIndex,
                                                quote = ann.quote,
                                                draft = ann.note.orEmpty(),
                                                colorKey = ann.colorKey
                                            )
                                        }) {
                                            Icon(
                                                Icons.Rounded.Edit,
                                                contentDescription = "编辑",
                                                tint = paper.muted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onDeleteAnnotation(ann.id) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "删除",
                                            tint = paper.muted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(color = paper.border.copy(alpha = 0.5f))
                            }
                        }
                    }

                    2 -> Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("输入关键词检索全文...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val matches = remember(searchQuery, content.plainChunks) {
                            val q = searchQuery.trim().lowercase()
                            if (q.isEmpty()) emptyList()
                            else content.plainChunks.mapIndexedNotNull { idx, (label, text) ->
                                val pos = text.lowercase().indexOf(q)
                                if (pos >= 0) {
                                    val snippet = text.substring(
                                        (pos - 18).coerceAtLeast(0),
                                        (pos + 60).coerceAtMost(text.length)
                                    ).replace("\n", " ")
                                    Triple(idx, label, snippet)
                                } else null
                            }
                        }
                        LazyColumn {
                            itemsIndexed(matches) { _, (unitIdx, label, snippet) ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            currentUnitIndex = unitIdx.coerceIn(0, totalUnits - 1)
                                            showTocSheet = false
                                        }
                                        .padding(vertical = 10.dp)
                                ) {
                                    Text(label, fontSize = 11.sp, color = paper.accent)
                                    Text(snippet, fontSize = 13.sp, color = paper.ink)
                                }
                                HorizontalDivider(color = paper.border.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }
    }

    // Expanded Typography, Layout & Reading Ergonomics Bottom Sheet
    if (showTypographySheet) {
        val typoSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTypographySheet = false },
            sheetState = typoSheetState,
            containerColor = paper.elevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.34f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("排版、主题与阅读设置", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = paper.ink)

                // Theme Modes
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("纸张主题", fontSize = 12.sp, color = paper.muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEach { mode ->
                            val active = settings.theme == mode
                            val swatchBg = when (mode) {
                                ThemeMode.DAY -> Color(0xFFFBF9F5)
                                ThemeMode.SEPIA -> Color(0xFFF4ECD8)
                                ThemeMode.NIGHT -> Color(0xFF161513)
                            }
                            val swatchInk = when (mode) {
                                ThemeMode.DAY -> Color(0xFF1C1917)
                                ThemeMode.SEPIA -> Color(0xFF3D2F20)
                                ThemeMode.NIGHT -> Color(0xFFE6E1D6)
                            }
                            Surface(
                                onClick = { onSettingsChange(settings.copy(theme = mode)) },
                                modifier = Modifier.weight(1f).height(44.dp),
                                shape = RoundedCornerShape(10.dp),
                                color = swatchBg,
                                border = BorderStroke(
                                    width = if (active) 2.dp else 1.dp,
                                    color = if (active) paper.accent else paper.border
                                )
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = mode.label,
                                        fontSize = 12.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = swatchInk
                                    )
                                }
                            }
                        }
                    }
                }

                // Font Family (Prose)
                if (isProseFormat) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("正文字体", fontSize = 12.sp, color = paper.muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            ReaderFontFamily.entries.forEach { f ->
                                val active = settings.fontFamily == f
                                OutlinedButton(
                                    onClick = { onSettingsChange(settings.copy(fontFamily = f)) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                    border = BorderStroke(1.dp, if (active) paper.accent else paper.border)
                                ) {
                                    Text(f.label, fontSize = 12.sp, color = if (active) paper.accent else paper.ink)
                                }
                            }
                        }
                    }
                }

                // Font Size & Spacing Controls
                if (isProseFormat || isCodeFormat) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("字号大小", fontSize = 12.sp, color = paper.muted)
                            Text("${settings.fontSizeSp.toInt()} sp", fontSize = 12.sp, color = paper.ink)
                        }
                        Slider(
                            value = settings.fontSizeSp,
                            onValueChange = { onSettingsChange(settings.copy(fontSizeSp = it)) },
                            valueRange = 14f..28f
                        )
                    }
                }

                if (isProseFormat) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("行距倍率", fontSize = 12.sp, color = paper.muted)
                            Text("${String.format("%.2f", settings.lineHeightMultiplier)}x", fontSize = 12.sp, color = paper.ink)
                        }
                        Slider(
                            value = settings.lineHeightMultiplier,
                            onValueChange = { onSettingsChange(settings.copy(lineHeightMultiplier = it)) },
                            valueRange = 1.4f..2.2f
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("段落间距", fontSize = 12.sp, color = paper.muted)
                            Text("${settings.paragraphSpacingDp.toInt()} dp", fontSize = 12.sp, color = paper.ink)
                        }
                        Slider(
                            value = settings.paragraphSpacingDp,
                            onValueChange = { onSettingsChange(settings.copy(paragraphSpacingDp = it)) },
                            valueRange = 6f..28f
                        )
                    }

                    // Margin Presets
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("页面左右留白", fontSize = 12.sp, color = paper.muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            MarginPreset.entries.forEach { preset ->
                                val active = settings.marginPreset == preset
                                OutlinedButton(
                                    onClick = { onSettingsChange(settings.copy(marginPreset = preset)) },
                                    modifier = Modifier.weight(1f),
                                    border = BorderStroke(1.dp, if (active) paper.accent else paper.border)
                                ) {
                                    Text(preset.label, fontSize = 12.sp, color = if (active) paper.accent else paper.ink)
                                }
                            }
                        }
                    }

                    // Page Layout Mode (Paginated vs Scroll)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("翻页方式", fontSize = 12.sp, color = paper.muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            PageLayoutMode.entries.forEach { mode ->
                                val active = settings.pageLayout == mode
                                OutlinedButton(
                                    onClick = { onSettingsChange(settings.copy(pageLayout = mode)) },
                                    modifier = Modifier.weight(1f),
                                    border = BorderStroke(1.dp, if (active) paper.accent else paper.border)
                                ) {
                                    Text(mode.label, fontSize = 12.sp, color = if (active) paper.accent else paper.ink)
                                }
                            }
                        }
                    }

                    // First-line indent
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("中文首行缩进", fontSize = 13.sp, color = paper.ink)
                            Text("段落开头自动空两格", fontSize = 11.sp, color = paper.muted)
                        }
                        Switch(
                            checked = settings.firstLineIndent,
                            onCheckedChange = { onSettingsChange(settings.copy(firstLineIndent = it)) }
                        )
                    }
                }

                // Comic View Mode
                if (isComicFormat) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("漫画浏览模式", fontSize = 12.sp, color = paper.muted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            ComicViewMode.entries.forEach { mode ->
                                val active = settings.comicViewMode == mode
                                OutlinedButton(
                                    onClick = { onSettingsChange(settings.copy(comicViewMode = mode)) },
                                    modifier = Modifier.weight(1f),
                                    border = BorderStroke(1.dp, if (active) paper.accent else paper.border)
                                ) {
                                    Text(mode.label, fontSize = 12.sp, color = if (active) paper.accent else paper.ink)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = paper.border)

                // Hardware & Screen Ergonomics
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("音量键翻页", fontSize = 13.sp, color = paper.ink)
                        Text("阅读时按音量上/下键快速切换页面", fontSize = 11.sp, color = paper.muted)
                    }
                    Switch(
                        checked = settings.volumeKeyTurnPage,
                        onCheckedChange = { onSettingsChange(settings.copy(volumeKeyTurnPage = it)) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("屏幕常亮", fontSize = 13.sp, color = paper.ink)
                        Text("阅读期间保持屏幕不自动熄灭", fontSize = 11.sp, color = paper.muted)
                    }
                    Switch(
                        checked = settings.keepScreenOn,
                        onCheckedChange = { onSettingsChange(settings.copy(keepScreenOn = it)) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showTtsEngineSheet) {
        val ttsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTtsEngineSheet = false },
            sheetState = ttsSheetState,
            containerColor = paper.elevated
        ) {
            TtsEngineSelectorSheetContent(
                state = ttsState,
                paper = paper,
                onSelectEngine = onSelectTtsEngine,
                onSelectVoice = onSelectTtsVoice,
                onRefresh = onRefreshTtsEngines,
                onOpenSystemSettings = onOpenSystemTtsSettings,
                onClose = { showTtsEngineSheet = false }
            )
        }
    }
}

@Composable
private fun DockActionItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    paper: PaperColors,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) paper.accent else paper.ink,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            color = if (active) paper.accent else paper.muted,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
        )
    }
}

@Composable
private fun SelectionActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    paper: PaperColors,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = paper.ink, modifier = Modifier.size(15.dp))
        Text(label, fontSize = 11.sp, color = paper.ink, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ProseReaderCanvas(
    bookId: String,
    content: ParsedBookContent,
    annotations: List<AnnotationEntity>,
    settings: ReaderSettings,
    ttsState: TtsPlaybackState,
    currentUnitIndex: Int,
    initialOffset: Int,
    anchorJumpTarget: AnchorJumpTarget?,
    anchorJumpNonce: Int,
    pageTurnNonce: Int,
    pendingStep: Int,
    onUnitChanged: (Int) -> Unit,
    onOffsetChanged: (Int) -> Unit,
    onTocLinkClick: (DocumentBlock) -> Unit,
    onVisibleAnchorChanged: (VisibleTtsAnchor) -> Unit,
    onTapZone: (globalX: Float, globalY: Float) -> Unit,
    onImageClick: (String) -> Unit,
    onParagraphQuickNote: (unitIndex: Int, quote: String) -> Unit,
    onEditExistingAnnotation: (AnnotationEntity) -> Unit
) {
    val paper = LocalPaperColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val fontFamily = when (settings.fontFamily) {
        ReaderFontFamily.SERIF -> FontFamily.Serif
        ReaderFontFamily.SANS -> FontFamily.SansSerif
        ReaderFontFamily.KAI -> FontFamily.Serif
        ReaderFontFamily.MONO -> FontFamily.Monospace
    }
    val letterSpacing = if (settings.fontFamily == ReaderFontFamily.KAI) 0.6.sp else 0.sp

    if (settings.pageLayout == PageLayoutMode.PAGINATED) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val contentWidthDp = (maxWidth.value - settings.marginPreset.horizontalDp * 2).coerceAtLeast(160f)
            val availableHeightDp = (maxHeight.value - 72f).coerceAtLeast(220f)
            val fontScale = density.fontScale

            val pages = remember(
                content.sections,
                contentWidthDp,
                availableHeightDp,
                fontScale,
                settings.fontSizeSp,
                settings.lineHeightMultiplier,
                settings.paragraphSpacingDp,
                settings.firstLineIndent
            ) {
                paginateSections(
                    sections = content.sections,
                    contentWidthDp = contentWidthDp,
                    availableHeightDp = availableHeightDp,
                    fontSizeSp = settings.fontSizeSp,
                    fontScale = fontScale,
                    lineHeightMult = settings.lineHeightMultiplier,
                    paraSpacingDp = settings.paragraphSpacingDp,
                    firstLineIndent = settings.firstLineIndent
                )
            }

            val initialPage = remember(bookId) {
                val secPages = pages.withIndex().filter { it.value.sectionIndex == currentUnitIndex }
                if (secPages.isNotEmpty() && initialOffset > 0) {
                    secPages.firstOrNull { initialOffset in it.value.startCharOffset..it.value.endCharOffset }?.index
                        ?: secPages.lastOrNull { it.value.startCharOffset <= initialOffset }?.index
                        ?: secPages.first().index
                } else {
                    pages.indexOfFirst { it.sectionIndex >= currentUnitIndex }.coerceAtLeast(0)
                }
            }
            val pagerState = rememberPagerState(initialPage = initialPage) { pages.size.coerceAtLeast(1) }
            var lastPaginatedCharOffset by remember(bookId) { mutableIntStateOf(initialOffset) }
            var handledJumpNonce by remember(bookId) { mutableIntStateOf(anchorJumpNonce) }

            // Re-align page when pagination geometry changes (e.g. font size or margins adjusted)
            LaunchedEffect(pages) {
                val secPages = pages.withIndex().filter { it.value.sectionIndex == currentUnitIndex }
                val targetPage = if (secPages.isNotEmpty() && lastPaginatedCharOffset > 0) {
                    secPages.firstOrNull {
                        lastPaginatedCharOffset in it.value.startCharOffset..it.value.endCharOffset
                    }?.index
                        ?: secPages.lastOrNull { it.value.startCharOffset <= lastPaginatedCharOffset }?.index
                        ?: secPages.first().index
                } else {
                    pages.indexOfFirst { it.sectionIndex >= currentUnitIndex }
                        .coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                }
                if (pagerState.currentPage != targetPage) {
                    pagerState.scrollToPage(targetPage)
                }
            }

            // Explicit jump to a specific chapter / anchor / heading (e.g. TOC Drawer or in-book TOC link)
            LaunchedEffect(anchorJumpNonce, pages) {
                val target = anchorJumpTarget
                if (anchorJumpNonce > handledJumpNonce && target != null && pages.isNotEmpty()) {
                    handledJumpNonce = anchorJumpNonce
                    val secPages = pages.withIndex().filter { it.value.sectionIndex == target.unitIndex }
                    val matchedPage = if (secPages.isNotEmpty()) {
                        val byAnchor = if (!target.anchorId.isNullOrBlank()) {
                            secPages.firstOrNull { (_, slice) ->
                                slice.blocks.any { it.anchorId == target.anchorId }
                            }?.index
                        } else null
                        val cleanTitle = target.title?.trim().orEmpty()
                        val byTitle = if (byAnchor == null && cleanTitle.length >= 2) {
                            secPages.firstOrNull { (_, slice) ->
                                slice.blocks.any { blk ->
                                    blk.kind in setOf(BlockKind.HEADING_1, BlockKind.HEADING_2, BlockKind.HEADING_3) &&
                                        (blk.text.trim().equals(cleanTitle, ignoreCase = true) ||
                                            blk.text.trim().contains(cleanTitle, ignoreCase = true) ||
                                            cleanTitle.contains(blk.text.trim(), ignoreCase = true))
                                }
                            }?.index
                        } else null
                        byAnchor ?: byTitle ?: secPages.first().index
                    } else {
                        pages.indexOfFirst { it.sectionIndex >= target.unitIndex }.coerceAtLeast(0)
                    }
                    if (matchedPage in pages.indices) {
                        lastPaginatedCharOffset = pages[matchedPage].startCharOffset
                        if (pagerState.currentPage != matchedPage) {
                            pagerState.scrollToPage(matchedPage)
                        }
                        onOffsetChanged(pages[matchedPage].startCharOffset)
                    }
                }
            }

            // Sync section changes from scrubber / annotations to pager
            LaunchedEffect(currentUnitIndex) {
                val activePageSection = pages.getOrNull(pagerState.currentPage)?.sectionIndex
                if (activePageSection != currentUnitIndex && handledJumpNonce == anchorJumpNonce) {
                    val targetPage = pages.indexOfFirst { it.sectionIndex >= currentUnitIndex }.coerceAtLeast(0)
                    if (targetPage in pages.indices) {
                        pagerState.scrollToPage(targetPage)
                    }
                }
            }

            // Track visible page, persist intra-section char offset, and keep TTS anchor up to date
            LaunchedEffect(pagerState.currentPage, pages) {
                val slice = pages.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
                if (slice.sectionIndex != currentUnitIndex) {
                    onUnitChanged(slice.sectionIndex)
                }
                val isLastSliceOfSection = slice.pageInSection >= slice.sectionTotalPages && slice.sectionTotalPages > 1
                val savedOffset = if (isLastSliceOfSection) slice.endCharOffset else slice.startCharOffset
                lastPaginatedCharOffset = slice.startCharOffset
                onOffsetChanged(savedOffset)
                val anchorText = slice.blocks.firstOrNull { it.text.isNotBlank() }?.text
                onVisibleAnchorChanged(
                    VisibleTtsAnchor(
                        unitIndex = slice.sectionIndex,
                        anchorText = anchorText,
                        charOffsetHint = slice.startCharOffset
                    )
                )
            }

            // Auto-turn page while TTS playback advances
            LaunchedEffect(
                ttsState.isPlaying,
                ttsState.currentSentenceIndex,
                ttsState.currentUnitIndex,
                ttsState.currentSentenceCharOffset,
                pages
            ) {
                if (!ttsState.isPlaying || ttsState.bookId != bookId || pages.isEmpty()) return@LaunchedEffect
                val secPages = pages.withIndex().filter { it.value.sectionIndex == ttsState.currentUnitIndex }
                val targetPage = if (secPages.isNotEmpty()) {
                    val snippet = ttsState.currentSentenceText.take(18)
                    val textMatch = if (snippet.length >= 2) {
                        secPages.filter { (_, slice) ->
                            slice.blocks.any { it.text.contains(snippet, ignoreCase = true) }
                        }.minByOrNull { (_, slice) ->
                            kotlin.math.abs(slice.startCharOffset - ttsState.currentSentenceCharOffset)
                        }?.index
                    } else null
                    val offsetMatch = secPages.firstOrNull {
                        ttsState.currentSentenceCharOffset in it.value.startCharOffset..it.value.endCharOffset
                    }?.index
                    textMatch ?: offsetMatch ?: secPages.first().index
                } else {
                    pages.indexOfFirst { it.sectionIndex >= ttsState.currentUnitIndex }.coerceAtLeast(0)
                }
                if (targetPage in pages.indices && pagerState.currentPage != targetPage) {
                    pagerState.animateScrollToPage(targetPage)
                }
            }

            // Handle edge taps & volume keys
            LaunchedEffect(pageTurnNonce) {
                if (pageTurnNonce > 0 && pendingStep != 0) {
                    val target = (pagerState.currentPage + pendingStep).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                    pagerState.animateScrollToPage(target)
                }
            }

            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { pageIdx ->
                val slice = pages.getOrNull(pageIdx) ?: return@HorizontalPager
                var containerRootPos by remember { mutableStateOf(Offset.Zero) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { containerRootPos = it.positionInRoot() }
                        .pointerInput(pageIdx) {
                            detectTapGestures(
                                onTap = { offset ->
                                    onTapZone(containerRootPos.x + offset.x, containerRootPos.y + offset.y)
                                }
                            )
                        }
                        .padding(horizontal = settings.marginPreset.horizontalDp.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = slice.sectionTitle,
                            fontSize = 11.sp,
                            color = paper.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${slice.pageInSection}/${slice.sectionTotalPages}",
                            fontSize = 11.sp,
                            color = paper.muted
                        )
                    }

                    SelectionContainer(modifier = Modifier.weight(1f)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            slice.blocks.forEach { block ->
                                DocumentBlockItem(
                                    block = block,
                                    sectionIndex = slice.sectionIndex,
                                    annotations = annotations,
                                    settings = settings,
                                    fontFamily = fontFamily,
                                    letterSpacing = letterSpacing,
                                    ttsState = ttsState,
                                    paper = paper,
                                    onTap = { gx, gy -> onTapZone(gx, gy) },
                                    onImageClick = onImageClick,
                                    onTocLinkClick = onTocLinkClick,
                                    onDoubleTap = { onParagraphQuickNote(slice.sectionIndex, block.text) },
                                    onEditAnnotation = onEditExistingAnnotation
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "第 ${pageIdx + 1} / ${pages.size} 页",
                            fontSize = 11.sp,
                            color = paper.muted
                        )
                        val pct = (((pageIdx + 1) * 100f) / pages.size.coerceAtLeast(1)).roundToInt()
                        Text(
                            text = "$pct%",
                            fontSize = 11.sp,
                            color = paper.muted
                        )
                    }
                }
            }
        }
    } else {
        // Continuous Scroll Mode
        val section = content.sections.getOrNull(currentUnitIndex)
        val blockOffsets = remember(section) {
            if (section == null) {
                emptyList()
            } else {
                val rawPlain = section.plainText
                var cursor = 0
                section.blocks.map { blk ->
                    val probe = blk.text.take(24)
                    val found = if (probe.isNotEmpty()) rawPlain.indexOf(probe, startIndex = cursor) else -1
                    val start = if (found >= 0) found else cursor
                    if (found >= 0) {
                        cursor = (found + blk.text.length).coerceAtMost(rawPlain.length)
                    } else {
                        cursor += blk.text.length
                    }
                    start
                }
            }
        }
        val initialScrollItem = remember(bookId) {
            if (initialOffset > 0 && blockOffsets.isNotEmpty()) {
                val bIdx = blockOffsets.indexOfLast { it <= initialOffset }.coerceAtLeast(0)
                bIdx + 1
            } else 0
        }
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialScrollItem)
        var hasRestoredInitialScroll by remember(bookId) { mutableStateOf(false) }
        var handledJumpNonce by remember(bookId) { mutableIntStateOf(anchorJumpNonce) }

        LaunchedEffect(currentUnitIndex, blockOffsets, anchorJumpNonce) {
            val target = anchorJumpTarget
            if (anchorJumpNonce > handledJumpNonce && target != null && target.unitIndex == currentUnitIndex) {
                handledJumpNonce = anchorJumpNonce
                hasRestoredInitialScroll = true
                val blocks = section?.blocks.orEmpty()
                val byAnchor = if (!target.anchorId.isNullOrBlank()) {
                    blocks.indexOfFirst { it.anchorId == target.anchorId }.takeIf { it >= 0 }
                } else null
                val cleanTitle = target.title?.trim().orEmpty()
                val byTitle = if (byAnchor == null && cleanTitle.length >= 2) {
                    blocks.indexOfFirst { blk ->
                        blk.kind in setOf(BlockKind.HEADING_1, BlockKind.HEADING_2, BlockKind.HEADING_3) &&
                            (blk.text.trim().equals(cleanTitle, ignoreCase = true) ||
                                blk.text.trim().contains(cleanTitle, ignoreCase = true) ||
                                cleanTitle.contains(blk.text.trim(), ignoreCase = true))
                    }.takeIf { it >= 0 }
                } else null
                val targetBlockIdx = byAnchor ?: byTitle
                if (targetBlockIdx != null) {
                    listState.scrollToItem(targetBlockIdx + 1)
                    onOffsetChanged(blockOffsets.getOrElse(targetBlockIdx) { 0 })
                } else {
                    listState.scrollToItem(0)
                    onOffsetChanged(0)
                }
            } else if (!hasRestoredInitialScroll) {
                hasRestoredInitialScroll = true
                if (initialOffset > 0 && blockOffsets.isNotEmpty()) {
                    val bIdx = blockOffsets.indexOfLast { it <= initialOffset }.coerceAtLeast(0)
                    listState.scrollToItem(bIdx + 1)
                }
            } else {
                listState.scrollToItem(0)
            }
        }

        LaunchedEffect(listState.firstVisibleItemIndex, listState.canScrollForward, currentUnitIndex, section, hasRestoredInitialScroll) {
            val blocks = section?.blocks.orEmpty()
            if (blocks.isEmpty()) {
                onVisibleAnchorChanged(VisibleTtsAnchor(unitIndex = currentUnitIndex))
            } else {
                val bIdx = (listState.firstVisibleItemIndex - 1).coerceIn(0, blocks.lastIndex)
                val offset = if (!listState.canScrollForward && listState.firstVisibleItemIndex > 0) {
                    section?.plainText?.length ?: blockOffsets.getOrElse(bIdx) { 0 }
                } else {
                    blockOffsets.getOrElse(bIdx) { 0 }
                }
                if (hasRestoredInitialScroll) {
                    onOffsetChanged(offset)
                }
                onVisibleAnchorChanged(
                    VisibleTtsAnchor(
                        unitIndex = currentUnitIndex,
                        anchorText = blocks[bIdx].text,
                        charOffsetHint = blockOffsets.getOrElse(bIdx) { 0 }
                    )
                )
            }
        }

        // Auto-follow TTS playback in continuous scroll mode
        LaunchedEffect(
            ttsState.isPlaying,
            ttsState.currentSentenceIndex,
            ttsState.currentUnitIndex,
            ttsState.currentSentenceCharOffset,
            currentUnitIndex
        ) {
            if (!ttsState.isPlaying || ttsState.bookId != bookId) return@LaunchedEffect
            if (ttsState.currentUnitIndex != currentUnitIndex) {
                onUnitChanged(ttsState.currentUnitIndex)
                return@LaunchedEffect
            }
            val blocks = section?.blocks.orEmpty()
            if (blocks.isEmpty()) return@LaunchedEffect
            val snippet = ttsState.currentSentenceText.take(18)
            val matchedBlockIdx = if (snippet.length >= 2) {
                blocks.withIndex()
                    .filter { (_, blk) -> blk.text.contains(snippet, ignoreCase = true) }
                    .minByOrNull { (idx, _) ->
                        kotlin.math.abs(blockOffsets.getOrElse(idx) { 0 } - ttsState.currentSentenceCharOffset)
                    }?.index
            } else null
            val fallbackBlockIdx = blockOffsets.indexOfLast { it <= ttsState.currentSentenceCharOffset }
                .takeIf { it >= 0 }
            val targetBlockIdx = matchedBlockIdx ?: fallbackBlockIdx ?: return@LaunchedEffect
            val targetItemIdx = targetBlockIdx + 1
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            val isComfortablyVisible = visibleItems.any { info ->
                info.index == targetItemIdx &&
                    info.offset >= 0 &&
                    (info.offset + info.size) <= (listState.layoutInfo.viewportEndOffset - 120).coerceAtLeast(180)
            }
            if (!isComfortablyVisible) {
                listState.animateScrollToItem(targetItemIdx)
            }
        }

        LaunchedEffect(pageTurnNonce) {
            if (pageTurnNonce > 0 && pendingStep != 0) {
                if (pendingStep > 0 && !listState.canScrollForward && currentUnitIndex < content.sections.lastIndex) {
                    onUnitChanged(currentUnitIndex + 1)
                } else if (pendingStep < 0 && !listState.canScrollBackward && currentUnitIndex > 0) {
                    onUnitChanged(currentUnitIndex - 1)
                } else {
                    val stepPx = (listState.layoutInfo.viewportEndOffset.takeIf { it > 0 }?.toFloat() ?: 1200f) * 0.82f
                    listState.animateScrollBy(pendingStep * stepPx)
                }
            }
        }

        var containerRootPos by remember { mutableStateOf(Offset.Zero) }

        SelectionContainer(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { containerRootPos = it.positionInRoot() }
                .pointerInput(currentUnitIndex) {
                    detectTapGestures(
                        onTap = { offset ->
                            onTapZone(containerRootPos.x + offset.x, containerRootPos.y + offset.y)
                        }
                    )
                }
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    horizontal = settings.marginPreset.horizontalDp.dp,
                    vertical = 22.dp
                ),
                verticalArrangement = Arrangement.spacedBy(settings.paragraphSpacingDp.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (section != null) {
                    item(key = "header-$currentUnitIndex") {
                        Column(modifier = Modifier.padding(bottom = 6.dp)) {
                            Text(
                                text = section.title,
                                fontSize = (settings.fontSizeSp + 6f).sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = FontFamily.Serif,
                                color = paper.ink,
                                lineHeight = (settings.fontSizeSp + 13f).sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = paper.border)
                        }
                    }

                    itemsIndexed(section.blocks) { _, block ->
                        DocumentBlockItem(
                            block = block,
                            sectionIndex = currentUnitIndex,
                            annotations = annotations,
                            settings = settings,
                            fontFamily = fontFamily,
                            letterSpacing = letterSpacing,
                            ttsState = ttsState,
                            paper = paper,
                            onTap = { gx, gy -> onTapZone(gx, gy) },
                            onImageClick = onImageClick,
                            onTocLinkClick = onTocLinkClick,
                            onDoubleTap = { onParagraphQuickNote(currentUnitIndex, block.text) },
                            onEditAnnotation = onEditExistingAnnotation
                        )
                    }

                    if (content.sections.size > 1) {
                        item(key = "nav-$currentUnitIndex") {
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        if (currentUnitIndex > 0) {
                                            onUnitChanged(currentUnitIndex - 1)
                                            scope.launch { listState.scrollToItem(0) }
                                        }
                                    },
                                    enabled = currentUnitIndex > 0
                                ) {
                                    Text("上一章")
                                }
                                Text(
                                    text = "第 ${currentUnitIndex + 1} / ${content.sections.size} 章",
                                    color = paper.muted,
                                    fontSize = 12.sp
                                )
                                OutlinedButton(
                                    onClick = {
                                        if (currentUnitIndex < content.sections.size - 1) {
                                            onUnitChanged(currentUnitIndex + 1)
                                            scope.launch { listState.scrollToItem(0) }
                                        }
                                    },
                                    enabled = currentUnitIndex < content.sections.size - 1
                                ) {
                                    Text("下一章")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentBlockItem(
    block: DocumentBlock,
    sectionIndex: Int,
    annotations: List<AnnotationEntity>,
    settings: ReaderSettings,
    fontFamily: FontFamily,
    letterSpacing: androidx.compose.ui.unit.TextUnit,
    ttsState: TtsPlaybackState,
    paper: PaperColors,
    onTap: (globalX: Float, globalY: Float) -> Unit,
    onImageClick: (String) -> Unit,
    onTocLinkClick: (DocumentBlock) -> Unit,
    onDoubleTap: () -> Unit,
    onEditAnnotation: (AnnotationEntity) -> Unit
) {
    if (block.kind == BlockKind.TOC_LINK) {
        Surface(
            onClick = { onTocLinkClick(block) },
            color = paper.surface,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, paper.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(paper.accent)
                    )
                    Text(
                        text = block.text,
                        fontSize = settings.fontSizeSp.sp,
                        lineHeight = (settings.fontSizeSp * 1.45f).sp,
                        fontFamily = fontFamily,
                        fontWeight = FontWeight.Medium,
                        color = paper.accent
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = block.linkUnitIndex?.let { "第${it + 1}节 ›" } ?: "跳转 ›",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = paper.muted
                )
            }
        }
        return
    }
    if (block.kind == BlockKind.IMAGE) {
        val imgPath = block.imagePath
        var bitmap by remember(imgPath) { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(imgPath) {
            if (!imgPath.isNullOrBlank()) {
                bitmap = withContext(Dispatchers.IO) {
                    decodeSampledBitmap(imgPath, 1440, 1440)
                }
            }
        }
        val imgMaxHeight = if (settings.pageLayout == PageLayoutMode.PAGINATED) 280.dp else 440.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = paper.surface,
                border = BorderStroke(1.dp, paper.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = bitmap != null && !imgPath.isNullOrBlank()) {
                        if (!imgPath.isNullOrBlank()) onImageClick(imgPath)
                    }
            ) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = block.text.ifBlank { "书籍插图" },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 100.dp, max = imgMaxHeight)
                            .graphicsLayer {
                                alpha = if (settings.theme == ThemeMode.NIGHT) 0.88f else 1f
                            },
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = block.text.ifBlank { "插图加载中..." },
                            fontSize = 12.sp,
                            color = paper.muted
                        )
                    }
                }
            }
            if (block.text.isNotBlank() && block.text != "插图") {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = block.text,
                    fontSize = 12.sp,
                    color = paper.muted
                )
            }
        }
        return
    }

    val displayText = if (settings.firstLineIndent && block.kind == BlockKind.BODY) {
        "　　${block.text}"
    } else {
        block.text
    }

    val sectionAnnotations = remember(annotations, sectionIndex, displayText) {
        annotations.filter {
            (it.kind == "highlight" || it.kind == "note") &&
                it.unitIndex == sectionIndex &&
                it.quote.isNotBlank() &&
                displayText.contains(it.quote, ignoreCase = true)
        }
    }

    val isTtsMatch = ttsState.isPlaying &&
        ttsState.currentSentenceText.isNotEmpty() &&
        displayText.contains(ttsState.currentSentenceText.take(18), ignoreCase = true)

    val annotatedText: AnnotatedString = remember(
        displayText,
        sectionAnnotations,
        isTtsMatch,
        ttsState.currentSentenceText,
        paper
    ) {
        buildAnnotatedString {
            append(displayText)
            sectionAnnotations.forEach { ann ->
                val idx = displayText.indexOf(ann.quote, ignoreCase = true)
                if (idx >= 0) {
                    val end = (idx + ann.quote.length).coerceAtMost(displayText.length)
                    val hc = HighlightColor.fromKey(ann.colorKey)
                    addStyle(
                        style = SpanStyle(background = Color(hc.argb)),
                        start = idx,
                        end = end
                    )
                }
            }
            if (isTtsMatch) {
                val snippet = ttsState.currentSentenceText.take(28)
                val tIdx = displayText.indexOf(snippet, ignoreCase = true)
                if (tIdx >= 0) {
                    val tEnd = (tIdx + ttsState.currentSentenceText.length).coerceAtMost(displayText.length)
                    addStyle(
                        style = SpanStyle(background = paper.accentSoft, color = paper.accent),
                        start = tIdx,
                        end = tEnd
                    )
                }
            }
        }
    }

    var blockRootPos by remember { mutableStateOf(Offset.Zero) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { blockRootPos = it.positionInRoot() }
            .pointerInput(sectionIndex, block.text) {
                detectTapGestures(
                    onDoubleTap = { onDoubleTap() },
                    onTap = { localOffset ->
                        onTap(blockRootPos.x + localOffset.x, blockRootPos.y + localOffset.y)
                    }
                )
            }
    ) {
        when (block.kind) {
            BlockKind.HEADING_1 -> {
                Text(
                    text = annotatedText,
                    fontSize = (settings.fontSizeSp + 6f).sp,
                    lineHeight = ((settings.fontSizeSp + 6f) * 1.4f).sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                    color = paper.ink
                )
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = paper.border)
            }
            BlockKind.HEADING_2 -> {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = annotatedText,
                    fontSize = (settings.fontSizeSp + 3f).sp,
                    lineHeight = ((settings.fontSizeSp + 3f) * 1.45f).sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Serif,
                    color = paper.ink
                )
            }
            BlockKind.HEADING_3 -> {
                Text(
                    text = annotatedText,
                    fontSize = (settings.fontSizeSp + 1f).sp,
                    lineHeight = ((settings.fontSizeSp + 1f) * 1.5f).sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = fontFamily,
                    color = paper.ink
                )
            }
            BlockKind.QUOTE -> {
                Surface(
                    color = paper.surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, paper.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = annotatedText,
                        fontSize = (settings.fontSizeSp - 1f).coerceAtLeast(13f).sp,
                        lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                        fontFamily = FontFamily.Serif,
                        color = paper.muted,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
            BlockKind.CODE -> {
                Surface(
                    color = paper.surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, paper.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = annotatedText,
                        fontSize = (settings.fontSizeSp - 3f).coerceAtLeast(12f).sp,
                        lineHeight = ((settings.fontSizeSp - 3f) * 1.5f).sp,
                        fontFamily = FontFamily.Monospace,
                        color = paper.ink,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            BlockKind.BODY, BlockKind.IMAGE, BlockKind.TOC_LINK -> {
                Text(
                    text = annotatedText,
                    fontSize = settings.fontSizeSp.sp,
                    lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                    fontFamily = fontFamily,
                    letterSpacing = letterSpacing,
                    color = paper.ink
                )
            }
        }

        // Inline Margin Note Badge(s) attached to this paragraph
        val noteAnnotations = sectionAnnotations.filter { !it.note.isNullOrBlank() }
        if (noteAnnotations.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            noteAnnotations.forEach { ann ->
                val hc = HighlightColor.fromKey(ann.colorKey)
                Surface(
                    onClick = { onEditAnnotation(ann) },
                    color = paper.surface,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, paper.border),
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(hc.argb).copy(alpha = 0.95f))
                        )
                        Text(
                            text = "批注：${ann.note}",
                            fontSize = 11.sp,
                            color = paper.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

private fun paginateSections(
    sections: List<com.suye.reader.model.DocumentSection>,
    contentWidthDp: Float,
    availableHeightDp: Float,
    fontSizeSp: Float,
    fontScale: Float,
    lineHeightMult: Float,
    paraSpacingDp: Float,
    firstLineIndent: Boolean
): List<ReaderPageSlice> {
    val result = mutableListOf<ReaderPageSlice>()

    fun estimateBlockHeight(block: DocumentBlock): Float {
        if (block.kind == BlockKind.IMAGE) {
            val captionExtra = if (block.text.isNotBlank() && block.text != "插图") 28f else 0f
            return (availableHeightDp * 0.55f).coerceIn(180f, 300f) + captionExtra + paraSpacingDp
        }
        val effFontSp = when (block.kind) {
            BlockKind.HEADING_1 -> fontSizeSp + 6f
            BlockKind.HEADING_2 -> fontSizeSp + 3f
            BlockKind.HEADING_3 -> fontSizeSp + 1f
            BlockKind.CODE -> (fontSizeSp - 3f).coerceAtLeast(12f)
            else -> fontSizeSp
        }
        val effFontDp = effFontSp * fontScale
        val charsPerLine = (contentWidthDp / effFontDp).coerceAtLeast(8f)
        val text = if (firstLineIndent && block.kind == BlockKind.BODY) "　　${block.text}" else block.text
        var weightedLen = 0f
        for (ch in text) {
            weightedLen += if (ch.code < 128) 0.56f else 1.0f
        }
        val lines = ceil(weightedLen / charsPerLine).coerceAtLeast(1f)
        val extra = when (block.kind) {
            BlockKind.HEADING_1 -> 16f
            BlockKind.QUOTE, BlockKind.CODE, BlockKind.TOC_LINK -> 26f
            else -> 0f
        }
        return lines * effFontDp * lineHeightMult + paraSpacingDp + extra
    }

    sections.forEachIndexed { sIdx, sec ->
        val sectionBlocks = sec.blocks.ifEmpty { listOf(DocumentBlock(BlockKind.BODY, sec.plainText)) }
        val rawPlain = sec.plainText
        var searchCursor = 0
        val expandedBlocks = mutableListOf<Triple<DocumentBlock, Int, Int>>()

        // Split oversized paragraphs while preserving exact char offsets in sec.plainText
        for (blk in sectionBlocks) {
            val probe = blk.text.take(24)
            val found = if (probe.isNotEmpty() && blk.kind != BlockKind.IMAGE) rawPlain.indexOf(probe, startIndex = searchCursor) else -1
            val blkStart = if (found >= 0) found else searchCursor
            if (found >= 0) {
                searchCursor = (found + blk.text.length).coerceAtMost(rawPlain.length)
            } else if (blk.kind != BlockKind.IMAGE) {
                searchCursor += blk.text.length
            }

            val h = estimateBlockHeight(blk)
            if (blk.kind == BlockKind.IMAGE || blk.kind == BlockKind.TOC_LINK || h <= availableHeightDp * 0.85f || blk.text.length < 180) {
                expandedBlocks.add(Triple(blk, blkStart, blkStart + blk.text.length))
            } else {
                val chunks = ceil(h / (availableHeightDp * 0.72f)).toInt().coerceAtLeast(2)
                val chunkLen = (blk.text.length / chunks).coerceAtLeast(80)
                var pos = 0
                while (pos < blk.text.length) {
                    val end = (pos + chunkLen).coerceAtMost(blk.text.length)
                    expandedBlocks.add(
                        Triple(
                            DocumentBlock(
                                kind = blk.kind,
                                text = blk.text.substring(pos, end),
                                imagePath = blk.imagePath,
                                anchorId = if (pos == 0) blk.anchorId else null,
                                linkUnitIndex = blk.linkUnitIndex,
                                linkAnchorId = blk.linkAnchorId
                            ),
                            blkStart + pos,
                            blkStart + end
                        )
                    )
                    pos = end
                }
            }
        }

        val secPages = mutableListOf<Triple<List<DocumentBlock>, Int, Int>>()
        val currentBucket = mutableListOf<DocumentBlock>()
        var bucketStartOffset = 0
        var bucketEndOffset = 0
        var currentHeight = 0f

        for ((blk, startOff, endOff) in expandedBlocks) {
            val bh = estimateBlockHeight(blk)
            if (currentBucket.isNotEmpty() && currentHeight + bh > availableHeightDp) {
                secPages.add(Triple(currentBucket.toList(), bucketStartOffset, bucketEndOffset))
                currentBucket.clear()
                currentHeight = 0f
            }
            if (currentBucket.isEmpty()) {
                bucketStartOffset = startOff
            }
            currentBucket.add(blk)
            bucketEndOffset = endOff
            currentHeight += bh
        }
        if (currentBucket.isNotEmpty()) {
            secPages.add(Triple(currentBucket.toList(), bucketStartOffset, bucketEndOffset))
        }
        if (secPages.isEmpty()) {
            secPages.add(Triple(emptyList(), 0, 0))
        }

        val totalForSection = secPages.size
        secPages.forEachIndexed { pIdx, (pBlocks, pStart, pEnd) ->
            result.add(
                ReaderPageSlice(
                    sectionIndex = sIdx,
                    sectionTitle = sec.title,
                    blocks = pBlocks,
                    pageInSection = pIdx + 1,
                    sectionTotalPages = totalForSection,
                    startCharOffset = pStart,
                    endCharOffset = pEnd
                )
            )
        }
    }

    return result.ifEmpty {
        listOf(ReaderPageSlice(0, "", emptyList(), 1, 1, 0, 0))
    }
}

@Composable
private fun PdfReaderCanvas(
    content: ParsedBookContent,
    currentUnitIndex: Int,
    totalUnits: Int,
    pageTurnNonce: Int,
    pendingStep: Int,
    onUnitChanged: (Int) -> Unit,
    onTapZone: (globalX: Float, globalY: Float) -> Unit
) {
    val paper = LocalPaperColors.current
    val pagerState = rememberPagerState(initialPage = currentUnitIndex) { totalUnits }

    LaunchedEffect(currentUnitIndex) {
        if (pagerState.currentPage != currentUnitIndex) {
            pagerState.scrollToPage(currentUnitIndex)
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        onUnitChanged(pagerState.currentPage)
    }
    LaunchedEffect(pageTurnNonce) {
        if (pageTurnNonce > 0 && pendingStep != 0) {
            val target = (pagerState.currentPage + pendingStep).coerceIn(0, (totalUnits - 1).coerceAtLeast(0))
            pagerState.animateScrollToPage(target)
        }
    }

    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
        var bitmap by remember(page) { mutableStateOf<Bitmap?>(null) }
        var scale by remember(page) { mutableFloatStateOf(1f) }
        var offset by remember(page) { mutableStateOf(Offset.Zero) }
        var rootPos by remember { mutableStateOf(Offset.Zero) }

        LaunchedEffect(page) {
            bitmap = content.pdfRendererLoader?.invoke(page)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { rootPos = it.positionInRoot() }
                .pointerInput(page) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pointerCount = event.changes.count { it.pressed }
                            if (pointerCount >= 2 || scale > 1.02f) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val newScale = (scale * zoomChange).coerceIn(1f, 3.5f)
                                scale = newScale
                                offset = if (newScale <= 1.02f) {
                                    Offset.Zero
                                } else {
                                    offset + panChange
                                }
                                if (pointerCount >= 2 || scale > 1.02f) {
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(page) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.05f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2f
                            }
                        },
                        onTap = { tapOffset ->
                            onTapZone(rootPos.x + tapOffset.x, rootPos.y + tapOffset.y)
                        }
                    )
                }
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "PDF 第 ${page + 1} 页",
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                    contentScale = ContentScale.Fit
                )
            } else {
                Text("正在渲染第 ${page + 1} 页...", color = paper.muted, fontSize = 13.sp)
            }

            if (scale > 1.05f) {
                Surface(
                    onClick = {
                        scale = 1f
                        offset = Offset.Zero
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = paper.elevated.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, paper.border),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = paper.ink, modifier = Modifier.size(14.dp))
                        Text("${String.format("%.1f", scale)}x 还原", fontSize = 11.sp, color = paper.ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun ComicReaderCanvas(
    content: ParsedBookContent,
    currentUnitIndex: Int,
    totalUnits: Int,
    viewMode: ComicViewMode,
    pageTurnNonce: Int,
    pendingStep: Int,
    onUnitChanged: (Int) -> Unit,
    onTapZone: (globalX: Float, globalY: Float) -> Unit
) {
    val paper = LocalPaperColors.current

    if (viewMode == ComicViewMode.WEBTOON) {
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentUnitIndex)
        LaunchedEffect(currentUnitIndex) {
            if (listState.firstVisibleItemIndex != currentUnitIndex) {
                listState.scrollToItem(currentUnitIndex)
            }
        }
        LaunchedEffect(listState.firstVisibleItemIndex) {
            onUnitChanged(listState.firstVisibleItemIndex)
        }
        LaunchedEffect(pageTurnNonce) {
            if (pageTurnNonce > 0 && pendingStep != 0) {
                val stepPx = (listState.layoutInfo.viewportEndOffset.takeIf { it > 0 }?.toFloat() ?: 1200f) * 0.8f
                listState.animateScrollBy(pendingStep * stepPx)
            }
        }
        var rootPos by remember { mutableStateOf(Offset.Zero) }
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { rootPos = it.positionInRoot() }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onTapZone(rootPos.x + it.x, rootPos.y + it.y) }
                    )
                }
        ) {
            itemsIndexed(content.comicImagePaths) { idx, path ->
                var bmp by remember(path) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(path) {
                    bmp = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path) }
                }
                val image = bmp
                if (image != null) {
                    Image(
                        bitmap = image.asImageBitmap(),
                        contentDescription = "第 ${idx + 1} 页",
                        modifier = Modifier.fillMaxWidth(),
                        contentScale = ContentScale.FillWidth
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(260.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("加载第 ${idx + 1} 页...", color = paper.muted, fontSize = 12.sp)
                    }
                }
            }
        }
    } else {
        val pagerState = rememberPagerState(initialPage = currentUnitIndex) { totalUnits }
        LaunchedEffect(currentUnitIndex) {
            if (pagerState.currentPage != currentUnitIndex) {
                pagerState.scrollToPage(currentUnitIndex)
            }
        }
        LaunchedEffect(pagerState.currentPage) {
            onUnitChanged(pagerState.currentPage)
        }
        LaunchedEffect(pageTurnNonce) {
            if (pageTurnNonce > 0 && pendingStep != 0) {
                val target = (pagerState.currentPage + pendingStep).coerceIn(0, (totalUnits - 1).coerceAtLeast(0))
                pagerState.animateScrollToPage(target)
            }
        }
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            var bmp by remember(page) { mutableStateOf<Bitmap?>(null) }
            var scale by remember(page) { mutableFloatStateOf(1f) }
            var offset by remember(page) { mutableStateOf(Offset.Zero) }
            var rootPos by remember { mutableStateOf(Offset.Zero) }

            LaunchedEffect(page) {
                bmp = withContext(Dispatchers.IO) {
                    BitmapFactory.decodeFile(content.comicImagePaths.getOrNull(page))
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { rootPos = it.positionInRoot() }
                    .pointerInput(page) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pointerCount = event.changes.count { it.pressed }
                                if (pointerCount >= 2 || scale > 1.02f) {
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val newScale = (scale * zoomChange).coerceIn(1f, 3.5f)
                                    scale = newScale
                                    offset = if (newScale <= 1.02f) Offset.Zero else offset + panChange
                                    if (pointerCount >= 2 || scale > 1.02f) {
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .pointerInput(page) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2f
                                }
                            },
                            onTap = { onTapZone(rootPos.x + it.x, rootPos.y + it.y) }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                val image = bmp
                if (image != null) {
                    Image(
                        bitmap = image.asImageBitmap(),
                        contentDescription = "第 ${page + 1} 页",
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text("加载第 ${page + 1} 页...", color = paper.muted, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun SheetReaderCanvas(
    content: ParsedBookContent,
    currentUnitIndex: Int,
    onUnitChanged: (Int) -> Unit,
    onHeaderTap: () -> Unit
) {
    val paper = LocalPaperColors.current
    val sheet = content.sheets.getOrNull(currentUnitIndex) ?: return

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onHeaderTap)
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(sheet.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = paper.ink)
            Text("点击标题栏切换工具栏 · ${sheet.rows.size} 行", fontSize = 11.sp, color = paper.muted)
        }

        if (content.sheets.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                content.sheets.forEachIndexed { idx, item ->
                    Surface(
                        onClick = { onUnitChanged(idx) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (idx == currentUnitIndex) paper.accent else paper.surface
                    ) {
                        Text(
                            text = item.name,
                            color = if (idx == currentUnitIndex) paper.accentInk else paper.ink,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(rememberScrollState())
        ) {
            item {
                Row(
                    modifier = Modifier
                        .background(paper.surface)
                        .padding(vertical = 10.dp, horizontal = 8.dp)
                ) {
                    sheet.headers.forEach { header ->
                        Text(
                            text = header,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = paper.ink,
                            modifier = Modifier.width(140.dp).padding(end = 12.dp)
                        )
                    }
                }
                HorizontalDivider(color = paper.border)
            }
            itemsIndexed(sheet.rows) { _, row ->
                Row(modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)) {
                    sheet.headers.indices.forEach { cIdx ->
                        Text(
                            text = row.getOrElse(cIdx) { "" },
                            fontSize = 13.sp,
                            color = paper.ink,
                            modifier = Modifier.width(140.dp).padding(end = 12.dp)
                        )
                    }
                }
                HorizontalDivider(color = paper.border.copy(alpha = 0.5f))
            }
        }
    }
}

@Composable
private fun CodeReaderCanvas(
    content: ParsedBookContent,
    settings: ReaderSettings,
    initialLineOffset: Int,
    onOffsetChanged: (Int) -> Unit,
    onTapCenter: () -> Unit
) {
    val paper = LocalPaperColors.current
    val initialLine = initialLineOffset.coerceIn(0, (content.codeLines.size - 1).coerceAtLeast(0))
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialLine)

    LaunchedEffect(listState.firstVisibleItemIndex) {
        onOffsetChanged(listState.firstVisibleItemIndex)
    }

    SelectionContainer(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onTapCenter() })
            }
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            itemsIndexed(content.codeLines) { idx, line ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(
                        text = "${idx + 1}",
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = paper.muted,
                        modifier = Modifier.width(44.dp)
                    )
                    Text(
                        text = line,
                        fontSize = (settings.fontSizeSp - 3f).coerceAtLeast(12f).sp,
                        fontFamily = FontFamily.Monospace,
                        color = paper.ink
                    )
                }
            }
        }
    }
}

@Composable
private fun TtsBottomDock(
    state: TtsPlaybackState,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onRateChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onSleepChange: (Int) -> Unit,
    onStopAfterChapter: (Boolean) -> Unit,
    onOpenEngineSheet: () -> Unit,
    onClose: () -> Unit
) {
    val paper = LocalPaperColors.current

    Surface(
        color = paper.elevated,
        border = BorderStroke(1.dp, paper.border),
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    val engineSuffix = if (state.activeEngineLabel.isNotBlank()) " · ${state.activeEngineLabel}" else ""
                    Text(
                        text = "${state.currentUnitLabel.ifEmpty { "语音朗读" }} · ${state.currentSentenceIndex + 1}/${state.totalSentences.coerceAtLeast(1)}$engineSuffix",
                        fontSize = 11.sp,
                        color = paper.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = state.currentSentenceText.ifEmpty { "点击播放开始后台听书（支持锁屏控制）" },
                        fontSize = 13.sp,
                        color = paper.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenEngineSheet,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, paper.border)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = null,
                            tint = paper.accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("引擎", fontSize = 11.sp, color = paper.ink)
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = paper.muted)
                    }
                }
            }

            LinearProgressIndicator(
                progress = {
                    val total = state.totalSentences.coerceAtLeast(1).toFloat()
                    ((state.currentSentenceIndex + 1) / total).coerceIn(0f, 1f)
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(2.dp),
                color = paper.accent,
                trackColor = paper.border
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onPrev) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一句", tint = paper.ink)
                    }
                    Button(
                        onClick = onPlayPause,
                        colors = ButtonDefaults.buttonColors(containerColor = paper.accent),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = paper.accentInk
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (state.isPlaying) "暂停" else "朗读", color = paper.accentInk, fontSize = 13.sp)
                    }
                    IconButton(onClick = onNext) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "下一句", tint = paper.ink)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val nextRate = when {
                        state.speechRate < 1.0f -> 1.0f
                        state.speechRate < 1.25f -> 1.25f
                        state.speechRate < 1.5f -> 1.5f
                        state.speechRate < 2.0f -> 2.0f
                        else -> 0.8f
                    }
                    OutlinedButton(
                        onClick = { onRateChange(nextRate) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("${state.speechRate}x", fontSize = 12.sp, color = paper.ink)
                    }

                    val sleepMinutes = if (state.sleepRemainingSeconds > 0) "${state.sleepRemainingSeconds / 60 + 1}分" else "定时"
                    OutlinedButton(
                        onClick = {
                            val nextMin = when {
                                state.sleepRemainingSeconds <= 0 -> 15
                                state.sleepRemainingSeconds <= 15 * 60 -> 30
                                state.sleepRemainingSeconds <= 30 * 60 -> 60
                                else -> 0
                            }
                            onSleepChange(nextMin)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(sleepMinutes, fontSize = 12.sp, color = if (state.sleepRemainingSeconds > 0) paper.accent else paper.ink)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text("音调 ${String.format("%.1f", state.pitch)}", fontSize = 11.sp, color = paper.muted)
                    Slider(
                        value = state.pitch,
                        onValueChange = onPitchChange,
                        valueRange = 0.7f..1.3f,
                        modifier = Modifier.width(120.dp).padding(horizontal = 6.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("播完本节停", fontSize = 11.sp, color = paper.muted)
                    Spacer(modifier = Modifier.width(6.dp))
                    Switch(
                        checked = state.stopAfterChapter,
                        onCheckedChange = onStopAfterChapter
                    )
                }
            }
        }
    }
}

@Composable
private fun TtsEngineSelectorSheetContent(
    state: TtsPlaybackState,
    paper: PaperColors,
    onSelectEngine: (String) -> Unit,
    onSelectVoice: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(500.dp)
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TTS 语音引擎与音色",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = paper.ink
                )
                Text(
                    text = "当前生效：${state.activeEngineLabel.ifEmpty { "系统默认" }}（仅作用于本应用）",
                    fontSize = 11.sp,
                    color = paper.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "刷新引擎列表", tint = paper.muted)
                }
                OutlinedButton(
                    onClick = onOpenSystemSettings,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    border = BorderStroke(1.dp, paper.border)
                ) {
                    Text("系统 TTS 设置", fontSize = 11.sp, color = paper.accent)
                }
            }
        }

        HorizontalDivider(color = paper.border)

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            item {
                Text("已安装的 TTS 服务引擎", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = paper.muted)
            }

            item {
                val selected = state.selectedEnginePackage.isBlank()
                Surface(
                    onClick = { onSelectEngine("") },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) paper.accentSoft else paper.surface,
                    border = BorderStroke(1.dp, if (selected) paper.accent else paper.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "跟随系统默认",
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) paper.accent else paper.ink
                            )
                            Text(
                                text = "自动采用手机系统中当前设定的默认 TTS 引擎",
                                fontSize = 11.sp,
                                color = paper.muted
                            )
                        }
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = "已选中", tint = paper.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            itemsIndexed(state.availableEngines) { _, engine ->
                val selected = state.selectedEnginePackage == engine.packageName
                Surface(
                    onClick = { onSelectEngine(engine.packageName) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) paper.accentSoft else paper.surface,
                    border = BorderStroke(1.dp, if (selected) paper.accent else paper.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = engine.label,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) paper.accent else paper.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = engine.packageName + if (engine.isSystemDefault) " · 系统当前默认" else "",
                                fontSize = 11.sp,
                                color = paper.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (selected) {
                            Icon(Icons.Rounded.Check, contentDescription = "已选中", tint = paper.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            if (state.availableEngines.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = paper.surface,
                        border = BorderStroke(1.dp, paper.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "暂未检测到更多 TTS 引擎，请点击右上角刷新或前往系统 TTS 设置检查安装情况。",
                            fontSize = 12.sp,
                            color = paper.muted,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }

            if (state.availableVoices.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "当前引擎可用音色 (${state.availableVoices.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = paper.muted
                    )
                }

                item {
                    val isAutoVoice = state.selectedVoiceName.isBlank()
                    Surface(
                        onClick = { onSelectVoice("") },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isAutoVoice) paper.accentSoft else paper.surface,
                        border = BorderStroke(1.dp, if (isAutoVoice) paper.accent else paper.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "自动选择音色（中文优先）",
                                fontSize = 13.sp,
                                fontWeight = if (isAutoVoice) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isAutoVoice) paper.accent else paper.ink
                            )
                            if (isAutoVoice) {
                                Icon(Icons.Rounded.Check, contentDescription = "已选中", tint = paper.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                itemsIndexed(state.availableVoices) { _, voice ->
                    val selected = state.selectedVoiceName == voice.name
                    Surface(
                        onClick = { onSelectVoice(voice.name) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) paper.accentSoft else paper.surface,
                        border = BorderStroke(1.dp, if (selected) paper.accent else paper.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = voice.name,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) paper.accent else paper.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val detail = voice.localeLabel + if (voice.isNetworkRequired) " · 在线音色" else " · 本地音色"
                                Text(
                                    text = detail.trim(' ', '·'),
                                    fontSize = 11.sp,
                                    color = paper.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = "已选中", tint = paper.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = paper.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.End
        ) {
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = paper.accent)
            ) {
                Text("完成", color = paper.accentInk)
            }
        }
    }
}

@Composable
private fun ImagePreviewOverlay(
    imagePath: String,
    onClose: () -> Unit
) {
    var bitmap by remember(imagePath) { mutableStateOf<Bitmap?>(null) }
    var scale by remember(imagePath) { mutableFloatStateOf(1f) }
    var offset by remember(imagePath) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(imagePath) {
        bitmap = withContext(Dispatchers.IO) {
            decodeSampledBitmap(imagePath, 2400, 2400)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            .pointerInput(imagePath) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        if (pointerCount >= 2 || scale > 1.02f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                            scale = newScale
                            offset = if (newScale <= 1.02f) Offset.Zero else offset + panChange
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(imagePath) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.2f
                        }
                    },
                    onTap = {
                        if (scale <= 1.05f) {
                            onClose()
                        } else {
                            scale = 1f
                            offset = Offset.Zero
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "插图全屏预览",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
                contentScale = ContentScale.Fit
            )
        } else {
            Text("正在加载高清插图...", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(12.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "关闭预览",
                tint = Color.White
            )
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.Black.copy(alpha = 0.6f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp)
        ) {
            Text(
                text = if (scale > 1.05f) {
                    "${String.format("%.1f", scale)}x · 轻触还原"
                } else {
                    "双指或双击缩放 · 轻触或按返回关闭"
                },
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }
    }
}

private fun decodeSampledBitmap(path: String, reqWidth: Int, reqHeight: Int): Bitmap? {
    return runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        var inSampleSize = 1
        val height = opts.outHeight
        val width = opts.outWidth
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
        BitmapFactory.decodeFile(path, decodeOpts)
    }.getOrNull()
}

