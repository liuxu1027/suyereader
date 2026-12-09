export interface TtsSentence {
  index: number;
  unitIndex: number;
  unitLabel: string;
  text: string;
  charOffsetInUnit: number;
}

export function splitTextToSentences(
  chunks: { unitIndex: number; label: string; text: string }[]
): TtsSentence[] {
  const result: TtsSentence[] = [];
  let idx = 0;

  for (const chunk of chunks) {
    const cleaned = chunk.text.replace(/\r\n/g, '\n').trim();
    if (!cleaned) continue;
    let cursor = 0;
    const rawParts = cleaned
      .split(/(?<=[。！？；.!?\n])\s*/)
      .map((s) => s.trim())
      .filter((s) => s.length >= 2);

    for (const part of rawParts) {
      const foundOffset = cleaned.indexOf(part, cursor);
      const partOffset = foundOffset >= 0 ? foundOffset : cursor;
      if (foundOffset >= 0) {
        cursor = Math.min(cleaned.length, foundOffset + part.length);
      }
      // Split overly long paragraphs for responsive speech synthesis & sentence stepping
      if (part.length > 180) {
        const subParts = part.match(/.{1,160}(?:[，,;；]|$)/g) || [part];
        let subOffset = partOffset;
        for (const sub of subParts) {
          const trimmed = sub.trim();
          if (trimmed) {
            result.push({
              index: idx++,
              unitIndex: chunk.unitIndex,
              unitLabel: chunk.label,
              text: trimmed,
              charOffsetInUnit: subOffset,
            });
          }
          subOffset += sub.length;
        }
      } else {
        result.push({
          index: idx++,
          unitIndex: chunk.unitIndex,
          unitLabel: chunk.label,
          text: part,
          charOffsetInUnit: partOffset,
        });
      }
    }
  }

  return result;
}

export function isWebTtsSupported(): boolean {
  return typeof window !== 'undefined' && 'speechSynthesis' in window;
}

let activeSpeechToken = 0;
let activeUtterance: SpeechSynthesisUtterance | null = null;
let pendingSpeakTimer: number | null = null;

export function stopWebTts(): void {
  activeSpeechToken++;
  if (pendingSpeakTimer !== null) {
    window.clearTimeout(pendingSpeakTimer);
    pendingSpeakTimer = null;
  }
  activeUtterance = null;
  if (!isWebTtsSupported()) return;
  try {
    window.speechSynthesis.cancel();
  } catch {
    // ignore
  }
}

export function speakSentenceWeb(
  text: string,
  rate: number,
  pitch: number,
  onEnd: () => void,
  onError: () => void
): void {
  if (!isWebTtsSupported()) {
    onError();
    return;
  }
  const token = ++activeSpeechToken;
  if (pendingSpeakTimer !== null) {
    window.clearTimeout(pendingSpeakTimer);
    pendingSpeakTimer = null;
  }

  try {
    const synth = window.speechSynthesis;
    const hadPending = synth.speaking || synth.pending || synth.paused;
    activeUtterance = null;
    synth.cancel();
    if (synth.paused) {
      synth.resume();
    }

    const startSpeak = () => {
      if (token !== activeSpeechToken) return;
      try {
        if (synth.paused) {
          synth.resume();
        }
        const utterance = new SpeechSynthesisUtterance(text);
        const hasChinese = /[\u4e00-\u9fa5]/.test(text);
        utterance.lang = hasChinese ? 'zh-CN' : 'en-US';
        utterance.rate = Math.min(2.2, Math.max(0.5, rate));
        utterance.pitch = Math.min(1.5, Math.max(0.6, pitch));
        utterance.onend = () => {
          if (token !== activeSpeechToken) return;
          if (activeUtterance === utterance) activeUtterance = null;
          onEnd();
        };
        utterance.onerror = (ev) => {
          if (token !== activeSpeechToken) return;
          if (ev.error === 'interrupted' || ev.error === 'canceled') return;
          if (activeUtterance === utterance) activeUtterance = null;
          onError();
        };
        activeUtterance = utterance;
        synth.speak(utterance);
      } catch {
        if (token === activeSpeechToken) {
          onError();
        }
      }
    };

    if (hadPending) {
      pendingSpeakTimer = window.setTimeout(() => {
        pendingSpeakTimer = null;
        startSpeak();
      }, 45);
    } else {
      startSpeak();
    }
  } catch {
    onError();
  }
}
