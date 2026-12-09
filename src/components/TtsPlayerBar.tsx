import { Pause, Play, SkipBack, SkipForward, Timer, X } from 'lucide-react';
import type { TtsSentence, WebTtsVoiceOption } from '../lib/ttsEngine';

interface TtsPlayerBarProps {
  isPlaying: boolean;
  isSupported: boolean;
  currentSentence?: TtsSentence;
  currentIndex: number;
  totalSentences: number;
  rate: number;
  pitch: number;
  sleepRemainingSeconds: number;
  sleepMinutes: number;
  stopAfterChapter: boolean;
  voices: WebTtsVoiceOption[];
  selectedVoiceURI: string;
  onTogglePlay: () => void;
  onPrevSentence: () => void;
  onNextSentence: () => void;
  onRateChange: (rate: number) => void;
  onPitchChange: (pitch: number) => void;
  onVoiceChange: (voiceURI: string) => void;
  onSleepMinutesChange: (minutes: number) => void;
  onToggleStopAfterChapter: () => void;
  onClose: () => void;
}

function formatSeconds(sec: number): string {
  const m = Math.floor(sec / 60);
  const s = sec % 60;
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
}

export function TtsPlayerBar({
  isPlaying,
  isSupported,
  currentSentence,
  currentIndex,
  totalSentences,
  rate,
  pitch,
  sleepRemainingSeconds,
  sleepMinutes,
  stopAfterChapter,
  voices,
  selectedVoiceURI,
  onTogglePlay,
  onPrevSentence,
  onNextSentence,
  onRateChange,
  onPitchChange,
  onVoiceChange,
  onSleepMinutesChange,
  onToggleStopAfterChapter,
  onClose,
}: TtsPlayerBarProps) {
  const rates = [0.75, 1.0, 1.25, 1.5, 1.75, 2.0];
  const sleepOptions = [0, 15, 30, 45, 60];

  return (
    <div
      role="region"
      aria-label="语音朗读控制栏"
      className="fixed bottom-3 left-1/2 -translate-x-1/2 z-40 w-[calc(100%-1.5rem)] max-w-3xl rounded-2xl border border-[var(--paper-border)] bg-[var(--paper-elevated)]/95 backdrop-blur-md shadow-lg px-4 py-3"
    >
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0 flex-1">
          <div className="flex items-center gap-2 text-xs text-[var(--paper-muted)] tabular-nums">
            <span className="font-medium text-[var(--paper-ink)]">
              {currentSentence?.unitLabel || '语音朗读'}
            </span>
            <span aria-hidden="true">·</span>
            <span>
              第 {totalSentences > 0 ? currentIndex + 1 : 0} / {totalSentences} 句
            </span>
            {sleepRemainingSeconds > 0 && (
              <>
                <span aria-hidden="true">·</span>
                <span className="text-[var(--paper-accent)]">
                  定时 {formatSeconds(sleepRemainingSeconds)}
                </span>
              </>
            )}
          </div>
          <p className="mt-1 text-sm text-[var(--paper-ink)] line-clamp-1">
            {!isSupported
              ? '当前浏览器环境不支持 Web Speech 合成接口，原生 Android 版将使用系统 TextToSpeech 服务朗读。'
              : currentSentence?.text || '点击播放开始按句朗读当前文档'}
          </p>
        </div>

        <button
          type="button"
          onClick={onClose}
          className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg text-[var(--paper-muted)] hover:bg-[var(--paper-surface)] hover:text-[var(--paper-ink)] transition-colors shrink-0"
          aria-label="关闭听书栏"
        >
          <X className="w-4 h-4" />
        </button>
      </div>

      <div className="mt-2.5 pt-2.5 border-t border-[var(--paper-border)] flex flex-wrap items-center justify-between gap-3">
        {/* Playback Controls */}
        <div className="flex items-center gap-1.5">
          <button
            type="button"
            onClick={onPrevSentence}
            disabled={currentIndex <= 0}
            className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl border border-[var(--paper-border)] bg-[var(--paper-surface)] text-[var(--paper-ink)] disabled:opacity-35 hover:border-[var(--paper-accent)] transition-colors"
            aria-label="上一句"
          >
            <SkipBack className="w-4 h-4" />
          </button>
          <button
            type="button"
            onClick={onTogglePlay}
            disabled={totalSentences === 0}
            className="min-h-[44px] px-4 rounded-xl bg-[var(--paper-accent)] text-[var(--paper-accent-ink)] font-medium text-xs flex items-center gap-1.5 hover:opacity-90 disabled:opacity-40 transition-opacity whitespace-nowrap shrink-0"
          >
            {isPlaying ? <Pause className="w-4 h-4" /> : <Play className="w-4 h-4" />}
            {isPlaying ? '暂停' : '朗读'}
          </button>
          <button
            type="button"
            onClick={onNextSentence}
            disabled={currentIndex >= totalSentences - 1}
            className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl border border-[var(--paper-border)] bg-[var(--paper-surface)] text-[var(--paper-ink)] disabled:opacity-35 hover:border-[var(--paper-accent)] transition-colors"
            aria-label="下一句"
          >
            <SkipForward className="w-4 h-4" />
          </button>
        </div>

        {/* Voice, Speed, Pitch & Sleep Timer */}
        <div className="flex flex-wrap items-center gap-2 text-xs">
          {isSupported && (
            <label className="flex items-center gap-1.5 text-[var(--paper-muted)]">
              <span className="whitespace-nowrap">音色</span>
              <select
                value={selectedVoiceURI}
                onChange={(e) => onVoiceChange(e.target.value)}
                className="min-h-[38px] max-w-[168px] px-2 rounded-lg border border-[var(--paper-border)] bg-[var(--paper-bg)] text-[var(--paper-ink)] truncate focus:outline-none focus:border-[var(--paper-accent)]"
                aria-label="选择朗读音色"
              >
                <option value="">自动匹配（跟随语言）</option>
                {voices.map((v) => (
                  <option key={v.voiceURI} value={v.voiceURI}>
                    {v.name}
                    {v.lang ? ` (${v.lang})` : ''}
                  </option>
                ))}
              </select>
            </label>
          )}

          <label className="flex items-center gap-1.5 text-[var(--paper-muted)]">
            <span className="whitespace-nowrap">语速</span>
            <select
              value={rate}
              onChange={(e) => onRateChange(Number(e.target.value))}
              className="min-h-[38px] px-2 rounded-lg border border-[var(--paper-border)] bg-[var(--paper-bg)] text-[var(--paper-ink)] tabular-nums focus:outline-none focus:border-[var(--paper-accent)]"
            >
              {rates.map((r) => (
                <option key={r} value={r}>
                  {r.toFixed(2).replace(/\.00$/, '.0')}x
                </option>
              ))}
            </select>
          </label>

          <label className="hidden sm:flex items-center gap-1.5 text-[var(--paper-muted)]">
            <span className="whitespace-nowrap">音调</span>
            <input
              type="range"
              min="0.7"
              max="1.4"
              step="0.1"
              value={pitch}
              onChange={(e) => onPitchChange(Number(e.target.value))}
              className="w-16 accent-[var(--paper-accent)]"
              aria-label="音调调节"
            />
          </label>

          <label className="flex items-center gap-1 text-[var(--paper-muted)]">
            <Timer className="w-3.5 h-3.5 shrink-0" />
            <select
              value={sleepMinutes}
              onChange={(e) => onSleepMinutesChange(Number(e.target.value))}
              className="min-h-[38px] px-2 rounded-lg border border-[var(--paper-border)] bg-[var(--paper-bg)] text-[var(--paper-ink)] tabular-nums focus:outline-none focus:border-[var(--paper-accent)]"
              aria-label="定时停止"
            >
              {sleepOptions.map((m) => (
                <option key={m} value={m}>
                  {m === 0 ? '不定时' : `${m} 分钟后停`}
                </option>
              ))}
            </select>
          </label>

          <button
            type="button"
            onClick={onToggleStopAfterChapter}
            className={`min-h-[38px] px-2.5 rounded-lg border text-xs transition-colors whitespace-nowrap shrink-0 ${
              stopAfterChapter
                ? 'border-[var(--paper-accent)] bg-[var(--paper-accent-soft)] text-[var(--paper-accent)] font-medium'
                : 'border-[var(--paper-border)] bg-[var(--paper-bg)] text-[var(--paper-muted)]'
            }`}
          >
            播完本节停
          </button>
        </div>
      </div>
    </div>
  );
}
