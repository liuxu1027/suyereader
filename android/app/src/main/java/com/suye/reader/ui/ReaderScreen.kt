package com.suye.reader.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suye.reader.model.AnnotationEntity
import com.suye.reader.model.BookEntity
import com.suye.reader.model.DocumentFormat
import com.suye.reader.model.ParsedBookContent
import com.suye.reader.model.ReaderFontFamily
import com.suye.reader.model.ReaderSettings
import com.suye.reader.model.ThemeMode
import com.suye.reader.model.TtsPlaybackState
import com.suye.reader.ui.theme.LocalPaperColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    book: BookEntity,
    content: ParsedBookContent,
    annotations: List<AnnotationEntity>,
    settings: ReaderSettings,
    ttsState: TtsPlaybackState,
    onBack: () -> Unit,
    onProgressChange: (unitIndex: Int, totalUnits: Int) -> Unit,
    onSettingsChange: (ReaderSettings) -> Unit,
    onToggleBookmark: (unitIndex: Int, unitLabel: String, preview: String) -> Unit,
    onAddNote: (unitIndex: Int, unitLabel: String, quote: String, note: String) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onOpenTts: () -> Unit,
    onTtsPlayPause: () -> Unit,
    onTtsPrev: () -> Unit,
    onTtsNext: () -> Unit,
    onTtsRateChange: (Float) -> Unit,
    onTtsPitchChange: (Float) -> Unit,
    onTtsSleepMinutes: (Int) -> Unit,
    onTtsStopAfterChapter: (Boolean) -> Unit
) {
    val paper = LocalPaperColors.current
    val scope = rememberCoroutineScope()

    val totalUnits = remember(content) {
        when (content.format) {
            DocumentFormat.PDF -> content.pdfPageCount.coerceAtLeast(1)
            DocumentFormat.CBZ, DocumentFormat.IMAGE -> content.comicImagePaths.size.coerceAtLeast(1)
            DocumentFormat.XLSX, DocumentFormat.CSV -> content.sheets.size.coerceAtLeast(1)
            else -> content.sections.size.coerceAtLeast(1)
        }
    }

    var currentUnitIndex by remember(book.id) {
        mutableIntStateOf(book.currentUnitIndex.coerceIn(0, (totalUnits - 1).coerceAtLeast(0)))
    }
    var showTocSheet by remember { mutableStateOf(false) }
    var showTypographySheet by remember { mutableStateOf(false) }
    var showTtsBar by remember { mutableStateOf(false) }
    var noteDialogQuote by remember { mutableStateOf<String?>(null) }
    var noteDraft by remember { mutableStateOf("") }

    val hasBookmarkHere = annotations.any { it.kind == "bookmark" && it.unitIndex == currentUnitIndex }

    LaunchedEffect(currentUnitIndex) {
        onProgressChange(currentUnitIndex, totalUnits)
    }

    Scaffold(
        containerColor = paper.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(paper.background)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回书架",
                            tint = paper.ink
                        )
                    }
                    Text(
                        text = content.title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = paper.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { showTocSheet = true }) {
                        Icon(Icons.Rounded.MenuBook, contentDescription = "目录与笔记", tint = paper.ink)
                    }
                    IconButton(onClick = {
                        showTtsBar = !showTtsBar
                        if (showTtsBar) onOpenTts()
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = "听书",
                            tint = if (ttsState.isPlaying || showTtsBar) paper.accent else paper.ink
                        )
                    }
                    IconButton(onClick = { showTypographySheet = true }) {
                        Icon(Icons.Rounded.Tune, contentDescription = "排版与主题", tint = paper.ink)
                    }
                    IconButton(onClick = {
                        val label = content.outline.getOrNull(currentUnitIndex)?.title ?: "第 ${currentUnitIndex + 1} 节"
                        val preview = content.plainChunks.getOrNull(currentUnitIndex)?.second?.take(70) ?: content.title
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
        },
        bottomBar = {
            if (showTtsBar) {
                TtsBottomDock(
                    state = ttsState,
                    onPlayPause = onTtsPlayPause,
                    onPrev = onTtsPrev,
                    onNext = onTtsNext,
                    onRateChange = onTtsRateChange,
                    onPitchChange = onTtsPitchChange,
                    onSleepChange = onTtsSleepMinutes,
                    onStopAfterChapter = onTtsStopAfterChapter,
                    onClose = { showTtsBar = false }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (content.format) {
                DocumentFormat.PDF -> {
                    val pagerState = rememberPagerState(initialPage = currentUnitIndex) { totalUnits }
                    LaunchedEffect(pagerState.currentPage) {
                        currentUnitIndex = pagerState.currentPage
                    }
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                        var bitmap by remember(page) { mutableStateOf<Bitmap?>(null) }
                        LaunchedEffect(page) {
                            bitmap = content.pdfRendererLoader?.invoke(page)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = bitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "PDF 第 ${page + 1} 页",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            } else {
                                Text("正在渲染第 ${page + 1} 页...", color = paper.muted, fontSize = 13.sp)
                            }
                        }
                    }
                }

                DocumentFormat.CBZ, DocumentFormat.IMAGE -> {
                    val pagerState = rememberPagerState(initialPage = currentUnitIndex) { totalUnits }
                    LaunchedEffect(pagerState.currentPage) {
                        currentUnitIndex = pagerState.currentPage
                    }
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                        var bmp by remember(page) { mutableStateOf<Bitmap?>(null) }
                        LaunchedEffect(page) {
                            bmp = withContext(Dispatchers.IO) {
                                BitmapFactory.decodeFile(content.comicImagePaths.getOrNull(page))
                            }
                        }
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            val image = bmp
                            if (image != null) {
                                Image(
                                    bitmap = image.asImageBitmap(),
                                    contentDescription = "第 ${page + 1} 页",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                }

                DocumentFormat.XLSX, DocumentFormat.CSV -> {
                    val sheet = content.sheets.getOrNull(currentUnitIndex)
                    if (sheet != null) {
                        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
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
                                            onClick = { currentUnitIndex = idx },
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
                }

                DocumentFormat.JSON, DocumentFormat.CODE -> {
                    SelectionContainer {
                        LazyColumn(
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

                else -> {
                    val section = content.sections.getOrNull(currentUnitIndex)
                    val fontFamily = when (settings.fontFamily) {
                        ReaderFontFamily.SERIF -> FontFamily.Serif
                        ReaderFontFamily.SANS -> FontFamily.SansSerif
                        ReaderFontFamily.MONO -> FontFamily.Monospace
                    }

                    SelectionContainer {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (section != null) {
                                item {
                                    Text(
                                        text = section.title,
                                        fontSize = (settings.fontSizeSp + 5f).sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = FontFamily.Serif,
                                        color = paper.ink,
                                        lineHeight = (settings.fontSizeSp + 12f).sp
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    HorizontalDivider(color = paper.border)
                                }

                                itemsIndexed(section.paragraphs) { _, paragraph ->
                                    val isTtsActive = ttsState.isPlaying &&
                                        ttsState.currentSentenceText.isNotEmpty() &&
                                        paragraph.contains(ttsState.currentSentenceText.take(18))

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (isTtsActive) paper.accentSoft else paper.background,
                                                RoundedCornerShape(6.dp)
                                            )
                                            .clickable {
                                                noteDialogQuote = paragraph.take(120)
                                                noteDraft = ""
                                            }
                                            .padding(vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = paragraph,
                                            fontSize = settings.fontSizeSp.sp,
                                            lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                                            fontFamily = fontFamily,
                                            color = paper.ink
                                        )
                                    }
                                }

                                if (content.sections.size > 1) {
                                    item {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            OutlinedButton(
                                                onClick = { if (currentUnitIndex > 0) currentUnitIndex-- },
                                                enabled = currentUnitIndex > 0
                                            ) {
                                                Text("上一章")
                                            }
                                            Text(
                                                text = "第 ${currentUnitIndex + 1} / ${content.sections.size} 章",
                                                color = paper.muted,
                                                fontSize = 12.sp,
                                                modifier = Modifier.align(Alignment.CenterVertically)
                                            )
                                            OutlinedButton(
                                                onClick = {
                                                    if (currentUnitIndex < content.sections.size - 1) currentUnitIndex++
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
        }
    }

    // Paragraph Note Dialog
    val quoteForNote = noteDialogQuote
    if (quoteForNote != null) {
        AlertDialog(
            onDismissRequest = { noteDialogQuote = null },
            containerColor = paper.elevated,
            title = { Text("添加段落批注", color = paper.ink, fontSize = 17.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "「$quoteForNote」",
                        fontSize = 12.sp,
                        color = paper.muted,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        placeholder = { Text("输入阅读批注...") },
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val label = content.outline.getOrNull(currentUnitIndex)?.title ?: "第 ${currentUnitIndex + 1} 节"
                        onAddNote(currentUnitIndex, label, quoteForNote, noteDraft.ifBlank { "高亮摘录" })
                        noteDialogQuote = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = paper.accent)
                ) {
                    Text("保存笔记", color = paper.accentInk)
                }
            },
            dismissButton = {
                TextButton(onClick = { noteDialogQuote = null }) {
                    Text("取消", color = paper.muted)
                }
            }
        )
    }

    // TOC, Annotations & Full-Text Search Bottom Sheet
    if (showTocSheet) {
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
            containerColor = paper.elevated
        ) {
            var activeTab by remember { mutableIntStateOf(0) }
            var searchQuery by remember { mutableStateOf("") }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
            ) {
                TabRow(
                    selectedTabIndex = activeTab,
                    containerColor = paper.elevated,
                    contentColor = paper.accent
                ) {
                    Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("目录大纲") })
                    Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("书签笔记 (${annotations.size})") })
                    Tab(selected = activeTab == 2, onClick = { activeTab = 2 }, text = { Text("全文检索") })
                }

                when (activeTab) {
                    0 -> LazyColumn(contentPadding = PaddingValues(16.dp)) {
                        itemsIndexed(content.outline) { _, node ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        currentUnitIndex = node.unitIndex.coerceIn(0, totalUnits - 1)
                                        showTocSheet = false
                                    }
                                    .padding(vertical = 12.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = node.title,
                                    color = if (node.unitIndex == currentUnitIndex) paper.accent else paper.ink,
                                    fontWeight = if (node.unitIndex == currentUnitIndex) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text("${node.unitIndex + 1}", fontSize = 12.sp, color = paper.muted)
                            }
                            HorizontalDivider(color = paper.border.copy(alpha = 0.5f))
                        }
                    }

                    1 -> LazyColumn(contentPadding = PaddingValues(16.dp)) {
                        itemsIndexed(annotations) { _, ann ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        currentUnitIndex = ann.unitIndex.coerceIn(0, totalUnits - 1)
                                        showTocSheet = false
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${ann.unitLabel} · ${if (ann.kind == "bookmark") "书签" else "笔记"}", fontSize = 11.sp, color = paper.accent)
                                    Text(ann.quote, fontSize = 13.sp, color = paper.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (!ann.note.isNullOrBlank()) {
                                        Text(ann.note, fontSize = 12.sp, color = paper.muted)
                                    }
                                }
                                IconButton(onClick = { onDeleteAnnotation(ann.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = paper.muted)
                                }
                            }
                            HorizontalDivider(color = paper.border.copy(alpha = 0.5f))
                        }
                    }

                    2 -> Column(modifier = Modifier.padding(16.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("输入关键词检索...") },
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
                                        (pos - 16).coerceAtLeast(0),
                                        (pos + 56).coerceAtMost(text.length)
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

    // Typography & Theme Bottom Sheet
    if (showTypographySheet) {
        ModalBottomSheet(
            onDismissRequest = { showTypographySheet = false },
            containerColor = paper.elevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("排版与纸张主题", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = paper.ink)

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEach { mode ->
                        val active = settings.theme == mode
                        OutlinedButton(
                            onClick = { onSettingsChange(settings.copy(theme = mode)) },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, if (active) paper.accent else paper.border)
                        ) {
                            Text(mode.label, fontSize = 12.sp, color = if (active) paper.accent else paper.ink)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    ReaderFontFamily.entries.forEach { f ->
                        val active = settings.fontFamily == f
                        OutlinedButton(
                            onClick = { onSettingsChange(settings.copy(fontFamily = f)) },
                            modifier = Modifier.weight(1f),
                            border = BorderStroke(1.dp, if (active) paper.accent else paper.border)
                        ) {
                            Text(f.label, fontSize = 12.sp, color = if (active) paper.accent else paper.ink)
                        }
                    }
                }

                Column {
                    Text("字号：${settings.fontSizeSp.toInt()} sp", fontSize = 12.sp, color = paper.muted)
                    Slider(
                        value = settings.fontSizeSp,
                        onValueChange = { onSettingsChange(settings.copy(fontSizeSp = it)) },
                        valueRange = 14f..26f
                    )
                }

                Column {
                    Text("行距：${String.format("%.1f", settings.lineHeightMultiplier)}x", fontSize = 12.sp, color = paper.muted)
                    Slider(
                        value = settings.lineHeightMultiplier,
                        onValueChange = { onSettingsChange(settings.copy(lineHeightMultiplier = it)) },
                        valueRange = 1.4f..2.2f
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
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
    onClose: () -> Unit
) {
    val paper = LocalPaperColors.current

    Surface(
        color = paper.elevated,
        border = BorderStroke(1.dp, paper.border),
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
                    Text(
                        text = "${state.currentUnitLabel.ifEmpty { "语音朗读" }} · ${state.currentSentenceIndex + 1}/${state.totalSentences.coerceAtLeast(1)}",
                        fontSize = 11.sp,
                        color = paper.muted
                    )
                    Text(
                        text = state.currentSentenceText.ifEmpty { "点击播放开始后台听书（支持锁屏控制）" },
                        fontSize = 13.sp,
                        color = paper.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = paper.muted)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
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
                            val nextMin = if (state.sleepRemainingSeconds > 0) 0 else 30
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
