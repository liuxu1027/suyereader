package com.suye.reader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.suye.reader.model.BookEntity
import com.suye.reader.model.DocumentFormat
import com.suye.reader.model.ThemeMode
import com.suye.reader.ui.theme.LocalPaperColors

enum class BookshelfCategory(val label: String) {
    ALL("全部典藏"),
    EBOOK("电子书与文稿"),
    OFFICE("办公与表格"),
    COMIC("漫画与图集"),
    CODE("代码与数据")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookshelfScreen(
    books: List<BookEntity>,
    currentTheme: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onImportClick: () -> Unit,
    onBookClick: (BookEntity) -> Unit,
    onDeleteBook: (BookEntity) -> Unit
) {
    val paper = LocalPaperColors.current
    var selectedCategory by remember { mutableStateOf(BookshelfCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredBooks = remember(books, selectedCategory, searchQuery) {
        books.filter { book ->
            val catMatch = when (selectedCategory) {
                BookshelfCategory.ALL -> true
                BookshelfCategory.EBOOK -> book.format in setOf(
                    DocumentFormat.PDF,
                    DocumentFormat.EPUB,
                    DocumentFormat.MOBI,
                    DocumentFormat.AZW3,
                    DocumentFormat.MARKDOWN,
                    DocumentFormat.TXT,
                    DocumentFormat.HTML
                )
                BookshelfCategory.OFFICE -> book.format in setOf(
                    DocumentFormat.DOCX,
                    DocumentFormat.XLSX,
                    DocumentFormat.CSV
                )
                BookshelfCategory.COMIC -> book.format in setOf(
                    DocumentFormat.CBZ,
                    DocumentFormat.IMAGE
                )
                BookshelfCategory.CODE -> book.format in setOf(
                    DocumentFormat.JSON,
                    DocumentFormat.CODE
                )
            }
            val q = searchQuery.trim().lowercase()
            val queryMatch = q.isEmpty() ||
                book.title.lowercase().contains(q) ||
                book.author.lowercase().contains(q) ||
                book.extension.lowercase().contains(q)
            catMatch && queryMatch
        }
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
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "素页阅览",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Serif,
                        color = paper.ink
                    )

                    Button(
                        onClick = onImportClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = paper.accent,
                            contentColor = paper.accentInk
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("导入文档", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
                HorizontalDivider(color = paper.border, thickness = 1.dp)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Search & Theme Quick Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("检索书名或格式", fontSize = 13.sp, color = paper.muted) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = paper.muted,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = paper.accent,
                        unfocusedBorderColor = paper.border,
                        focusedContainerColor = paper.elevated,
                        unfocusedContainerColor = paper.elevated,
                        focusedTextColor = paper.ink,
                        unfocusedTextColor = paper.ink
                    )
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = paper.surface,
                    border = BorderStroke(1.dp, paper.border)
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = mode == currentTheme
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (selected) paper.elevated else paper.surface)
                                    .clickable { onThemeChange(mode) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = when (mode) {
                                        ThemeMode.DAY -> "纸白"
                                        ThemeMode.SEPIA -> "羊皮"
                                        ThemeMode.NIGHT -> "夜间"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) paper.ink else paper.muted
                                )
                            }
                        }
                    }
                }
            }

            // Category Filter Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BookshelfCategory.entries.forEach { cat ->
                    val active = cat == selectedCategory
                    Surface(
                        onClick = { selectedCategory = cat },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) paper.accentSoft else paper.background,
                        border = BorderStroke(1.dp, if (active) paper.accent else paper.border)
                    ) {
                        Text(
                            text = cat.label,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                            color = if (active) paper.accent else paper.muted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            if (filteredBooks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("暂无匹配的本地文档", color = paper.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("点击右上角导入 PDF、EPUB、DOCX、XLSX、CBZ 或文本", color = paper.muted, fontSize = 13.sp)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 152.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    items(filteredBooks, key = { it.id }) { book ->
                        BookGridCard(
                            book = book,
                            onClick = { onBookClick(book) },
                            onDelete = { onDeleteBook(book) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookGridCard(
    book: BookEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val paper = LocalPaperColors.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f),
            shape = RoundedCornerShape(12.dp),
            color = paper.surface,
            border = BorderStroke(1.dp, paper.border)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = book.format.label,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = paper.muted
                )
                Column {
                    HorizontalDivider(
                        modifier = Modifier.width(28.dp),
                        color = paper.border,
                        thickness = 1.dp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = book.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = FontFamily.Serif,
                        color = paper.ink,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 20.sp
                    )
                }
                Column {
                    Text(
                        text = book.author,
                        fontSize = 11.sp,
                        color = paper.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (book.progress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp)),
                        color = paper.accent,
                        trackColor = paper.border
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = book.title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = paper.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${book.format.label} · ${book.progress}%",
                    fontSize = 11.sp,
                    color = paper.muted
                )
            }
            if (!book.isSample) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "移除",
                        tint = paper.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
