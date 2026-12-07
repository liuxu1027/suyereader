export interface TtsSentence {
  index: number;
  unitIndex: number;
  unitLabel: string;
  text: string;
}

export function splitTextToSentences(
  chunks: { unitIndex: number; label: string; text: string }[]
): TtsSentence[] {
  const result: TtsSentence[] = [];
  let idx = 0;

  for (const chunk of chunks) {
    const cleaned = chunk.text.replace(/\r\n/g, '\n').trim();
    if (!cleaned) continue;
    const rawParts = cleaned
      .split(/(?<=[。！？；.!?\n])\s*/)
      .map((s) => s.trim())
      .filter((s) => s.length >= 2);

    for (const part of rawParts) {
      // Split overly long paragraphs for responsive speech synthesis & sentence stepping
      if (part.length > 180) {
        const subParts = part.match(/.{1,160}(?:[，,;；]|$)/g) || [part];
        for (const sub of subParts) {
          const trimmed = sub.trim();
          if (trimmed) {
            result.push({
              index: idx++,
              unitIndex: chunk.unitIndex,
              unitLabel: chunk.label,
              text: trimmed,
            });
          }
        }
      } else {
        result.push({
          index: idx++,
          unitIndex: chunk.unitIndex,
          unitLabel: chunk.label,
          text: part,
        });
      }
    }
  }

  return result;
}

export function isWebTtsSupported(): boolean {
  return typeof window !== 'undefined' && 'speechSynthesis' in window;
}

export function stopWebTts(): void {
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
  try {
    window.speechSynthesis.cancel();
    const utterance = new SpeechSynthesisUtterance(text);
    const hasChinese = /[\u4e00-\u9fa5]/.test(text);
    utterance.lang = hasChinese ? 'zh-CN' : 'en-US';
    utterance.rate = Math.min(2.2, Math.max(0.5, rate));
    utterance.pitch = Math.min(1.5, Math.max(0.6, pitch));
    utterance.onend = () => onEnd();
    utterance.onerror = (ev) => {
      if (ev.error === 'interrupted' || ev.error === 'canceled') return;
      onError();
    };
    window.speechSynthesis.speak(utterance);
  } catch {
    onError();
  }
}
