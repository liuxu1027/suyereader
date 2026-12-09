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
