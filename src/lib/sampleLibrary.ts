import type { BookRecord, ParsedDocument } from '../types/reader';

export const SAMPLE_BOOKS: BookRecord[] = [
  {
    id: 'sample-architecture-light',
    title: '建筑与光的诗学：纸本建筑随笔集',
    author: '林微之 著',
    format: 'markdown',
    extension: 'md',
    fileSize: 18420,
    addedAt: Date.now() - 86400000 * 5,
    lastReadAt: Date.now() - 3600000 * 2,
    progress: 34,
    currentUnitIndex: 0,
    scrollRatio: 0.34,
    totalUnits: 1,
    coverUrl: '/src/assets/images/cover_paper_architecture_1796648241040.jpg',
    isSample: true,
    sampleKey: 'architecture-md',
  },
  {
    id: 'sample-botanical-txt',
    title: '银杏手札：四时草木读本',
    author: '沈清秋 辑',
    format: 'txt',
    extension: 'txt',
    fileSize: 12650,
    addedAt: Date.now() - 86400000 * 4,
    lastReadAt: Date.now() - 3600000 * 8,
    progress: 12,
    currentUnitIndex: 0,
    scrollRatio: 0.12,
    totalUnits: 4,
    coverUrl: '/src/assets/images/cover_botanical_notes_1796648241576.jpg',
    isSample: true,
    sampleKey: 'botanical-txt',
  },
  {
    id: 'sample-tea-comic',
    title: '山雾茶亭 · 绘本短篇集',
    author: '素页画室',
    format: 'cbz',
    extension: 'cbz',
    fileSize: 2458000,
    addedAt: Date.now() - 86400000 * 3,
    lastReadAt: Date.now() - 3600000 * 24,
    progress: 50,
    currentUnitIndex: 0,
    scrollRatio: 0,
    totalUnits: 2,
    coverUrl: '/src/assets/images/comic_tea_pavilion_1796648242590.jpg',
    isSample: true,
    sampleKey: 'tea-comic',
  },
  {
    id: 'sample-publishing-csv',
    title: '2026 年度馆藏与电子出版统计表',
    author: '文献整理处',
    format: 'csv',
    extension: 'csv',
    fileSize: 4280,
    addedAt: Date.now() - 86400000 * 2,
    lastReadAt: Date.now() - 3600000 * 48,
    progress: 100,
    currentUnitIndex: 0,
    scrollRatio: 0,
    totalUnits: 1,
    isSample: true,
    sampleKey: 'publishing-csv',
  },
  {
    id: 'sample-android-tts-kt',
    title: 'TtsPlaybackService.kt · 原生听书服务核心源码',
    author: 'Android 工程模块',
    format: 'code',
    extension: 'kt',
    fileSize: 6120,
    addedAt: Date.now() - 86400000,
    lastReadAt: Date.now() - 3600000 * 72,
    progress: 0,
    currentUnitIndex: 0,
    scrollRatio: 0,
    totalUnits: 1,
    isSample: true,
    sampleKey: 'android-kt',
  },
  {
    id: 'sample-manifest-json',
    title: 'library_schema_config.json · 书库格式映射清单',
    author: '系统格式字典',
    format: 'json',
    extension: 'json',
    fileSize: 3890,
    addedAt: Date.now() - 43200000,
    lastReadAt: Date.now() - 43200000,
    progress: 0,
    currentUnitIndex: 0,
    scrollRatio: 0,
    totalUnits: 1,
    isSample: true,
    sampleKey: 'manifest-json',
  },
];

export const SAMPLE_CONTENTS: Record<string, { raw: string; title: string }> = {
  'architecture-md': {
    title: '建筑与光的诗学：纸本建筑随笔集',
    raw: `# 建筑与光的诗学：纸本建筑随笔集

> “光不是照亮物体的附属物，而是勾勒体量边界、赋予空间以时间维度的无形材料。”

## 一、 黎明中的拱券与阴影

当我们步入一座由暖色石灰岩砌筑的回廊，清晨第一缕斜射光掠过券顶的倒角，地面上便浮现出与建筑本身同样严密的几何秩序。真正的阅读空间亦复如是：空白页边距并非浪费，而是让目光得以喘息的庭院。

在长篇阅读中，过满的版心与刺眼的纯白屏幕会迅速消耗视觉注意力。将纸张底色调整为接近手工竹纸或旧书宣纸的微暖色调，并把每行字数控制在三十至三十八个汉字之间，眼球在换行时的定位误差便会显著降低。

### 空间比例与版面节奏对照

| 空间要素 | 建筑中的对应物 | 数字排版参考值 |
| :--- | :--- | :--- |
| 阅读列宽 | 廊柱开间 | 640px – 720px |
| 行高间距 | 层高与檐口挑深 | 1.75 – 1.85 倍字号 |
| 段落留白 | 院落过厅 | 1.05em 垂直间距 |
| 边注栏位 | 走廊侧壁壁龛 | 右侧独立批注区 |

## 二、 材质的触感与阅读的耐力

手工纸张表面细微的纤维起伏，使光线产生柔和的漫反射。在现代高分屏上模拟这种温润质感，核心在于抑制纯黑（#000000）与纯白（#FFFFFF）之间的生硬对撞，改用深炭墨色配以微暖米白纸底，在护眼羊皮纸模式与深邃夜读模式之间建立平稳过渡。

## 三、 听觉维度的延展：当文字化为声音

阅读并不局限于视觉。在通勤途中、夜深闭目养神之时，借助语音合成（TTS）引擎将书页逐句朗读出来，眼睛得以从屏幕中解放，思绪却依然顺着作者的句读流淌。优秀的听书系统应当尊重章节边界，提供自然的语速调整、清晰的锁屏控制与贴心的定时关闭功能。
`,
  },
  'botanical-txt': {
    title: '银杏手札：四时草木读本',
    raw: `第一章 春霖与新芽

清明过后，连日细雨润透了庭前青石。老银杏树的枝梢悄然抽出淡黄绿色的小叶，折扇般的轮廓在微风里轻轻舒展。古人称银杏为公孙树，意在言其生长之缓、寿命之长，祖父植树，孙辈方得见其成荫。

翻开旧藏的植物图谱，细密的钢笔排线勾勒出叶脉的分叉。草木不言，却把四季的寒暑晴雨都写进了年轮与叶缘之中。

第二章 盛夏竹影

入伏之后，日影正午时分几乎垂直落下。唯有院角几竿修竹，在墙垣上投出参差摇曳的墨戏。午后最宜在羊皮纸色底的书卷前静坐半晌，泡一盏清茶，听窗外蝉鸣一阵紧似一阵。

阅读长篇散文或古典笔记时，最忌界面花哨繁琐。唯有素净的纸面、恰当的字距与随时可记下的批注，方能让人沉入字里行间。

第三章 秋霜染金

十月下旬，北风微凉，银杏叶自边缘开始转作澄明金黄。一场夜雨之后，石阶上铺满完整的扇形落叶，踩上去并无声响，只余淡淡的草木清气。

此刻若开启语音朗读，设定三十分钟后自动停止，合上眼细听文字在空气里缓缓展开，倒也别有一番静气。

第四章 冬夜炉火

大雪节气一过，枝桠尽数疏朗，只余遒劲的轮廓立在暮色天光之下。案头切换至深邃夜读主题，暖灰色的文字安静浮现于炭黑纸面之上，伴随一盏微黄台灯，恰好读完今年最后几卷闲书。`,
  },
  'publishing-csv': {
    title: '2026 年度馆藏与电子出版统计表',
    raw: `编号,书目名称,格式分类,体积(KB),章节/页数,当前进度,所属专题
CAT-01,建筑与光的诗学,Markdown,18.4,3 节,34%,空间与排版
CAT-02,银杏手札,TXT 纯文本,12.6,4 章,12%,古典随笔
CAT-03,山雾茶亭绘本集,CBZ 漫画包,2458.0,24 页,50%,水墨图像
CAT-04,近代字体排印史论,EPUB 电子书,1840.2,14 章,78%,出版史料
CAT-05,数字文献保存规范,PDF 版式文档,6420.5,86 页,45%,工程标准
CAT-06,季度发行明细核算,XLSX 电子表格,312.8,4 工作表,100%,办公报表
CAT-07,安卓语音播报核心,Kotlin 源码,6.1,1 文件,0%,移动工程`,
  },
  'android-kt': {
    title: 'TtsPlaybackService.kt · 原生听书服务核心源码',
    raw: `package com.suye.reader.tts

import android.app.Notification
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale

data class TtsUiState(
    val isPlaying: Boolean = false,
    val currentSentenceIndex: Int = 0,
    val totalSentences: Int = 0,
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val sleepRemainingSeconds: Int = 0,
    val bookTitle: String = ""
)

class TtsPlaybackService : MediaSessionService(), TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main)
    private var sleepTimerJob: Job? = null
    private var sentences: List<String> = emptyList()

    private val _uiState = MutableStateFlow(TtsUiState())
    val uiState: StateFlow<TtsUiState> = _uiState

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale.SIMPLIFIED_CHINESE
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    val nextIndex = _uiState.value.currentSentenceIndex + 1
                    if (nextIndex < sentences.size) {
                        speakAt(nextIndex)
                    } else {
                        _uiState.value = _uiState.value.copy(isPlaying = false)
                    }
                }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {}
            })
        }
    }

    fun speakAt(index: Int) {
        val text = sentences.getOrNull(index) ?: return
        _uiState.value = _uiState.value.copy(isPlaying = true, currentSentenceIndex = index)
        tts?.setSpeechRate(_uiState.value.speechRate)
        tts?.setPitch(_uiState.value.pitch)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), "utterance_\$index")
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _uiState.value = _uiState.value.copy(sleepRemainingSeconds = 0)
            return
        }
        sleepTimerJob = serviceScope.launch {
            var remaining = minutes * 60
            while (remaining > 0) {
                _uiState.value = _uiState.value.copy(sleepRemainingSeconds = remaining)
                delay(1000L)
                remaining--
            }
            tts?.stop()
            _uiState.value = _uiState.value.copy(isPlaying = false, sleepRemainingSeconds = 0)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        sleepTimerJob?.cancel()
        tts?.stop()
        tts?.shutdown()
        mediaSession?.release()
        super.onDestroy()
    }
}`,
  },
  'manifest-json': {
    title: 'library_schema_config.json · 书库格式映射清单',
    raw: JSON.stringify(
      {
        application: '素页阅览 (Suye Reader)',
        storageEngine: 'Local-First (IndexedDB / Android Room)',
        supportedFormats: {
          ebooksAndLayout: ['pdf', 'epub'],
          officeDocuments: ['docx', 'xlsx', 'xls', 'csv', 'tsv'],
          comicsAndImages: ['cbz', 'png', 'jpg', 'jpeg', 'webp', 'gif', 'svg'],
          markupAndProse: ['md', 'markdown', 'txt', 'html', 'htm'],
          structuredAndCode: ['json', 'xml', 'yaml', 'yml', 'kt', 'java', 'ts', 'tsx', 'js', 'py', 'rs', 'go', 'sql', 'css', 'sh', 'log'],
        },
        themes: [
          { id: 'day', label: '日间纸白', canvas: '#FBF9F5', ink: '#1C1917' },
          { id: 'sepia', label: '护眼羊皮纸', canvas: '#F4ECD8', ink: '#3D2F20' },
          { id: 'night', label: '深邃夜间', canvas: '#161513', ink: '#E6E1D6' },
        ],
        ttsCapabilities: {
          androidEngine: 'android.speech.tts.TextToSpeech + Media3 MediaSessionService',
          webPreviewEngine: 'window.speechSynthesis (Web Speech API)',
          rates: [0.75, 1.0, 1.25, 1.5, 1.75, 2.0],
          sleepTimersMinutes: [0, 15, 30, 45, 60],
        },
      },
      null,
      2
    ),
  },
};

export function getSampleComicDocument(): ParsedDocument {
  return {
    format: 'cbz',
    title: '山雾茶亭 · 绘本短篇集',
    author: '素页画室',
    outline: [
      { id: 'comic-p1', title: '第 1 页 · 晨雾茶亭', level: 1, unitIndex: 0 },
      { id: 'comic-p2', title: '第 2 页 · 雨巷书坊', level: 1, unitIndex: 1 },
    ],
    plainTextChunks: [
      {
        unitIndex: 0,
        label: '第 1 页',
        text: '山雾茶亭 · 绘本短篇集。第一页，清晨薄雾中的山间茶亭与暖黄灯火。',
      },
      {
        unitIndex: 1,
        label: '第 2 页',
        text: '第二页，细雨中的石板书店街巷与橱窗暖光。',
      },
    ],
    comicPages: [
      {
        name: '01_晨雾茶亭.jpg',
        url: '/src/assets/images/comic_tea_pavilion_1796648242590.jpg',
      },
      {
        name: '02_雨巷书坊.jpg',
        url: '/src/assets/images/comic_rainy_alley_1796648242523.jpg',
      },
    ],
  };
}
