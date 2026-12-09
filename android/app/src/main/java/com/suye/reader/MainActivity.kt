package com.suye.reader

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.suye.reader.data.AppDatabase
import com.suye.reader.data.PreferencesStore
import com.suye.reader.model.AnnotationEntity
import com.suye.reader.model.BookEntity
import com.suye.reader.model.DocumentFormat
import com.suye.reader.model.ParsedBookContent
import com.suye.reader.model.TtsPlaybackState
import com.suye.reader.parser.DocumentParser
import com.suye.reader.tts.TtsPlaybackService
import com.suye.reader.ui.BookshelfScreen
import com.suye.reader.ui.ReaderScreen
import com.suye.reader.ui.theme.SuyeReaderTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {

    private lateinit var database: AppDatabase
    private lateinit var prefsStore: PreferencesStore

    private var ttsService: TtsPlaybackService? = null
    private val ttsUiState = MutableStateFlow(TtsPlaybackState())
    private var serviceBound = false

    private val volumeKeyEvents = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    private var isReadingModeActive = false
    private var isVolumeKeyTurnEnabled = true

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as? TtsPlaybackService.LocalBinder ?: return
            ttsService = binder.getService()
            serviceBound = true
            val currentPrefs = prefsStore.loadSettings()
            ttsService?.setPreferredEngine(
                enginePackage = currentPrefs.ttsEnginePackage,
                voiceName = currentPrefs.ttsVoiceName,
                resumeIfPlaying = false
            )
            lifecycleScope.launch {
                ttsService?.state?.collectLatest { st ->
                    ttsUiState.value = st
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            serviceBound = false
            ttsService = null
        }
    }

    private val openFilesLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            lifecycleScope.launch {
                uris.forEach { uri -> importUri(uri, persistPermission = true) }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        database = AppDatabase.getInstance(this)
        prefsStore = PreferencesStore(this)

        lifecycleScope.launch {
            if (database.bookDao().count() == 0) {
                DocumentParser.defaultSamples().forEach { database.bookDao().upsert(it) }
            }
            handleIncomingIntent(intent)
        }

        val ttsIntent = Intent(this, TtsPlaybackService::class.java)
        bindService(ttsIntent, connection, Context.BIND_AUTO_CREATE)

        setContent {
            val books by database.bookDao().observeAll().collectAsState(initial = emptyList())
            var settings by remember { mutableStateOf(prefsStore.loadSettings()) }
            var activeBook by remember { mutableStateOf<BookEntity?>(null) }
            var parsedContent by remember { mutableStateOf<ParsedBookContent?>(null) }
            var isLoadingDoc by remember { mutableStateOf(false) }
            var openErrorMessage by remember { mutableStateOf<String?>(null) }
            val ttsState by ttsUiState.collectAsState()
            val scope = rememberCoroutineScope()

            LaunchedEffect(activeBook, settings.keepScreenOn, settings.volumeKeyTurnPage) {
                isReadingModeActive = activeBook != null
                isVolumeKeyTurnEnabled = settings.volumeKeyTurnPage
                if (activeBook != null && settings.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            SuyeReaderTheme(themeMode = settings.theme) {
                val openedBook = activeBook
                val openedContent = parsedContent

                if (isLoadingDoc) {
                    BackHandler(enabled = true) {}
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (openedBook != null && openedContent != null) {
                    val annotations by database.annotationDao()
                        .observeForBook(openedBook.id)
                        .collectAsState(initial = emptyList())

                    ReaderScreen(
                        book = openedBook,
                        content = openedContent,
                        annotations = annotations,
                        settings = settings,
                        ttsState = ttsState,
                        volumeKeyEvents = volumeKeyEvents,
                        onBack = {
                            openedContent.cleanup()
                            parsedContent = null
                            activeBook = null
                        },
                        onProgressChange = { unitIdx, offset, pct, totalUnits ->
                            lifecycleScope.launch {
                                database.bookDao().updateProgress(
                                    bookId = openedBook.id,
                                    progress = pct,
                                    unitIndex = unitIdx,
                                    offset = offset,
                                    totalUnits = totalUnits,
                                    lastReadAt = System.currentTimeMillis()
                                )
                            }
                        },
                        onSettingsChange = { updated ->
                            settings = updated
                            prefsStore.saveSettings(updated)
                        },
                        onToggleBookmark = { unitIdx, unitLabel, preview ->
                            scope.launch {
                                val existing = annotations.firstOrNull {
                                    it.kind == "bookmark" && it.unitIndex == unitIdx
                                }
                                if (existing != null) {
                                    database.annotationDao().deleteById(existing.id)
                                } else {
                                    database.annotationDao().insert(
                                        AnnotationEntity(
                                            id = UUID.randomUUID().toString(),
                                            bookId = openedBook.id,
                                            kind = "bookmark",
                                            unitIndex = unitIdx,
                                            unitLabel = unitLabel,
                                            quote = preview,
                                            createdAt = System.currentTimeMillis()
                                        )
                                    )
                                }
                            }
                        },
                        onAddHighlightOrNote = { unitIdx, unitLabel, quote, note, colorKey ->
                            scope.launch {
                                database.annotationDao().insert(
                                    AnnotationEntity(
                                        id = UUID.randomUUID().toString(),
                                        bookId = openedBook.id,
                                        kind = if (note.isNullOrBlank()) "highlight" else "note",
                                        unitIndex = unitIdx,
                                        unitLabel = unitLabel,
                                        quote = quote,
                                        note = note,
                                        colorKey = colorKey,
                                        createdAt = System.currentTimeMillis()
                                    )
                                )
                            }
                        },
                        onUpdateAnnotation = { annId, note, colorKey ->
                            scope.launch {
                                database.annotationDao().updateNoteAndColor(annId, note, colorKey)
                            }
                        },
                        onDeleteAnnotation = { annId ->
                            scope.launch { database.annotationDao().deleteById(annId) }
                        },
                        onOpenTts = { startUnitIdx, anchorText, charHint, autoPlay ->
                            ttsService?.refreshEnginesAndVoices()
                            val queue = TtsPlaybackService.splitChunksToSentences(openedContent.plainChunks)
                            ttsService?.loadBookQueue(
                                bookId = openedBook.id,
                                bookTitle = openedContent.title,
                                items = queue,
                                startUnitIndex = startUnitIdx,
                                anchorText = anchorText,
                                anchorCharHint = charHint,
                                autoPlay = autoPlay,
                                rate = settings.ttsRate,
                                pitch = settings.ttsPitch,
                                stopAfterChapter = settings.ttsStopAfterChapter
                            )
                        },
                        onTtsPlayPause = {
                            if (ttsState.isPlaying) ttsService?.pausePlayback()
                            else ttsService?.resumeOrPlay()
                        },
                        onTtsPrev = { ttsService?.prevSentence() },
                        onTtsNext = { ttsService?.nextSentence() },
                        onTtsRateChange = { rate ->
                            settings = settings.copy(ttsRate = rate)
                            prefsStore.saveSettings(settings)
                            ttsService?.updateRateAndPitch(rate, settings.ttsPitch)
                        },
                        onTtsPitchChange = { pitch ->
                            settings = settings.copy(ttsPitch = pitch)
                            prefsStore.saveSettings(settings)
                            ttsService?.updateRateAndPitch(settings.ttsRate, pitch)
                        },
                        onTtsSleepMinutes = { mins ->
                            ttsService?.setSleepTimerMinutes(mins)
                        },
                        onTtsStopAfterChapter = { stop ->
                            settings = settings.copy(ttsStopAfterChapter = stop)
                            prefsStore.saveSettings(settings)
                            ttsService?.setStopAfterChapter(stop)
                        },
                        onSelectTtsEngine = { enginePkg ->
                            val updated = settings.copy(
                                ttsEnginePackage = enginePkg,
                                ttsVoiceName = ""
                            )
                            settings = updated
                            prefsStore.saveSettings(updated)
                            ttsService?.setPreferredEngine(
                                enginePackage = enginePkg,
                                voiceName = "",
                                resumeIfPlaying = true
                            )
                        },
                        onSelectTtsVoice = { voiceName ->
                            val updated = settings.copy(ttsVoiceName = voiceName)
                            settings = updated
                            prefsStore.saveSettings(updated)
                            ttsService?.setPreferredEngine(
                                enginePackage = updated.ttsEnginePackage,
                                voiceName = voiceName,
                                resumeIfPlaying = true
                            )
                        },
                        onRefreshTtsEngines = {
                            ttsService?.refreshEnginesAndVoices()
                        },
                        onOpenSystemTtsSettings = {
                            openSystemTtsSettings()
                        }
                    )
                } else {
                    var lastHomeBackAt by remember { mutableLongStateOf(0L) }
                    BackHandler(enabled = openErrorMessage == null) {
                        val now = System.currentTimeMillis()
                        if (now - lastHomeBackAt <= 2000L) {
                            finish()
                        } else {
                            lastHomeBackAt = now
                            Toast.makeText(
                                this@MainActivity,
                                "再按一次退出素页阅览",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                    BookshelfScreen(
                        books = books,
                        currentTheme = settings.theme,
                        isGridView = settings.bookshelfGridView,
                        onToggleViewLayout = {
                            val updated = settings.copy(bookshelfGridView = !settings.bookshelfGridView)
                            settings = updated
                            prefsStore.saveSettings(updated)
                        },
                        onThemeChange = { mode ->
                            settings = settings.copy(theme = mode)
                            prefsStore.saveSettings(settings)
                        },
                        onImportClick = {
                            openFilesLauncher.launch(arrayOf("*/*"))
                        },
                        onBookClick = { book ->
                            scope.launch {
                                isLoadingDoc = true
                                val result = runCatching { DocumentParser.parse(this@MainActivity, book) }
                                isLoadingDoc = false
                                result.onSuccess { parsed ->
                                    parsedContent = parsed
                                    activeBook = book
                                }.onFailure { err ->
                                    openErrorMessage = err.message ?: "无法解析该文档，请确认文件是否完整或受 DRM 保护。"
                                }
                            }
                        },
                        onRenameBook = { book, newTitle, newAuthor ->
                            scope.launch {
                                database.bookDao().updateMetadata(book.id, newTitle, newAuthor)
                            }
                        },
                        onResetProgress = { book ->
                            scope.launch {
                                database.bookDao().resetProgress(book.id)
                            }
                        },
                        onDeleteBook = { book ->
                            scope.launch {
                                database.annotationDao().deleteForBook(book.id)
                                database.bookDao().deleteById(book.id)
                            }
                        }
                    )
                }

                val errMsg = openErrorMessage
                if (errMsg != null) {
                    AlertDialog(
                        onDismissRequest = { openErrorMessage = null },
                        title = { Text("打开文档失败") },
                        text = { Text(errMsg) },
                        confirmButton = {
                            Button(onClick = { openErrorMessage = null }) {
                                Text("确定")
                            }
                        }
                    )
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isReadingModeActive && isVolumeKeyTurnEnabled && event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    volumeKeyEvents.tryEmit(-1)
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    volumeKeyEvents.tryEmit(1)
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        lifecycleScope.launch { handleIncomingIntent(intent) }
    }

    private suspend fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri -> importUri(uri, persistPermission = false) }
        }
    }

    private suspend fun importUri(uri: Uri, persistPermission: Boolean) {
        if (persistPermission) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        var displayName = "未命名文档.txt"
        var size = 0L
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        val ext = displayName.substringAfterLast('.', "txt")
        val format = DocumentFormat.fromExtension(ext) ?: DocumentFormat.TXT
        val title = displayName.substringBeforeLast('.', displayName)
        val now = System.currentTimeMillis()
        database.bookDao().upsert(
            BookEntity(
                id = UUID.randomUUID().toString(),
                title = title,
                author = "本地导入文档",
                formatName = format.name,
                extension = ext,
                uriString = uri.toString(),
                fileSize = size,
                addedAt = now,
                lastReadAt = now
            )
        )
    }

    override fun onResume() {
        super.onResume()
        ttsService?.refreshEnginesAndVoices()
    }

    private fun openSystemTtsSettings() {
        val ttsSettingsIntent = Intent("com.android.settings.TTS_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            startActivity(ttsSettingsIntent)
            true
        }.getOrDefault(false)
        if (!opened) {
            val fallbackOpened = runCatching {
                startActivity(
                    Intent(Settings.ACTION_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
                true
            }.getOrDefault(false)
            if (!fallbackOpened) {
                Toast.makeText(
                    this,
                    "请前往系统设置中调整文字转语音输出引擎",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    override fun onDestroy() {
        if (serviceBound) {
            unbindService(connection)
            serviceBound = false
        }
        super.onDestroy()
    }
}
