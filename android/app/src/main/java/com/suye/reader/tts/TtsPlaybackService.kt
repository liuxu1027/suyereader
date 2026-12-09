package com.suye.reader.tts

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import com.suye.reader.MainActivity
import com.suye.reader.model.TtsEngineInfo
import com.suye.reader.model.TtsPlaybackState
import com.suye.reader.model.TtsVoiceInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale

data class TtsSentenceItem(
    val unitIndex: Int,
    val unitLabel: String,
    val text: String,
    val charOffsetInUnit: Int = 0
)

class TtsPlaybackService : Service(), TextToSpeech.OnInitListener {

    companion object {
        private const val CHANNEL_ID = "suye_tts_playback"
        private const val NOTIFICATION_ID = 1042

        const val ACTION_PLAY_PAUSE = "com.suye.reader.tts.PLAY_PAUSE"
        const val ACTION_PREV = "com.suye.reader.tts.PREV"
        const val ACTION_NEXT = "com.suye.reader.tts.NEXT"
        const val ACTION_STOP = "com.suye.reader.tts.STOP"

        fun splitChunksToSentences(chunks: List<Pair<String, String>>): List<TtsSentenceItem> {
            val result = mutableListOf<TtsSentenceItem>()
            chunks.forEachIndexed { unitIdx, (label, text) ->
                val cleaned = text.replace("\r\n", "\n").trim()
                if (cleaned.isEmpty()) return@forEachIndexed
                var cursor = 0
                val parts = cleaned.split(Regex("(?<=[。！？；.!?\\n])\\s*"))
                    .map { it.trim() }
                    .filter { it.length >= 2 }
                for (p in parts) {
                    val foundPartOffset = cleaned.indexOf(p, startIndex = cursor)
                    val partOffset = if (foundPartOffset >= 0) foundPartOffset else cursor
                    if (foundPartOffset >= 0) {
                        cursor = (foundPartOffset + p.length).coerceAtMost(cleaned.length)
                    }
                    if (p.length > 180) {
                        var subOffset = partOffset
                        p.chunked(160).forEach { sub ->
                            val trimmed = sub.trim()
                            if (trimmed.isNotEmpty()) {
                                result.add(
                                    TtsSentenceItem(
                                        unitIndex = unitIdx,
                                        unitLabel = label,
                                        text = trimmed,
                                        charOffsetInUnit = subOffset
                                    )
                                )
                            }
                            subOffset += sub.length
                        }
                    } else {
                        result.add(
                            TtsSentenceItem(
                                unitIndex = unitIdx,
                                unitLabel = label,
                                text = p,
                                charOffsetInUnit = partOffset
                            )
                        )
                    }
                }
            }
            return result
        }
    }

    inner class LocalBinder : Binder() {
        fun getService(): TtsPlaybackService = this@TtsPlaybackService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tts: TextToSpeech? = null
    @Volatile
    private var ttsReady = false
    @Volatile
    private var pendingSpeakAfterInit = false
    @Volatile
    private var utteranceSeq = 0L
    @Volatile
    private var activeUtteranceId = ""
    @Volatile
    private var preferredEnginePackage = ""
    @Volatile
    private var preferredVoiceName = ""
    @Volatile
    private var boundEnginePackage = ""
    @Volatile
    private var currentSystemDefaultEngine = ""
    @Volatile
    private var triedDefaultFallback = false
    private var mediaSession: MediaSession? = null
    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null
    private var sleepJob: Job? = null

    private var queue: List<TtsSentenceItem> = emptyList()

    private val _state = MutableStateFlow(TtsPlaybackState())
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        tts = createTtsInstance(preferredEnginePackage)

        mediaSession = MediaSession(this, "SuyeReaderTts").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = resumeOrPlay()
                override fun onPause() = pausePlayback()
                override fun onSkipToNext() = nextSentence()
                override fun onSkipToPrevious() = prevSentence()
                override fun onStop() = stopPlayback()
            })
            isActive = true
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> if (_state.value.isPlaying) pausePlayback() else resumeOrPlay()
            ACTION_PREV -> prevSentence()
            ACTION_NEXT -> nextSentence()
            ACTION_STOP -> stopPlayback()
        }
        return START_NOT_STICKY
    }

    private fun createTtsInstance(enginePkg: String): TextToSpeech {
        return if (enginePkg.isNotBlank()) {
            TextToSpeech(this, this, enginePkg)
        } else {
            TextToSpeech(this, this)
        }
    }

    private fun initTtsEngine(enginePkg: String = preferredEnginePackage) {
        ttsReady = false
        boundEnginePackage = enginePkg
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = createTtsInstance(enginePkg)
    }

    private fun applyPreferredVoiceOrLanguage(engineObj: TextToSpeech, voiceName: String) {
        if (voiceName.isNotBlank()) {
            val matched = runCatching {
                engineObj.voices?.firstOrNull { it.name == voiceName }
            }.getOrNull()
            if (matched != null) {
                val applied = runCatching { engineObj.setVoice(matched) }.getOrDefault(TextToSpeech.ERROR)
                if (applied == TextToSpeech.SUCCESS) {
                    return
                }
            }
        }
        val res = engineObj.setLanguage(Locale.SIMPLIFIED_CHINESE)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            val zhRes = engineObj.setLanguage(Locale.CHINESE)
            if (zhRes == TextToSpeech.LANG_MISSING_DATA || zhRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                engineObj.language = Locale.getDefault()
            }
        }
    }

    private fun syncEnginesAndVoicesState() {
        val engineObj = tts ?: return
        val sysDefault = runCatching { engineObj.defaultEngine.orEmpty() }.getOrDefault("")
        currentSystemDefaultEngine = sysDefault
        val engineList = runCatching { engineObj.engines.orEmpty() }.getOrDefault(emptyList())
        val mappedEngines = engineList.map { info ->
            TtsEngineInfo(
                packageName = info.name,
                label = info.label?.takeIf { it.isNotBlank() } ?: info.name,
                isSystemDefault = info.name == sysDefault
            )
        }.sortedWith(
            compareByDescending<TtsEngineInfo> { it.isSystemDefault }
                .thenBy { it.label.lowercase() }
        )

        val activePkg = preferredEnginePackage.ifBlank { sysDefault }
        val activeLabel = mappedEngines.firstOrNull { it.packageName == activePkg }?.label
            ?: activePkg.ifBlank { "系统默认引擎" }

        val voicesRaw = runCatching { engineObj.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val defaultLang = Locale.getDefault().language.lowercase()
        val mappedVoices = voicesRaw
            .distinctBy { it.name }
            .sortedWith(
                compareBy<android.speech.tts.Voice>(
                    { v ->
                        val lang = v.locale?.language?.lowercase().orEmpty()
                        when {
                            lang == "zh" -> 0
                            lang == defaultLang -> 1
                            lang == "en" -> 2
                            else -> 3
                        }
                    },
                    { it.isNetworkConnectionRequired },
                    { it.name.lowercase() }
                )
            )
            .take(80)
            .map { v ->
                val localeStr = v.locale?.let { loc ->
                    val disp = loc.getDisplayName(Locale.getDefault())
                    disp.ifBlank { loc.toLanguageTag() }
                }.orEmpty()
                TtsVoiceInfo(
                    name = v.name,
                    localeLabel = localeStr,
                    isNetworkRequired = v.isNetworkConnectionRequired
                )
            }

        _state.value = _state.value.copy(
            availableEngines = mappedEngines,
            selectedEnginePackage = preferredEnginePackage,
            activeEnginePackage = activePkg,
            activeEngineLabel = activeLabel,
            availableVoices = mappedVoices,
            selectedVoiceName = preferredVoiceName
        )
    }

    fun setPreferredEngine(
        enginePackage: String,
        voiceName: String,
        resumeIfPlaying: Boolean = true
    ) {
        val engineChanged = preferredEnginePackage != enginePackage
        val voiceChanged = preferredVoiceName != voiceName
        preferredEnginePackage = enginePackage
        preferredVoiceName = voiceName

        if (engineChanged || tts == null) {
            triedDefaultFallback = false
            _state.value = _state.value.copy(
                selectedEnginePackage = enginePackage,
                selectedVoiceName = voiceName
            )
            val wasPlaying = resumeIfPlaying && _state.value.isPlaying
            if (wasPlaying) {
                activeUtteranceId = ""
                pendingSpeakAfterInit = true
            }
            initTtsEngine(enginePackage)
            return
        }

        if (voiceChanged) {
            _state.value = _state.value.copy(selectedVoiceName = voiceName)
            if (ttsReady) {
                tts?.let { applyPreferredVoiceOrLanguage(it, voiceName) }
                if (resumeIfPlaying && _state.value.isPlaying) {
                    speakAt(_state.value.currentSentenceIndex)
                }
            }
        } else if (ttsReady) {
            syncEnginesAndVoicesState()
        }
    }

    fun refreshEnginesAndVoices() {
        val engineObj = tts ?: run {
            initTtsEngine(preferredEnginePackage)
            return
        }
        val latestSysDefault = runCatching { engineObj.defaultEngine.orEmpty() }.getOrDefault("")
        if (preferredEnginePackage.isBlank() &&
            latestSysDefault.isNotBlank() &&
            currentSystemDefaultEngine.isNotBlank() &&
            latestSysDefault != currentSystemDefaultEngine
        ) {
            val wasPlaying = _state.value.isPlaying
            if (wasPlaying) {
                activeUtteranceId = ""
                pendingSpeakAfterInit = true
            }
            initTtsEngine("")
        } else if (ttsReady) {
            syncEnginesAndVoicesState()
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            triedDefaultFallback = false
            val engineObj = tts
            if (engineObj != null) {
                applyPreferredVoiceOrLanguage(engineObj, preferredVoiceName)
                engineObj.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    serviceScope.launch {
                        if (!_state.value.isPlaying || utteranceId != activeUtteranceId) return@launch
                        val curIdx = _state.value.currentSentenceIndex
                        val nextIdx = curIdx + 1
                        if (nextIdx >= queue.size) {
                            pausePlayback()
                            return@launch
                        }
                        val curItem = queue.getOrNull(curIdx)
                        val nextItem = queue.getOrNull(nextIdx)
                        if (_state.value.stopAfterChapter && curItem != null && nextItem != null &&
                            curItem.unitIndex != nextItem.unitIndex
                        ) {
                            activeUtteranceId = ""
                            _state.value = _state.value.copy(
                                isPlaying = false,
                                currentSentenceIndex = nextIdx,
                                currentUnitIndex = nextItem.unitIndex,
                                currentUnitLabel = nextItem.unitLabel,
                                currentSentenceText = nextItem.text,
                                currentSentenceCharOffset = nextItem.charOffsetInUnit
                            )
                            abandonAudioFocus()
                            updateMediaSessionAndNotification()
                            return@launch
                        }
                        speakAt(nextIdx)
                    }
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    if (interrupted) return
                    serviceScope.launch {
                        if (utteranceId == activeUtteranceId && _state.value.isPlaying) {
                            pausePlayback()
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    serviceScope.launch {
                        if (utteranceId == activeUtteranceId && _state.value.isPlaying) {
                            pausePlayback()
                        }
                    }
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    serviceScope.launch {
                        if (utteranceId == activeUtteranceId && _state.value.isPlaying) {
                            pausePlayback()
                        }
                    }
                }
                })
            }
            ttsReady = true
            syncEnginesAndVoicesState()
            if ((pendingSpeakAfterInit || _state.value.isPlaying) && queue.isNotEmpty()) {
                pendingPlayOnReadyDispatch()
            }
        } else {
            if (boundEnginePackage.isNotBlank() && !triedDefaultFallback) {
                triedDefaultFallback = true
                preferredEnginePackage = ""
                preferredVoiceName = ""
                _state.value = _state.value.copy(
                    selectedEnginePackage = "",
                    selectedVoiceName = ""
                )
                initTtsEngine("")
            } else {
                syncEnginesAndVoicesState()
            }
        }
    }

    private fun pendingPlayOnReadyDispatch() {
        pendingSpeakAfterInit = false
        serviceScope.launch {
            if (_state.value.isPlaying && queue.isNotEmpty()) {
                speakAt(_state.value.currentSentenceIndex)
            }
        }
    }

    private fun resolveStartIndex(
        items: List<TtsSentenceItem>,
        startUnitIndex: Int,
        anchorText: String?,
        anchorCharHint: Int
    ): Int {
        if (items.isEmpty()) return 0

        val unitIndices = items.withIndex().filter { it.value.unitIndex == startUnitIndex }
        if (unitIndices.isNotEmpty()) {
            val cleanAnchor = anchorText?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            if (cleanAnchor.length >= 2) {
                val firstSentence = cleanAnchor
                    .split(Regex("(?<=[。！？；.!?\\n])\\s*"))
                    .firstOrNull { it.trim().length >= 2 }
                    ?.trim()
                    ?: cleanAnchor
                val probeLong = firstSentence.take(24)
                val probeShort = firstSentence.take(12)

                val matchedIndices = unitIndices.filter { (_, item) ->
                    val normItem = item.text.replace(Regex("\\s+"), " ")
                    normItem.contains(probeLong, ignoreCase = true) ||
                        normItem.contains(probeShort, ignoreCase = true) ||
                        (normItem.length >= 4 && firstSentence.contains(normItem.take(16), ignoreCase = true))
                }
                if (matchedIndices.isNotEmpty()) {
                    return if (anchorCharHint >= 0) {
                        matchedIndices.minByOrNull { kotlin.math.abs(it.value.charOffsetInUnit - anchorCharHint) }?.index
                            ?: matchedIndices.first().index
                    } else {
                        matchedIndices.first().index
                    }
                }
            }
            if (anchorCharHint > 0) {
                val byOffset = unitIndices.firstOrNull { it.value.charOffsetInUnit >= anchorCharHint }
                if (byOffset != null) return byOffset.index
            }
            return unitIndices.first().index
        }

        return items.indexOfFirst { it.unitIndex >= startUnitIndex }.coerceAtLeast(0)
    }

    fun loadBookQueue(
        bookId: String,
        bookTitle: String,
        items: List<TtsSentenceItem>,
        startUnitIndex: Int,
        anchorText: String? = null,
        anchorCharHint: Int = -1,
        autoPlay: Boolean = true,
        rate: Float,
        pitch: Float,
        stopAfterChapter: Boolean
    ) {
        queue = items
        val startIdx = resolveStartIndex(items, startUnitIndex, anchorText, anchorCharHint)
        val first = items.getOrNull(startIdx)
        _state.value = _state.value.copy(
            isPlaying = false,
            bookId = bookId,
            bookTitle = bookTitle,
            currentSentenceIndex = startIdx,
            totalSentences = items.size,
            currentUnitIndex = first?.unitIndex ?: 0,
            currentUnitLabel = first?.unitLabel ?: "",
            currentSentenceText = first?.text ?: "",
            currentSentenceCharOffset = first?.charOffsetInUnit ?: 0,
            speechRate = rate,
            pitch = pitch,
            stopAfterChapter = stopAfterChapter
        )
        if (autoPlay && items.isNotEmpty()) {
            resumeOrPlay()
        }
    }

    fun resumeOrPlay() {
        if (queue.isEmpty()) return
        if (requestAudioFocus()) {
            val safeIdx = _state.value.currentSentenceIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
            speakAt(safeIdx)
        }
    }

    fun speakAt(index: Int) {
        val item = queue.getOrNull(index) ?: return
        val utteranceId = "suye_${++utteranceSeq}_$index"
        activeUtteranceId = utteranceId
        _state.value = _state.value.copy(
            isPlaying = true,
            currentSentenceIndex = index,
            currentUnitIndex = item.unitIndex,
            currentUnitLabel = item.unitLabel,
            currentSentenceText = item.text,
            currentSentenceCharOffset = item.charOffsetInUnit
        )
        if (ttsReady && tts != null) {
            tts?.setSpeechRate(_state.value.speechRate.coerceIn(0.5f, 2.2f))
            tts?.setPitch(_state.value.pitch.coerceIn(0.6f, 1.5f))
            val params = Bundle().apply {
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
            }
            val result = tts?.speak(item.text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
            if (result != TextToSpeech.SUCCESS) {
                pendingSpeakAfterInit = true
                initTtsEngine()
            }
        } else {
            pendingSpeakAfterInit = true
            if (tts == null) {
                initTtsEngine()
            }
        }
        startAsForeground()
        updateMediaSessionAndNotification()
    }

    fun pausePlayback() {
        activeUtteranceId = ""
        pendingSpeakAfterInit = false
        tts?.stop()
        abandonAudioFocus()
        _state.value = _state.value.copy(isPlaying = false)
        updateMediaSessionAndNotification()
        stopForeground(STOP_FOREGROUND_DETACH)
    }

    fun stopPlayback() {
        activeUtteranceId = ""
        pendingSpeakAfterInit = false
        sleepJob?.cancel()
        tts?.stop()
        abandonAudioFocus()
        _state.value = _state.value.copy(isPlaying = false, sleepRemainingSeconds = 0)
        updateMediaSessionAndNotification()
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    fun nextSentence() {
        val next = (_state.value.currentSentenceIndex + 1).coerceAtMost((queue.size - 1).coerceAtLeast(0))
        if (_state.value.isPlaying) speakAt(next) else previewIndex(next)
    }

    fun prevSentence() {
        val prev = (_state.value.currentSentenceIndex - 1).coerceAtLeast(0)
        if (_state.value.isPlaying) speakAt(prev) else previewIndex(prev)
    }

    private fun previewIndex(index: Int) {
        val item = queue.getOrNull(index) ?: return
        _state.value = _state.value.copy(
            currentSentenceIndex = index,
            currentUnitIndex = item.unitIndex,
            currentUnitLabel = item.unitLabel,
            currentSentenceText = item.text,
            currentSentenceCharOffset = item.charOffsetInUnit
        )
        updateMediaSessionAndNotification()
    }

    fun updateRateAndPitch(rate: Float, pitch: Float) {
        _state.value = _state.value.copy(speechRate = rate, pitch = pitch)
        if (_state.value.isPlaying) {
            speakAt(_state.value.currentSentenceIndex)
        }
    }

    fun setStopAfterChapter(enabled: Boolean) {
        _state.value = _state.value.copy(stopAfterChapter = enabled)
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _state.value = _state.value.copy(sleepRemainingSeconds = 0)
            return
        }
        sleepJob = serviceScope.launch {
            var remaining = minutes * 60
            while (remaining > 0) {
                _state.value = _state.value.copy(sleepRemainingSeconds = remaining)
                delay(1000L)
                remaining--
            }
            pausePlayback()
            _state.value = _state.value.copy(sleepRemainingSeconds = 0)
        }
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        focusRequest?.let { oldReq ->
            runCatching { am.abandonAudioFocusRequest(oldReq) }
        }
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAcceptsDelayedFocusGain(true)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS ||
                    change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    pausePlayback()
                }
            }
            .build()
        focusRequest = req
        val res = am.requestAudioFocus(req)
        return res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ||
            res == AudioManager.AUDIOFOCUS_REQUEST_DELAYED
    }

    private fun abandonAudioFocus() {
        focusRequest?.let { req ->
            runCatching { audioManager?.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }

    private fun startAsForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateMediaSessionAndNotification() {
        val st = _state.value
        val playbackState = PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PLAY or
                    PlaybackState.ACTION_PAUSE or
                    PlaybackState.ACTION_SKIP_TO_NEXT or
                    PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackState.ACTION_STOP
            )
            .setState(
                if (st.isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                st.currentSentenceIndex.toLong(),
                st.speechRate
            )
            .build()
        mediaSession?.setPlaybackState(playbackState)
        mediaSession?.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, st.bookTitle)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, st.currentUnitLabel)
                .build()
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val st = _state.value
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        fun actionPendingIntent(action: String, code: Int): PendingIntent {
            val intent = Intent(this, TtsPlaybackService::class.java).apply { this.action = action }
            return PendingIntent.getService(
                this,
                code,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(st.bookTitle.ifEmpty { "素页阅览听书" })
            .setContentText(st.currentSentenceText.ifEmpty { st.currentUnitLabel })
            .setContentIntent(openIntent)
            .setOngoing(st.isPlaying)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                android.R.drawable.ic_media_previous,
                "上一句",
                actionPendingIntent(ACTION_PREV, 1)
            )
            .addAction(
                if (st.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (st.isPlaying) "暂停" else "朗读",
                actionPendingIntent(ACTION_PLAY_PAUSE, 2)
            )
            .addAction(
                android.R.drawable.ic_media_next,
                "下一句",
                actionPendingIntent(ACTION_NEXT, 3)
            )
            .build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "听书语音朗读",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "后台及锁屏听书播放控制"
        }
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        sleepJob?.cancel()
        tts?.stop()
        tts?.shutdown()
        mediaSession?.release()
        abandonAudioFocus()
        serviceScope.cancel()
        super.onDestroy()
    }
}
