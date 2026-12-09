import { useMemo } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import type {
  AnnotationRecord,
  FontFamily,
  PageLayoutMode,
  TextChapter,
} from '../../types/reader';

interface ProseViewerProps {
  chapters: TextChapter[];
  currentChapterIndex: number;
  pageLayout: PageLayoutMode;
  fontFamily: FontFamily;
  fontSize: number;
  lineHeight: number;
  paragraphSpacing: number;
  firstLineIndent: boolean;
  contentWidth: 'narrow' | 'medium' | 'wide';
  annotations: AnnotationRecord[];
  activeTtsSentenceText?: string;
  onChapterChange: (index: number) => void;
}

function escapeRegExp(str: string): string {
  return str.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function injectHighlightsIntoHtml(
  html: string,
  chapterAnnotations: AnnotationRecord[],
  activeTtsText?: string
): string {
  let output = html;
  for (const ann of chapterAnnotations) {
    if (!ann.quote || ann.quote.length < 2) continue;
    const safeQuote = ann.quote.trim();
    if (safeQuote.length > 180) continue;
    try {
      const pattern = new RegExp(`(?![^<]*>)(${escapeRegExp(safeQuote)})`, 'i');
      output = output.replace(
        pattern,
        `<mark class="reader-highlight-${ann.color}" title="${ann.note ? ann.note.replace(/"/g, '&quot;') : '已高亮'}">$1</mark>`
      );
    } catch {
      // Skip malformed regex edge cases
    }
  }
  if (activeTtsText && activeTtsText.trim().length >= 3) {
    const trimmed = activeTtsText.trim();
    const probes = [trimmed.slice(0, 48), trimmed.slice(0, 18)].filter((p) => p.length >= 3);
    for (const snippet of probes) {
      try {
        const ttsPattern = new RegExp(`(?![^<]*>)(${escapeRegExp(snippet)})`, 'i');
        if (ttsPattern.test(output)) {
          output = output.replace(ttsPattern, `<span class="reader-tts-active">$1</span>`);
          break;
        }
      } catch {
        // ignore
      }
    }
  }
  return output;
}

export function ProseViewer({
  chapters,
  currentChapterIndex,
  pageLayout,
  fontFamily,
  fontSize,
  lineHeight,
  paragraphSpacing,
  firstLineIndent,
  contentWidth,
  annotations,
  activeTtsSentenceText,
  onChapterChange,
}: ProseViewerProps) {
  const fontClass =
    fontFamily === 'serif'
      ? 'font-reading-serif'
      : fontFamily === 'kai'
      ? 'font-reading-kai'
      : fontFamily === 'mono'
      ? 'font-code'
      : 'font-reading-sans';

  const maxWidthClass =
    contentWidth === 'narrow'
      ? 'max-w-[58ch]'
      : contentWidth === 'wide'
      ? 'max-w-[82ch]'
      : 'max-w-[68ch]';

  const visibleChapters = useMemo(() => {
    if (pageLayout === 'paginated') {
      const target = chapters[currentChapterIndex] || chapters[0];
      return target ? [{ chapter: target, index: currentChapterIndex }] : [];
    }
    return chapters.map((chapter, index) => ({ chapter, index }));
  }, [chapters, currentChapterIndex, pageLayout]);

  return (
    <div className="w-full px-5 sm:px-8 py-8 pb-32">
      <article
        className={`mx-auto ${maxWidthClass} ${fontClass} reader-prose ${
          firstLineIndent ? 'reader-prose-indent' : ''
        } transition-all duration-150`}
        style={
          {
            fontSize: `${fontSize}px`,
            lineHeight,
            '--reader-para-spacing': `${paragraphSpacing}px`,
          } as React.CSSProperties
        }
      >
        {visibleChapters.map(({ chapter, index }) => {
          const chapterAnnotations = annotations.filter(
            (a) => (a.kind === 'highlight' || a.kind === 'note') && a.unitIndex === index
          );
          const processedHtml = injectHighlightsIntoHtml(
            chapter.html,
            chapterAnnotations,
            index === currentChapterIndex ? activeTtsSentenceText : undefined
          );
          return (
            <section
              key={chapter.id}
              id={`chapter-section-${index}`}
              data-unit-index={index}
              className={index > 0 && pageLayout === 'scroll' ? 'mt-16 pt-12 border-t border-[var(--paper-border)]' : ''}
            >
              <div dangerouslySetInnerHTML={{ __html: processedHtml }} />
            </section>
          );
        })}

        {pageLayout === 'paginated' && chapters.length > 1 && (
          <nav
            aria-label="章节翻页"
            className="mt-14 pt-6 border-t border-[var(--paper-border)] flex items-center justify-between gap-4"
          >
            <button
              type="button"
              onClick={() => {
                onChapterChange(Math.max(0, currentChapterIndex - 1));
                window.scrollTo({ top: 0, behavior: 'smooth' });
              }}
              disabled={currentChapterIndex <= 0}
              className="min-h-[44px] px-4 py-2 rounded-lg border border-[var(--paper-border)] bg-[var(--paper-surface)] text-sm font-medium flex items-center gap-2 disabled:opacity-40 hover:border-[var(--paper-accent)] transition-colors whitespace-nowrap shrink-0"
            >
              <ChevronLeft className="w-4 h-4" />
              上一章
            </button>

            <span className="text-xs tabular-nums text-[var(--paper-muted)]">
              第 {currentChapterIndex + 1} / {chapters.length} 章
            </span>

            <button
              type="button"
              onClick={() => {
                onChapterChange(Math.min(chapters.length - 1, currentChapterIndex + 1));
                window.scrollTo({ top: 0, behavior: 'smooth' });
              }}
              disabled={currentChapterIndex >= chapters.length - 1}
              className="min-h-[44px] px-4 py-2 rounded-lg border border-[var(--paper-border)] bg-[var(--paper-surface)] text-sm font-medium flex items-center gap-2 disabled:opacity-40 hover:border-[var(--paper-accent)] transition-colors whitespace-nowrap shrink-0"
            >
              下一章
              <ChevronRight className="w-4 h-4" />
            </button>
          </nav>
        )}
      </article>
    </div>
  );
}
