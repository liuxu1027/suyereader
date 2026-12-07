import { useEffect } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import type { ComicPage, ComicViewMode } from '../../types/reader';

interface ComicViewerProps {
  pages: ComicPage[];
  currentPageIndex: number;
  viewMode: ComicViewMode;
  onPageChange: (index: number) => void;
  onViewModeChange: (mode: ComicViewMode) => void;
}

export function ComicViewer({
  pages,
  currentPageIndex,
  viewMode,
  onPageChange,
  onViewModeChange,
}: ComicViewerProps) {
  useEffect(() => {
    const handleKey = (e: KeyboardEvent) => {
      if (viewMode === 'webtoon') return;
      const step = viewMode === 'double' ? 2 : 1;
      if (e.key === 'ArrowRight' || e.key === ' ') {
        e.preventDefault();
        onPageChange(Math.min(pages.length - 1, currentPageIndex + step));
      } else if (e.key === 'ArrowLeft') {
        e.preventDefault();
        onPageChange(Math.max(0, currentPageIndex - step));
      }
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [currentPageIndex, onPageChange, pages.length, viewMode]);

  const currentPage = pages[currentPageIndex];
  const secondPage = viewMode === 'double' ? pages[currentPageIndex + 1] : undefined;

  return (
    <div className="flex flex-col items-center w-full px-3 sm:px-6 py-4 pb-32">
      {/* Mode & Page Strip */}
      <div className="flex flex-wrap items-center justify-between gap-3 w-full max-w-4xl mb-4">
        <div className="flex items-center gap-1 p-1 rounded-lg bg-[var(--paper-surface)] border border-[var(--paper-border)]">
          {(
            [
              { id: 'single', label: '单页' },
              { id: 'double', label: '双页' },
              { id: 'webtoon', label: '条漫长图' },
            ] as const
          ).map((item) => (
            <button
              key={item.id}
              type="button"
              onClick={() => onViewModeChange(item.id)}
              className={`min-h-[36px] px-3 py-1 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                viewMode === item.id
                  ? 'bg-[var(--paper-elevated)] text-[var(--paper-ink)] shadow-sm'
                  : 'text-[var(--paper-muted)] hover:text-[var(--paper-ink)]'
              }`}
            >
              {item.label}
            </button>
          ))}
        </div>

        <span className="text-xs tabular-nums text-[var(--paper-muted)]">
          第 {currentPageIndex + 1} / {pages.length} 页
        </span>
      </div>

      {viewMode === 'webtoon' ? (
        <div className="w-full max-w-3xl flex flex-col items-center gap-2">
          {pages.map((p, idx) => (
            <img
              key={p.name + idx}
              src={p.url}
              alt={p.name}
              referrerPolicy="no-referrer"
              className="w-full h-auto rounded-lg border border-[var(--paper-border)] bg-[var(--paper-surface)]"
              onClick={() => onPageChange(idx)}
            />
          ))}
        </div>
      ) : (
        <div className="relative w-full max-w-5xl flex items-center justify-center gap-3">
          <button
            type="button"
            onClick={() => onPageChange(Math.max(0, currentPageIndex - (viewMode === 'double' ? 2 : 1)))}
            disabled={currentPageIndex <= 0}
            className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-full border border-[var(--paper-border)] bg-[var(--paper-elevated)] text-[var(--paper-ink)] disabled:opacity-30 hover:border-[var(--paper-accent)] transition-colors shrink-0"
            aria-label="上一页"
          >
            <ChevronLeft className="w-5 h-5" />
          </button>

          <div
            className={`grid gap-3 w-full ${
              secondPage ? 'grid-cols-1 md:grid-cols-2' : 'grid-cols-1 max-w-2xl'
            }`}
          >
            {currentPage && (
              <img
                src={currentPage.url}
                alt={currentPage.name}
                referrerPolicy="no-referrer"
                className="w-full max-h-[74vh] object-contain rounded-lg border border-[var(--paper-border)] bg-[var(--paper-surface)] mx-auto"
              />
            )}
            {secondPage && (
              <img
                src={secondPage.url}
                alt={secondPage.name}
                referrerPolicy="no-referrer"
                className="w-full max-h-[74vh] object-contain rounded-lg border border-[var(--paper-border)] bg-[var(--paper-surface)] mx-auto"
              />
            )}
          </div>

          <button
            type="button"
            onClick={() =>
              onPageChange(Math.min(pages.length - 1, currentPageIndex + (viewMode === 'double' ? 2 : 1)))
            }
            disabled={currentPageIndex >= pages.length - 1}
            className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-full border border-[var(--paper-border)] bg-[var(--paper-elevated)] text-[var(--paper-ink)] disabled:opacity-30 hover:border-[var(--paper-accent)] transition-colors shrink-0"
            aria-label="下一页"
          >
            <ChevronRight className="w-5 h-5" />
          </button>
        </div>
      )}

      {/* Thumbnail Scrubber */}
      {pages.length > 1 && (
        <div className="mt-6 flex items-center gap-2 overflow-x-auto max-w-full px-2 py-2">
          {pages.map((p, idx) => (
            <button
              key={p.name + idx}
              type="button"
              onClick={() => onPageChange(idx)}
              className={`relative w-12 h-16 rounded overflow-hidden border transition-all shrink-0 ${
                idx === currentPageIndex
                  ? 'border-[var(--paper-accent)] ring-2 ring-[var(--paper-accent)]/30'
                  : 'border-[var(--paper-border)] opacity-65 hover:opacity-100'
              }`}
              aria-label={`跳转到第 ${idx + 1} 页`}
            >
              <img
                src={p.url}
                alt={p.name}
                referrerPolicy="no-referrer"
                className="w-full h-full object-cover"
              />
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
