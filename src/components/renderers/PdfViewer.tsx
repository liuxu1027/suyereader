import { useEffect, useRef, useState } from 'react';
import { ChevronLeft, ChevronRight, ZoomIn, ZoomOut } from 'lucide-react';
import type { PageLayoutMode } from '../../types/reader';

interface PdfPageCanvasProps {
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  pdfProxy: any;
  pageNumber: number;
  scale: number;
  onVisible?: (pageNumber: number) => void;
}

function PdfPageCanvas({ pdfProxy, pageNumber, scale, onVisible }: PdfPageCanvasProps) {
  const containerRef = useRef<HTMLDivElement>(null);
  const canvasRef = useRef<HTMLCanvasElement>(null);
  const [dimensions, setDimensions] = useState<{ width: number; height: number } | null>(null);
  const [textSpans, setTextSpans] = useState<
    { str: string; left: number; top: number; fontSize: number; width: number }[]
  >([]);

  useEffect(() => {
    if (!onVisible || !containerRef.current) return;
    const observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          if (entry.isIntersecting && entry.intersectionRatio > 0.45) {
            onVisible(pageNumber);
          }
        }
      },
      { threshold: [0.45, 0.7] }
    );
    observer.observe(containerRef.current);
    return () => observer.disconnect();
  }, [onVisible, pageNumber]);

  useEffect(() => {
    let cancelled = false;
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    let renderTask: any = null;

    async function render() {
      try {
        const page = await pdfProxy.getPage(pageNumber);
        if (cancelled) return;

        const dpr = Math.min(window.devicePixelRatio || 1, 2);
        const viewport = page.getViewport({ scale });
        const renderViewport = page.getViewport({ scale: scale * dpr });

        setDimensions({ width: viewport.width, height: viewport.height });

        const canvas = canvasRef.current;
        if (!canvas) return;
        const ctx = canvas.getContext('2d');
        if (!ctx) return;

        canvas.width = Math.floor(renderViewport.width);
        canvas.height = Math.floor(renderViewport.height);
        canvas.style.width = `${viewport.width}px`;
        canvas.style.height = `${viewport.height}px`;

        renderTask = page.render({
          canvasContext: ctx,
          viewport: renderViewport,
        });
        await renderTask.promise;

        // Extract text layer positions for selectable & highlightable PDF text
        const textContent = await page.getTextContent();
        if (cancelled) return;
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        const spans = (textContent.items as any[])
          .filter((item) => item.str && item.str.trim().length > 0)
          .map((item) => {
            const tx = item.transform;
            const fontSize = Math.hypot(tx[2], tx[3]) * scale;
            const [vx, vy] = viewport.convertToViewportPoint(tx[4], tx[5]);
            return {
              str: item.str as string,
              left: vx,
              top: vy - fontSize * 0.85,
              fontSize: Math.max(8, fontSize),
              width: (item.width || 0) * scale,
            };
          });
        setTextSpans(spans);
      } catch {
        // Ignore cancelled render
      }
    }

    render();
    return () => {
      cancelled = true;
      try {
        renderTask?.cancel();
      } catch {
        // ignore
      }
    };
  }, [pdfProxy, pageNumber, scale]);

  return (
    <div
      ref={containerRef}
      id={`pdf-page-${pageNumber}`}
      className="relative mx-auto my-5 shadow-sm border border-[var(--paper-border)] bg-white overflow-hidden"
      style={{
        width: dimensions ? `${dimensions.width}px` : 'min(100%, 760px)',
        minHeight: dimensions ? `${dimensions.height}px` : '480px',
      }}
    >
      <canvas ref={canvasRef} className="block" />
      <div
        className="absolute inset-0 select-text overflow-hidden leading-none"
        style={{ color: 'transparent' }}
      >
        {textSpans.map((sp, i) => (
          <span
            key={i}
            className="absolute whitespace-pre origin-top-left"
            style={{
              left: `${sp.left}px`,
              top: `${sp.top}px`,
              fontSize: `${sp.fontSize}px`,
              minWidth: sp.width > 0 ? `${sp.width}px` : undefined,
            }}
          >
            {sp.str}{' '}
          </span>
        ))}
      </div>
      <div className="absolute bottom-2 right-3 px-2 py-0.5 text-[11px] tabular-nums text-stone-500 bg-white/85 rounded">
        {pageNumber}
      </div>
    </div>
  );
}

interface PdfViewerProps {
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  pdfProxy: any;
  currentPageIndex: number; // 0-based
  pageLayout: PageLayoutMode;
  onPageChange: (pageIndex: number) => void;
}

export function PdfViewer({
  pdfProxy,
  currentPageIndex,
  pageLayout,
  onPageChange,
}: PdfViewerProps) {
  const numPages: number = pdfProxy?.numPages || 1;
  const [scale, setScale] = useState<number>(() =>
    typeof window !== 'undefined' && window.innerWidth < 768 ? 0.85 : 1.25
  );
  const [pageInput, setPageInput] = useState(String(currentPageIndex + 1));

  useEffect(() => {
    setPageInput(String(currentPageIndex + 1));
  }, [currentPageIndex]);

  // Scroll to target page when jumped in scroll mode
  useEffect(() => {
    if (pageLayout === 'scroll') {
      const target = document.getElementById(`pdf-page-${currentPageIndex + 1}`);
      if (target) {
        target.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }
    }
  }, [currentPageIndex, pageLayout]);

  const handlePageSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const num = parseInt(pageInput, 10);
    if (!Number.isNaN(num) && num >= 1 && num <= numPages) {
      onPageChange(num - 1);
    } else {
      setPageInput(String(currentPageIndex + 1));
    }
  };

  return (
    <div className="flex flex-col items-center w-full pb-28">
      {/* Sticky inline PDF zoom & page toolbar */}
      <div className="sticky top-2 z-20 flex items-center gap-2 px-3 py-1.5 rounded-xl bg-[var(--paper-elevated)]/95 backdrop-blur border border-[var(--paper-border)] shadow-sm mb-3">
        <button
          type="button"
          onClick={() => onPageChange(Math.max(0, currentPageIndex - 1))}
          disabled={currentPageIndex <= 0}
          className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg hover:bg-[var(--paper-surface)] disabled:opacity-35 transition-colors"
          aria-label="上一页"
        >
          <ChevronLeft className="w-4 h-4" />
        </button>

        <form onSubmit={handlePageSubmit} className="flex items-center gap-1.5 text-xs tabular-nums">
          <input
            type="text"
            inputMode="numeric"
            value={pageInput}
            onChange={(e) => setPageInput(e.target.value)}
            className="w-11 text-center py-1 rounded border border-[var(--paper-border)] bg-[var(--paper-bg)] text-[var(--paper-ink)] focus:outline-none focus:border-[var(--paper-accent)]"
            aria-label="当前页码"
          />
          <span className="text-[var(--paper-muted)]">/ {numPages}</span>
        </form>

        <button
          type="button"
          onClick={() => onPageChange(Math.min(numPages - 1, currentPageIndex + 1))}
          disabled={currentPageIndex >= numPages - 1}
          className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg hover:bg-[var(--paper-surface)] disabled:opacity-35 transition-colors"
          aria-label="下一页"
        >
          <ChevronRight className="w-4 h-4" />
        </button>

        <div className="h-4 w-px bg-[var(--paper-border)] mx-1" />

        <button
          type="button"
          onClick={() => setScale((s) => Math.max(0.6, Number((s - 0.15).toFixed(2))))}
          className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg hover:bg-[var(--paper-surface)] transition-colors"
          aria-label="缩小"
        >
          <ZoomOut className="w-4 h-4" />
        </button>
        <span className="text-xs tabular-nums text-[var(--paper-muted)] w-11 text-center">
          {Math.round(scale * 100)}%
        </span>
        <button
          type="button"
          onClick={() => setScale((s) => Math.min(2.4, Number((s + 0.15).toFixed(2))))}
          className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg hover:bg-[var(--paper-surface)] transition-colors"
          aria-label="放大"
        >
          <ZoomIn className="w-4 h-4" />
        </button>
      </div>

      {/* Render either single page or continuous pages */}
      <div className="w-full overflow-x-auto px-3">
        {pageLayout === 'paginated' ? (
          <PdfPageCanvas pdfProxy={pdfProxy} pageNumber={currentPageIndex + 1} scale={scale} />
        ) : (
          Array.from({ length: numPages }, (_, idx) => (
            <PdfPageCanvas
              key={idx + 1}
              pdfProxy={pdfProxy}
              pageNumber={idx + 1}
              scale={scale}
              onVisible={(p) => {
                if (p - 1 !== currentPageIndex) {
                  onPageChange(p - 1);
                }
              }}
            />
          ))
        )}
      </div>
    </div>
  );
}
