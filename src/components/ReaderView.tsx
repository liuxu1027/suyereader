import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  ArrowLeft,
  Bookmark,
  BookmarkCheck,
  BookOpen,
  Headphones,
  ListTree,
  MessageSquarePlus,
  Search,
  SlidersHorizontal,
  Trash2,
  Volume2,
  X,
  ZoomIn,
  ZoomOut,
} from 'lucide-react';
import { formatLabel } from '../lib/formatParsers';
import {
  getAvailableWebVoices,
  isWebTtsSupported,
  speakSentenceWeb,
  splitTextToSentences,
  stopWebTts,
  subscribeWebVoicesChange,
  type WebTtsVoiceOption,
} from '../lib/ttsEngine';
import type {
  AnnotationRecord,
  BookRecord,
  ComicViewMode,
  FontFamily,
  HighlightColor,
  ParsedDocument,
  ReaderSettings,
  SearchResult,
  ThemeMode,
} from '../types/reader';
import { CodeJsonViewer } from './renderers/CodeJsonViewer';
import { ComicViewer } from './renderers/ComicViewer';
import { PdfViewer } from './renderers/PdfViewer';
import { ProseViewer } from './renderers/ProseViewer';
import { SheetViewer } from './renderers/SheetViewer';
import { TtsPlayerBar } from './TtsPlayerBar';

interface ReaderViewProps {
  book: BookRecord;
  parsed: ParsedDocument;
  annotations: AnnotationRecord[];
  settings: ReaderSettings;
  onBack: () => void;
  onSettingsChange: (patch: Partial<ReaderSettings>) => void;
  onProgressUpdate: (
    bookId: string,
    patch: Partial<
      Pick<BookRecord, 'progress' | 'currentUnitIndex' | 'scrollRatio' | 'totalUnits' | 'lastReadAt'>
    >
  ) => void;
  onAddAnnotation: (ann: AnnotationRecord) => void;
  onDeleteAnnotation: (id: string) => void;
  onRegisterBackHandler?: (handler: () => boolean) => void;
}

type DrawerTab = 'toc' | 'annotations' | 'search';

const HIGHLIGHT_OPTIONS: { color: HighlightColor; label: string; dotClass: string }[] = [
  { color: 'amber', label: '琥珀高亮', dotClass: 'bg-amber-400' },
  { color: 'sage', label: '青绿高亮', dotClass: 'bg-emerald-400' },
  { color: 'sky', label: '天青高亮', dotClass: 'bg-sky-400' },
  { color: 'terracotta', label: '赤陶高亮', dotClass: 'bg-orange-500' },
];

export function ReaderView({
  book,
  parsed,
  annotations,
  settings,
  onBack,
  onSettingsChange,
  onProgressUpdate,
  onAddAnnotation,
  onDeleteAnnotation,
  onRegisterBackHandler,
}: ReaderViewProps) {
  const totalUnits = useMemo(() => {
    if (parsed.format === 'pdf') return parsed.pdfProxy?.numPages || 1;
    if (parsed.chapters) return parsed.chapters.length;
    if (parsed.sheets) return parsed.sheets.length;
    if (parsed.comicPages) return parsed.comicPages.length;
    return 1;
  }, [parsed]);

  const initialUnitRef = useRef(
    Math.min(Math.max(0, book.currentUnitIndex || 0), Math.max(0, totalUnits - 1))
  );
  const initialScrollRatioRef = useRef(
    Math.min(1, Math.max(0, book.scrollRatio || 0))
  );
  const isRestoringRef = useRef(true);
  const latestProgressRef = useRef({
    currentUnitIndex: initialUnitRef.current,
    scrollRatio: initialScrollRatioRef.current,
    progress: book.progress || 0,
  });

  const [currentUnitIndex, setCurrentUnitIndex] = useState(() => initialUnitRef.current);
  const [barsVisible, setBarsVisible] = useState(true);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [drawerTab, setDrawerTab] = useState<DrawerTab>('toc');
  const [typographyOpen, setTypographyOpen] = useState(false);
  const [searchInput, setSearchInput] = useState('');
  const [previewImage, setPreviewImage] = useState<{ src: string; alt: string } | null>(null);
  const [previewZoom, setPreviewZoom] = useState(1);

  // Text selection & note composer state
  const [selectionPopup, setSelectionPopup] = useState<{
    text: string;
    x: number;
    y: number;
    unitIndex: number;
  } | null>(null);
  const [noteComposer, setNoteComposer] = useState<{
    quote: string;
    unitIndex: number;
    color: HighlightColor;
    draft: string;
  } | null>(null);

  // TTS State
  const [ttsOpen, setTtsOpen] = useState(false);
  const [ttsPlaying, setTtsPlaying] = useState(false);
  const [ttsSentenceIdx, setTtsSentenceIdx] = useState(0);
  const [sleepRemaining, setSleepRemaining] = useState(0);
  const [webVoices, setWebVoices] = useState<WebTtsVoiceOption[]>(() => getAvailableWebVoices());
  const ttsPlayingRef = useRef(false);
  const settingsRef = useRef(settings);
  settingsRef.current = settings;

  useEffect(() => {
    setWebVoices(getAvailableWebVoices());
    return subscribeWebVoicesChange(() => {
      setWebVoices(getAvailableWebVoices());
    });
  }, []);

  const sentences = useMemo(
    () => splitTextToSentences(parsed.plainTextChunks),
    [parsed.plainTextChunks]
  );

  // Compute progress percentage & persist
  const computeProgressPct = useCallback(
    (unitIdx: number, scrollRatio = 0) => {
      if (totalUnits <= 1) {
        return Math.min(100, Math.max(0, Math.round(scrollRatio * 100)));
      }
      if (unitIdx === 0 && scrollRatio <= 0.02) return 0;
      const ratioWithin = Math.min(1, Math.max(0, scrollRatio));
      return Math.min(
        100,
        Math.max(1, Math.round(((unitIdx + Math.max(0.08, ratioWithin)) / totalUnits) * 100))
      );
    },
    [totalUnits]
  );

  const reportProgress = useCallback(
    (unitIdx: number, scrollRatio = 0) => {
      const clampedUnit = Math.min(Math.max(0, unitIdx), Math.max(0, totalUnits - 1));
      const clampedRatio = Math.min(1, Math.max(0, scrollRatio));
      const pct = computeProgressPct(clampedUnit, clampedRatio);
      latestProgressRef.current = {
        currentUnitIndex: clampedUnit,
        scrollRatio: clampedRatio,
        progress: pct,
      };
      onProgressUpdate(book.id, {
        currentUnitIndex: clampedUnit,
        scrollRatio: clampedRatio,
        totalUnits,
        progress: pct,
        lastReadAt: Date.now(),
      });
    },
    [book.id, computeProgressPct, onProgressUpdate, totalUnits]
  );

  const flushLatestProgress = useCallback(() => {
    if (isRestoringRef.current) return;
    const snap = latestProgressRef.current;
    onProgressUpdate(book.id, {
      currentUnitIndex: snap.currentUnitIndex,
      scrollRatio: snap.scrollRatio,
      totalUnits,
      progress: snap.progress,
      lastReadAt: Date.now(),
    });
  }, [book.id, onProgressUpdate, totalUnits]);

  // Track vertical scroll ratio & visible chapter for scrollable/paginated views
  useEffect(() => {
    let timer: number | undefined;
    const handleScroll = () => {
      if (isRestoringRef.current) return;
      const docHeight = document.documentElement.scrollHeight - window.innerHeight;
      const pageRatio = docHeight > 0 ? Math.min(1, Math.max(0, window.scrollY / docHeight)) : 0;

      if (totalUnits === 1 || settingsRef.current.pageLayout === 'paginated') {
        const curUnit = currentUnitIndexRef.current;
        latestProgressRef.current = {
          currentUnitIndex: curUnit,
          scrollRatio: Number(pageRatio.toFixed(4)),
          progress: computeProgressPct(curUnit, pageRatio),
        };
      } else if (contentAreaRef.current && !ttsPlayingRef.current) {
        const sections = contentAreaRef.current.querySelectorAll<HTMLElement>('section[data-unit-index]');
        let visibleUnit = currentUnitIndexRef.current;
        let visibleSectionRatio = 0;
        for (const sec of sections) {
          const rect = sec.getBoundingClientRect();
          if (rect.top <= 140 && rect.bottom > 80) {
            const idx = Number(sec.getAttribute('data-unit-index'));
            if (!Number.isNaN(idx)) {
              visibleUnit = idx;
              const scrollable = Math.max(1, rect.height - 96);
              visibleSectionRatio = Math.min(
                1,
                Math.max(0, (88 - rect.top) / scrollable)
              );
            }
          }
        }
        latestProgressRef.current = {
          currentUnitIndex: visibleUnit,
          scrollRatio: Number(visibleSectionRatio.toFixed(4)),
          progress: computeProgressPct(visibleUnit, visibleSectionRatio),
        };
      }

      window.clearTimeout(timer);
      timer = window.setTimeout(() => {
        if (isRestoringRef.current) return;
        const snap = latestProgressRef.current;
        if (snap.currentUnitIndex !== currentUnitIndexRef.current) {
          setCurrentUnitIndex(snap.currentUnitIndex);
        }
        reportProgress(snap.currentUnitIndex, snap.scrollRatio);
      }, 220);
    };

    window.addEventListener('scroll', handleScroll, { passive: true });
    const onPageHide = () => flushLatestProgress();
    const onVisibility = () => {
      if (document.visibilityState === 'hidden') flushLatestProgress();
    };
    window.addEventListener('pagehide', onPageHide);
    document.addEventListener('visibilitychange', onVisibility);
    return () => {
      window.clearTimeout(timer);
      window.removeEventListener('scroll', handleScroll);
      window.removeEventListener('pagehide', onPageHide);
      document.removeEventListener('visibilitychange', onVisibility);
    };
  }, [computeProgressPct, flushLatestProgress, reportProgress, totalUnits]);

  // Flush final reading position when unmounting the reader
  useEffect(() => {
    return () => {
      flushLatestProgress();
    };
  }, [flushLatestProgress]);

  // Restore saved unit & scroll position strictly once on book open
  useEffect(() => {
    isRestoringRef.current = true;
    const targetUnit = initialUnitRef.current;
    const targetRatio = initialScrollRatioRef.current;

    const performRestore = () => {
      if (totalUnits <= 1 || settingsRef.current.pageLayout === 'paginated') {
        if (targetRatio > 0.01) {
          const docHeight = document.documentElement.scrollHeight - window.innerHeight;
          if (docHeight > 0) {
            window.scrollTo({ top: docHeight * targetRatio, behavior: 'auto' });
          }
        }
      } else if (targetUnit > 0 || targetRatio > 0.01) {
        const sec = document.getElementById(`chapter-section-${targetUnit}`);
        if (sec) {
          const rect = sec.getBoundingClientRect();
          const secTop = rect.top + window.scrollY;
          const intraOffset = Math.max(0, (rect.height - 96) * targetRatio);
          window.scrollTo({
            top: Math.max(0, secTop + intraOffset - 72),
            behavior: 'auto',
          });
        }
      }
    };

    const t1 = window.setTimeout(performRestore, 60);
    const t2 = window.setTimeout(performRestore, 220);
    const t3 = window.setTimeout(() => {
      performRestore();
      isRestoringRef.current = false;
    }, 380);

    return () => {
      window.clearTimeout(t1);
      window.clearTimeout(t2);
      window.clearTimeout(t3);
    };
    // Intentionally scoped to book.id so live scroll saves never re-trigger restore
  }, [book.id, totalUnits]);

  const scrollToAnchorOrUnit = useCallback((unitIdx: number, anchorId?: string, titleHint?: string) => {
    const attemptScroll = () => {
      if (anchorId) {
        const directEl =
          document.getElementById(anchorId) ||
          document.getElementsByName(anchorId)[0] ||
          null;
        if (directEl) {
          const top = directEl.getBoundingClientRect().top + window.scrollY - 76;
          window.scrollTo({ top: Math.max(0, top), behavior: 'smooth' });
          return true;
        }
      }

      if (titleHint) {
        const cleanHint = titleHint.replace(/\s+/g, '').toLowerCase();
        const secEl = document.getElementById(`chapter-section-${unitIdx}`);
        const scope = secEl || contentAreaRef.current;
        if (scope && cleanHint.length >= 2) {
          const headings = scope.querySelectorAll('h1, h2, h3, h4');
          for (const h of headings) {
            const hText = (h.textContent || '').replace(/\s+/g, '').toLowerCase();
            if (hText && (hText.includes(cleanHint) || cleanHint.includes(hText))) {
              const top = h.getBoundingClientRect().top + window.scrollY - 76;
              window.scrollTo({ top: Math.max(0, top), behavior: 'smooth' });
              return true;
            }
          }
        }
      }

      const sec = document.getElementById(`chapter-section-${unitIdx}`);
      if (sec) {
        const top = sec.getBoundingClientRect().top + window.scrollY - 68;
        window.scrollTo({ top: Math.max(0, top), behavior: 'smooth' });
        return true;
      }
      return false;
    };

    window.setTimeout(() => {
      if (!attemptScroll()) {
        window.setTimeout(attemptScroll, 140);
      }
    }, 50);
  }, []);

  const handleUnitChange = useCallback(
    (unitIdx: number, anchorId?: string, titleHint?: string) => {
      const clamped = Math.min(Math.max(0, unitIdx), Math.max(0, totalUnits - 1));
      isRestoringRef.current = false;
      setCurrentUnitIndex(clamped);
      reportProgress(clamped, 0);

      if (anchorId || titleHint) {
        scrollToAnchorOrUnit(clamped, anchorId, titleHint);
      } else if (parsed.chapters && settings.pageLayout === 'scroll') {
        scrollToAnchorOrUnit(clamped);
      } else if (settings.pageLayout === 'paginated') {
        window.scrollTo({ top: 0, behavior: 'auto' });
      }
    },
    [parsed.chapters, reportProgress, scrollToAnchorOrUnit, settings.pageLayout, totalUnits]
  );

  // Bookmarks check for current unit
  const currentUnitBookmark = useMemo(
    () =>
      annotations.find(
        (a) => a.kind === 'bookmark' && a.unitIndex === currentUnitIndex
      ),
    [annotations, currentUnitIndex]
  );

  const toggleCurrentBookmark = () => {
    if (currentUnitBookmark) {
      onDeleteAnnotation(currentUnitBookmark.id);
      return;
    }
    const unitLabel =
      parsed.outline.find((o) => o.unitIndex === currentUnitIndex)?.title ||
      `第 ${currentUnitIndex + 1} 节/页`;
    const preview =
      parsed.plainTextChunks
        .find((c) => c.unitIndex === currentUnitIndex)
        ?.text.slice(0, 72) || book.title;
    onAddAnnotation({
      id: `bm-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      bookId: book.id,
      kind: 'bookmark',
      unitIndex: currentUnitIndex,
      unitLabel,
      quote: preview,
      color: 'amber',
      createdAt: Date.now(),
    });
  };

  // Full-text Search Results
  const searchResults = useMemo<SearchResult[]>(() => {
    const q = searchInput.trim();
    if (q.length < 1) return [];
    const lowerQ = q.toLowerCase();
    const results: SearchResult[] = [];

    for (const chunk of parsed.plainTextChunks) {
      const lowerText = chunk.text.toLowerCase();
      let start = 0;
      let countForUnit = 0;
      while (countForUnit < 4 && results.length < 60) {
        const idx = lowerText.indexOf(lowerQ, start);
        if (idx === -1) break;
        const from = Math.max(0, idx - 24);
        const to = Math.min(chunk.text.length, idx + q.length + 38);
        const snippet =
          (from > 0 ? '…' : '') +
          chunk.text.slice(from, to).replace(/\s+/g, ' ') +
          (to < chunk.text.length ? '…' : '');
        results.push({
          id: `sr-${chunk.unitIndex}-${idx}`,
          unitIndex: chunk.unitIndex,
          unitLabel: chunk.label,
          snippet,
          matchText: chunk.text.slice(idx, idx + q.length),
        });
        start = idx + q.length;
        countForUnit++;
      }
    }
    return results;
  }, [parsed.plainTextChunks, searchInput]);

  // Text selection listener for Highlight & Margin Note
  const contentAreaRef = useRef<HTMLDivElement>(null);
  const handleTextMouseUp = () => {
    const sel = window.getSelection();
    if (!sel || sel.isCollapsed) {
      setSelectionPopup(null);
      return;
    }
    const text = sel.toString().trim();
    if (text.length < 2 || text.length > 240) {
      setSelectionPopup(null);
      return;
    }
    const range = sel.getRangeAt(0);
    if (!contentAreaRef.current?.contains(range.commonAncestorContainer)) {
      return;
    }
    const rect = range.getBoundingClientRect();
    const anchorEl =
      range.startContainer instanceof Element
        ? range.startContainer
        : range.startContainer.parentElement;
    const section = anchorEl?.closest('[data-unit-index]');
    const unitIndex = section
      ? Number(section.getAttribute('data-unit-index'))
      : currentUnitIndex;

    setSelectionPopup({
      text,
      x: Math.min(window.innerWidth - 160, Math.max(120, rect.left + rect.width / 2)),
      y: Math.max(70, rect.top - 12),
      unitIndex: Number.isNaN(unitIndex) ? currentUnitIndex : unitIndex,
    });
  };

  const saveHighlight = (color: HighlightColor) => {
    if (!selectionPopup) return;
    const unitLabel =
      parsed.outline.find((o) => o.unitIndex === selectionPopup.unitIndex)?.title ||
      `第 ${selectionPopup.unitIndex + 1} 节/页`;
    onAddAnnotation({
      id: `hl-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      bookId: book.id,
      kind: 'highlight',
      unitIndex: selectionPopup.unitIndex,
      unitLabel,
      quote: selectionPopup.text,
      color,
      createdAt: Date.now(),
    });
    window.getSelection()?.removeAllRanges();
    setSelectionPopup(null);
  };

  const openNoteComposer = () => {
    if (!selectionPopup) return;
    setNoteComposer({
      quote: selectionPopup.text,
      unitIndex: selectionPopup.unitIndex,
      color: 'amber',
      draft: '',
    });
    window.getSelection()?.removeAllRanges();
    setSelectionPopup(null);
  };

  const submitNote = (e: React.FormEvent) => {
    e.preventDefault();
    if (!noteComposer) return;
    const unitLabel =
      parsed.outline.find((o) => o.unitIndex === noteComposer.unitIndex)?.title ||
      `第 ${noteComposer.unitIndex + 1} 节/页`;
    onAddAnnotation({
      id: `nt-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      bookId: book.id,
      kind: 'note',
      unitIndex: noteComposer.unitIndex,
      unitLabel,
      quote: noteComposer.quote,
      note: noteComposer.draft.trim() || '（无附加文字笔记）',
      color: noteComposer.color,
      createdAt: Date.now(),
    });
    setNoteComposer(null);
  };

  const currentUnitIndexRef = useRef(currentUnitIndex);
  currentUnitIndexRef.current = currentUnitIndex;
  const reportProgressRef = useRef(reportProgress);
  reportProgressRef.current = reportProgress;

  // TTS Playback Loop
  const speakAt = useCallback(
    (idx: number) => {
      if (idx < 0 || idx >= sentences.length) {
        ttsPlayingRef.current = false;
        setTtsPlaying(false);
        return;
      }
      const target = sentences[idx];
      setTtsSentenceIdx(idx);
      if (target.unitIndex !== currentUnitIndexRef.current) {
        setCurrentUnitIndex(target.unitIndex);
        reportProgressRef.current(target.unitIndex, 0);
      }

      speakSentenceWeb(
        target.text,
        settingsRef.current.ttsRate,
        settingsRef.current.ttsPitch,
        settingsRef.current.ttsVoiceURI,
        () => {
          if (!ttsPlayingRef.current) return;
          const nextIdx = idx + 1;
          if (nextIdx >= sentences.length) {
            ttsPlayingRef.current = false;
            setTtsPlaying(false);
            return;
          }
          const nextSentence = sentences[nextIdx];
          if (
            settingsRef.current.ttsStopAfterChapter &&
            nextSentence.unitIndex !== target.unitIndex
          ) {
            ttsPlayingRef.current = false;
            setTtsPlaying(false);
            setTtsSentenceIdx(nextIdx);
            return;
          }
          speakAt(nextIdx);
        },
        () => {
          ttsPlayingRef.current = false;
          setTtsPlaying(false);
        }
      );
    },
    [sentences]
  );

  const findSentenceForAnchor = useCallback(
    (unitIndex: number, anchorText: string, charHint = -1): number => {
      if (sentences.length === 0) return 0;
      const unitSentences = sentences.filter((s) => s.unitIndex === unitIndex);
      if (unitSentences.length > 0) {
        const cleanAnchor = anchorText.replace(/\s+/g, ' ').trim();
        if (cleanAnchor.length >= 2) {
          const firstSentence =
            cleanAnchor
              .split(/(?<=[。！？；.!?\n])\s*/)
              .find((part) => part.trim().length >= 2)
              ?.trim() || cleanAnchor;
          const probeLong = firstSentence.slice(0, 24).toLowerCase();
          const probeShort = firstSentence.slice(0, 12).toLowerCase();
          const firstLower = firstSentence.toLowerCase();

          const matches = unitSentences.filter((s) => {
            const norm = s.text.replace(/\s+/g, ' ').toLowerCase();
            return (
              norm.includes(probeLong) ||
              norm.includes(probeShort) ||
              (norm.length >= 4 && firstLower.includes(norm.slice(0, 16)))
            );
          });
          if (matches.length > 0) {
            if (charHint >= 0) {
              let best = matches[0];
              let bestDist = Math.abs(best.charOffsetInUnit - charHint);
              for (const m of matches) {
                const dist = Math.abs(m.charOffsetInUnit - charHint);
                if (dist < bestDist) {
                  best = m;
                  bestDist = dist;
                }
              }
              return best.index;
            }
            return matches[0].index;
          }
        }
        if (charHint > 0) {
          const byOffset = unitSentences.find((s) => s.charOffsetInUnit >= charHint);
          if (byOffset) return byOffset.index;
        }
        return unitSentences[0].index;
      }
      const fallback = sentences.findIndex((s) => s.unitIndex >= unitIndex);
      return fallback >= 0 ? fallback : 0;
    },
    [sentences]
  );

  const findVisibleSentenceStartIndex = useCallback((): number => {
    if (sentences.length === 0) return 0;
    const container = contentAreaRef.current;
    if (!container) {
      const idx = sentences.findIndex((s) => s.unitIndex >= currentUnitIndexRef.current);
      return idx >= 0 ? idx : 0;
    }

    const blocks = container.querySelectorAll<HTMLElement>(
      'section[data-unit-index] p, section[data-unit-index] h1, section[data-unit-index] h2, section[data-unit-index] h3, section[data-unit-index] h4, section[data-unit-index] blockquote, section[data-unit-index] li, section[data-unit-index] pre'
    );

    const visibleBlock = Array.from(blocks).find((el) => {
      const text = (el.textContent || '').trim();
      if (text.length < 2) return false;
      const rect = el.getBoundingClientRect();
      return rect.bottom > 72 && rect.top < window.innerHeight;
    });

    if (visibleBlock) {
      const secEl = visibleBlock.closest('section[data-unit-index]');
      const unitAttr = secEl?.getAttribute('data-unit-index');
      const unitIdx = unitAttr ? Number(unitAttr) : currentUnitIndexRef.current;
      const resolvedUnit = Number.isNaN(unitIdx) ? currentUnitIndexRef.current : unitIdx;

      let charHint = 0;
      if (secEl) {
        const secBlocks = Array.from(
          secEl.querySelectorAll<HTMLElement>('p, h1, h2, h3, h4, blockquote, li, pre')
        );
        for (const blk of secBlocks) {
          if (blk === visibleBlock) break;
          charHint += (blk.textContent || '').trim().length + 2;
        }
      }
      return findSentenceForAnchor(resolvedUnit, visibleBlock.textContent || '', charHint);
    }

    const idx = sentences.findIndex((s) => s.unitIndex >= currentUnitIndexRef.current);
    return idx >= 0 ? idx : 0;
  }, [findSentenceForAnchor, sentences]);

  const openAndPlayTtsFromCurrentView = useCallback(() => {
    const startIdx = findVisibleSentenceStartIndex();
    setTtsOpen(true);
    setTypographyOpen(false);
    ttsPlayingRef.current = true;
    setTtsPlaying(true);
    speakAt(startIdx);
  }, [findVisibleSentenceStartIndex, speakAt]);

  const toggleTtsPlay = () => {
    if (ttsPlaying) {
      ttsPlayingRef.current = false;
      setTtsPlaying(false);
      stopWebTts();
    } else {
      let startIdx = ttsSentenceIdx;
      const currentTarget = sentences[startIdx];
      if (!currentTarget || currentTarget.unitIndex !== currentUnitIndex) {
        startIdx = findVisibleSentenceStartIndex();
      }
      ttsPlayingRef.current = true;
      setTtsPlaying(true);
      speakAt(startIdx);
    }
  };

  const handleTtsStep = (delta: number) => {
    const next = Math.min(Math.max(0, ttsSentenceIdx + delta), sentences.length - 1);
    setTtsSentenceIdx(next);
    if (ttsPlaying) {
      speakAt(next);
    }
  };

  // Auto-scroll currently spoken sentence into comfortable viewport band
  useEffect(() => {
    if (!ttsPlaying || !ttsOpen) return;
    const timer = window.setTimeout(() => {
      const activeEl = contentAreaRef.current?.querySelector('.reader-tts-active');
      if (activeEl instanceof HTMLElement) {
        const rect = activeEl.getBoundingClientRect();
        if (rect.top < 76 || rect.bottom > window.innerHeight - 150) {
          activeEl.scrollIntoView({ behavior: 'smooth', block: 'center' });
        }
      }
    }, 70);
    return () => window.clearTimeout(timer);
  }, [ttsPlaying, ttsOpen, ttsSentenceIdx, currentUnitIndex]);

  // Sleep Timer Effect
  useEffect(() => {
    if (settings.ttsSleepMinutes <= 0) {
      setSleepRemaining(0);
      return;
    }
    setSleepRemaining(settings.ttsSleepMinutes * 60);
  }, [settings.ttsSleepMinutes]);

  useEffect(() => {
    if (sleepRemaining <= 0 || !ttsPlaying) return;
    const timer = window.setInterval(() => {
      setSleepRemaining((prev) => {
        if (prev <= 1) {
          ttsPlayingRef.current = false;
          setTtsPlaying(false);
          stopWebTts();
          onSettingsChange({ ttsSleepMinutes: 0 });
          return 0;
        }
        return prev - 1;
      });
    }, 1000);
    return () => window.clearInterval(timer);
  }, [onSettingsChange, sleepRemaining, ttsPlaying]);

  useEffect(() => {
    return () => {
      ttsPlayingRef.current = false;
      stopWebTts();
    };
  }, []);

  const isProseFormat = ['epub', 'mobi', 'azw3', 'docx', 'markdown', 'txt', 'html'].includes(parsed.format);
  const isSheetFormat = ['xlsx', 'csv'].includes(parsed.format);
  const isComicFormat = ['cbz', 'image'].includes(parsed.format);
  const isCodeFormat = ['json', 'code'].includes(parsed.format);

  const dismissTopLayer = useCallback((): boolean => {
    if (previewImage) {
      setPreviewImage(null);
      return true;
    }
    if (noteComposer) {
      setNoteComposer(null);
      return true;
    }
    if (selectionPopup) {
      setSelectionPopup(null);
      window.getSelection()?.removeAllRanges();
      return true;
    }
    if (typographyOpen) {
      setTypographyOpen(false);
      return true;
    }
    if (drawerOpen) {
      setDrawerOpen(false);
      return true;
    }
    if (ttsOpen) {
      ttsPlayingRef.current = false;
      setTtsPlaying(false);
      stopWebTts();
      setTtsOpen(false);
      return true;
    }
    return false;
  }, [drawerOpen, noteComposer, previewImage, selectionPopup, ttsOpen, typographyOpen]);

  useEffect(() => {
    onRegisterBackHandler?.(dismissTopLayer);
  }, [dismissTopLayer, onRegisterBackHandler]);

  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        const consumed = dismissTopLayer();
        if (consumed) {
          e.preventDefault();
        } else {
          stopWebTts();
          flushLatestProgress();
          onBack();
        }
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [dismissTopLayer, flushLatestProgress, onBack]);

  const turnPageByTap = useCallback(
    (delta: -1 | 1) => {
      if (isProseFormat) {
        if (settings.pageLayout === 'scroll') {
          window.scrollBy({ top: delta * window.innerHeight * 0.82, behavior: 'smooth' });
        } else {
          const atTop = window.scrollY <= 24;
          const atBottom =
            window.scrollY + window.innerHeight >= document.documentElement.scrollHeight - 24;
          if (delta > 0) {
            if (!atBottom) {
              window.scrollBy({ top: window.innerHeight * 0.82, behavior: 'smooth' });
            } else if (currentUnitIndex < totalUnits - 1) {
              handleUnitChange(currentUnitIndex + 1);
              window.scrollTo({ top: 0, behavior: 'auto' });
            }
          } else {
            if (!atTop) {
              window.scrollBy({ top: -window.innerHeight * 0.82, behavior: 'smooth' });
            } else if (currentUnitIndex > 0) {
              handleUnitChange(currentUnitIndex - 1);
              window.scrollTo({ top: 0, behavior: 'auto' });
            }
          }
        }
        return;
      }

      if (parsed.format === 'pdf') {
        if (settings.pageLayout === 'scroll') {
          window.scrollBy({ top: delta * window.innerHeight * 0.82, behavior: 'smooth' });
        } else {
          handleUnitChange(currentUnitIndex + delta);
          window.scrollTo({ top: 0, behavior: 'auto' });
        }
        return;
      }

      if (isComicFormat) {
        if (settings.comicViewMode === 'webtoon') {
          window.scrollBy({ top: delta * window.innerHeight * 0.82, behavior: 'smooth' });
        } else {
          const step = settings.comicViewMode === 'double' ? 2 : 1;
          handleUnitChange(currentUnitIndex + delta * step);
        }
        return;
      }

      if (isSheetFormat) {
        handleUnitChange(currentUnitIndex + delta);
        return;
      }

      if (isCodeFormat) {
        window.scrollBy({ top: delta * window.innerHeight * 0.82, behavior: 'smooth' });
      }
    },
    [
      currentUnitIndex,
      handleUnitChange,
      isCodeFormat,
      isComicFormat,
      isProseFormat,
      isSheetFormat,
      parsed.format,
      settings.comicViewMode,
      settings.pageLayout,
      totalUnits,
    ]
  );

  const handleCanvasClick = (e: React.MouseEvent<HTMLElement>) => {
    const sel = window.getSelection();
    if (sel && !sel.isCollapsed && sel.toString().trim().length > 0) {
      return;
    }
    if (selectionPopup) {
      setSelectionPopup(null);
      return;
    }

    const target = e.target as HTMLElement | null;
    if (!target) return;

    const proseImg = target.closest('.reader-prose img');
    if (proseImg instanceof HTMLImageElement && proseImg.src) {
      setPreviewZoom(1);
      setPreviewImage({ src: proseImg.src, alt: proseImg.alt || '书籍插图' });
      return;
    }

    const anchorEl = target.closest('a');
    if (anchorEl instanceof HTMLAnchorElement) {
      const unitAttr = anchorEl.getAttribute('data-suye-unit');
      const anchorAttr = anchorEl.getAttribute('data-suye-anchor');
      const rawHref = (anchorEl.getAttribute('href') || '').trim();
      const linkTitle = (anchorEl.textContent || '').trim();

      if (unitAttr !== null) {
        e.preventDefault();
        const parsedUnit = Number(unitAttr);
        const resolvedUnit = Number.isNaN(parsedUnit) ? currentUnitIndex : parsedUnit;
        handleUnitChange(resolvedUnit, anchorAttr || undefined, linkTitle);
        return;
      }

      if (rawHref.startsWith('#')) {
        e.preventDefault();
        const frag = rawHref.length > 1 ? decodeURIComponent(rawHref.slice(1)) : '';
        if (frag.startsWith('suye-unit-')) {
          const u = Number(frag.replace('suye-unit-', ''));
          if (!Number.isNaN(u)) {
            handleUnitChange(u, undefined, linkTitle);
            return;
          }
        }
        const hostEl = frag
          ? document.getElementById(frag) || document.getElementsByName(frag)[0] || null
          : null;
        const secEl = hostEl?.closest('[data-unit-index]');
        const secUnit = secEl ? Number(secEl.getAttribute('data-unit-index')) : NaN;
        if (!Number.isNaN(secUnit)) {
          handleUnitChange(secUnit, frag || undefined, linkTitle);
          return;
        }
        const outlineMatch = parsed.outline.find(
          (o) =>
            (frag && o.anchorId === frag) ||
            (linkTitle.length >= 2 &&
              o.title.replace(/\s+/g, '').toLowerCase() === linkTitle.replace(/\s+/g, '').toLowerCase())
        );
        if (outlineMatch) {
          handleUnitChange(outlineMatch.unitIndex, outlineMatch.anchorId || frag || undefined, linkTitle);
          return;
        }
        handleUnitChange(currentUnitIndex, frag || undefined, linkTitle);
        return;
      }

      if (rawHref && !/^(https?:|mailto:|tel:)/i.test(rawHref)) {
        e.preventDefault();
        const outlineMatch = parsed.outline.find(
          (o) =>
            linkTitle.length >= 2 &&
            o.title.replace(/\s+/g, '').toLowerCase().includes(linkTitle.replace(/\s+/g, '').toLowerCase())
        );
        if (outlineMatch) {
          handleUnitChange(outlineMatch.unitIndex, outlineMatch.anchorId, linkTitle);
        }
        return;
      }
      return;
    }

    if (
      target.closest(
        'button, a, input, textarea, select, label, [role="button"], mark, nav'
      )
    ) {
      return;
    }

    const rx = e.clientX / Math.max(1, window.innerWidth);
    const ry = e.clientY / Math.max(1, window.innerHeight);
    const isPrevZone = rx < 0.22 || (ry >= 0.55 && rx < 0.44);
    const isNextZone = rx > 0.78 || (ry >= 0.55 && rx > 0.56);

    if (isPrevZone) {
      turnPageByTap(-1);
    } else if (isNextZone) {
      turnPageByTap(1);
    } else {
      setBarsVisible((v) => !v);
    }
  };

  return (
    <div className="min-h-screen flex flex-col bg-[var(--paper-bg)] text-[var(--paper-ink)]">
      {/* Compact Sticky Reader Top Bar */}
      {barsVisible && (
        <header className="sticky top-0 z-30 h-14 border-b border-[var(--paper-border)] bg-[var(--paper-bg)]/95 backdrop-blur-md">
          <div className="max-w-7xl mx-auto h-full px-3 sm:px-6 flex items-center justify-between gap-4">
            <div className="flex items-center gap-2 min-w-0">
              <button
                type="button"
                onClick={() => {
                  stopWebTts();
                  flushLatestProgress();
                  onBack();
                }}
              className="min-h-[44px] px-2.5 rounded-lg flex items-center gap-1.5 text-sm font-medium text-[var(--paper-ink)] hover:bg-[var(--paper-surface)] transition-colors whitespace-nowrap shrink-0"
            >
              <ArrowLeft className="w-4 h-4" />
              <span className="hidden sm:inline">返回书架</span>
            </button>
            <div className="h-4 w-px bg-[var(--paper-border)] hidden sm:block shrink-0" />
            <div className="min-w-0">
              <h1 className="text-sm sm:text-base font-medium truncate">
                {parsed.title || book.title}
              </h1>
            </div>
          </div>

          <div className="flex items-center gap-1 sm:gap-1.5 shrink-0">
            <button
              type="button"
              onClick={() => {
                setDrawerTab('toc');
                setDrawerOpen(true);
                setTypographyOpen(false);
              }}
              className="min-h-[44px] px-2.5 sm:px-3 rounded-lg flex items-center gap-1.5 text-xs font-medium text-[var(--paper-muted)] hover:text-[var(--paper-ink)] hover:bg-[var(--paper-surface)] transition-colors whitespace-nowrap shrink-0"
              aria-label="目录与批注"
            >
              <ListTree className="w-4 h-4" />
              <span className="hidden md:inline">目录与笔记</span>
            </button>

            <button
              type="button"
              onClick={() => {
                if (ttsOpen) {
                  ttsPlayingRef.current = false;
                  setTtsPlaying(false);
                  stopWebTts();
                  setTtsOpen(false);
                } else {
                  openAndPlayTtsFromCurrentView();
                }
              }}
              className={`min-h-[44px] px-2.5 sm:px-3 rounded-lg flex items-center gap-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                ttsOpen || ttsPlaying
                  ? 'bg-[var(--paper-accent-soft)] text-[var(--paper-accent)]'
                  : 'text-[var(--paper-muted)] hover:text-[var(--paper-ink)] hover:bg-[var(--paper-surface)]'
              }`}
              aria-label="语音朗读"
            >
              <Headphones className="w-4 h-4" />
              <span className="hidden md:inline">听书</span>
            </button>

            <button
              type="button"
              onClick={() => {
                setTypographyOpen((v) => !v);
                setDrawerOpen(false);
              }}
              className={`min-h-[44px] px-2.5 sm:px-3 rounded-lg flex items-center gap-1.5 text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                typographyOpen
                  ? 'bg-[var(--paper-accent-soft)] text-[var(--paper-accent)]'
                  : 'text-[var(--paper-muted)] hover:text-[var(--paper-ink)] hover:bg-[var(--paper-surface)]'
              }`}
              aria-label="排版与主题"
            >
              <SlidersHorizontal className="w-4 h-4" />
              <span className="hidden md:inline">排版</span>
            </button>

            <button
              type="button"
              onClick={toggleCurrentBookmark}
              className={`min-h-[44px] min-w-[44px] flex items-center justify-center rounded-lg transition-colors shrink-0 ${
                currentUnitBookmark
                  ? 'text-[var(--paper-accent)] bg-[var(--paper-accent-soft)]'
                  : 'text-[var(--paper-muted)] hover:text-[var(--paper-ink)] hover:bg-[var(--paper-surface)]'
              }`}
              aria-label={currentUnitBookmark ? '移除当前书签' : '添加书签'}
            >
              {currentUnitBookmark ? (
                <BookmarkCheck className="w-4 h-4" />
              ) : (
                <Bookmark className="w-4 h-4" />
              )}
            </button>
          </div>
        </div>
      </header>
      )}

      {/* Main Reader Canvas */}
      <main
        ref={contentAreaRef}
        onClick={handleCanvasClick}
        onMouseUp={handleTextMouseUp}
        onTouchEnd={handleTextMouseUp}
        className="flex-1 w-full"
      >
        {parsed.format === 'pdf' && parsed.pdfProxy && (
          <PdfViewer
            pdfProxy={parsed.pdfProxy}
            currentPageIndex={currentUnitIndex}
            pageLayout={settings.pageLayout}
            onPageChange={(idx) => handleUnitChange(idx)}
          />
        )}

        {isProseFormat && parsed.chapters && (
          <ProseViewer
            chapters={parsed.chapters}
            currentChapterIndex={currentUnitIndex}
            pageLayout={settings.pageLayout}
            fontFamily={settings.fontFamily}
            fontSize={settings.fontSize}
            lineHeight={settings.lineHeight}
            paragraphSpacing={settings.paragraphSpacing}
            firstLineIndent={settings.firstLineIndent}
            contentWidth={settings.contentWidth}
            annotations={annotations}
            activeTtsSentenceText={ttsPlaying ? sentences[ttsSentenceIdx]?.text : undefined}
            onChapterChange={(idx) => handleUnitChange(idx)}
          />
        )}

        {isSheetFormat && parsed.sheets && (
          <SheetViewer
            sheets={parsed.sheets}
            activeSheetIndex={currentUnitIndex}
            onSheetChange={(idx) => handleUnitChange(idx)}
          />
        )}

        {isComicFormat && parsed.comicPages && (
          <ComicViewer
            pages={parsed.comicPages}
            currentPageIndex={currentUnitIndex}
            viewMode={settings.comicViewMode}
            onPageChange={(idx) => handleUnitChange(idx)}
            onViewModeChange={(mode: ComicViewMode) =>
              onSettingsChange({ comicViewMode: mode })
            }
          />
        )}

        {isCodeFormat && parsed.codeContent && (
          <CodeJsonViewer
            raw={parsed.codeContent.raw}
            language={parsed.codeContent.language}
            jsonTree={parsed.codeContent.jsonTree}
            fontSize={settings.fontSize}
          />
        )}
      </main>

      {/* Mobile Bottom Thumb Bar (hidden when bars hidden or TTS bar is open) */}
      {barsVisible && !ttsOpen && (
        <nav
          aria-label="移动端快捷阅读栏"
          className="md:hidden fixed bottom-0 left-0 right-0 z-30 h-14 border-t border-[var(--paper-border)] bg-[var(--paper-bg)]/95 backdrop-blur-md grid grid-cols-4"
        >
          <button
            type="button"
            onClick={() => {
              setDrawerTab('toc');
              setDrawerOpen(true);
            }}
            className="flex flex-col items-center justify-center text-[11px] text-[var(--paper-muted)]"
          >
            <ListTree className="w-4 h-4 mb-0.5" />
            目录
          </button>
          <button
            type="button"
            onClick={() => {
              setDrawerTab('search');
              setDrawerOpen(true);
            }}
            className="flex flex-col items-center justify-center text-[11px] text-[var(--paper-muted)]"
          >
            <Search className="w-4 h-4 mb-0.5" />
            搜索
          </button>
          <button
            type="button"
            onClick={openAndPlayTtsFromCurrentView}
            className="flex flex-col items-center justify-center text-[11px] text-[var(--paper-muted)]"
          >
            <Headphones className="w-4 h-4 mb-0.5" />
            听书
          </button>
          <button
            type="button"
            onClick={() => setTypographyOpen(true)}
            className="flex flex-col items-center justify-center text-[11px] text-[var(--paper-muted)]"
          >
            <SlidersHorizontal className="w-4 h-4 mb-0.5" />
            排版
          </button>
        </nav>
      )}

      {/* Text Selection Floating Highlight & Note Toolbar */}
      {selectionPopup && (
        <div
          style={{ left: `${selectionPopup.x}px`, top: `${selectionPopup.y}px` }}
          className="fixed -translate-x-1/2 -translate-y-full z-50 flex items-center gap-1.5 px-2.5 py-1.5 rounded-xl border border-[var(--paper-border)] bg-[var(--paper-elevated)] shadow-lg"
        >
          {HIGHLIGHT_OPTIONS.map((opt) => (
            <button
              key={opt.color}
              type="button"
              onClick={() => saveHighlight(opt.color)}
              className="w-8 h-8 flex items-center justify-center rounded-lg hover:bg-[var(--paper-surface)] transition-colors"
              aria-label={opt.label}
              title={opt.label}
            >
              <span className={`w-4 h-4 rounded-full ${opt.dotClass}`} />
            </button>
          ))}
          <div className="h-4 w-px bg-[var(--paper-border)] mx-0.5" />
          <button
            type="button"
            onClick={openNoteComposer}
            className="min-h-[34px] px-2.5 rounded-lg text-xs font-medium text-[var(--paper-ink)] hover:bg-[var(--paper-surface)] flex items-center gap-1 whitespace-nowrap"
          >
            <MessageSquarePlus className="w-3.5 h-3.5" />
            记笔记
          </button>
          <button
            type="button"
            onClick={() => {
              const targetIdx = findSentenceForAnchor(
                selectionPopup.unitIndex,
                selectionPopup.text
              );
              window.getSelection()?.removeAllRanges();
              setSelectionPopup(null);
              setTtsOpen(true);
              setTypographyOpen(false);
              ttsPlayingRef.current = true;
              setTtsPlaying(true);
              speakAt(targetIdx);
            }}
            className="min-h-[34px] px-2.5 rounded-lg text-xs font-medium text-[var(--paper-ink)] hover:bg-[var(--paper-surface)] flex items-center gap-1 whitespace-nowrap"
          >
            <Volume2 className="w-3.5 h-3.5" />
            朗读
          </button>
        </div>
      )}

      {/* Note Composer Modal */}
      {noteComposer && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/45 backdrop-blur-sm">
          <form
            onSubmit={submitNote}
            className="w-full max-w-md rounded-2xl border border-[var(--paper-border)] bg-[var(--paper-elevated)] p-5 shadow-xl"
          >
            <div className="flex items-center justify-between pb-3 border-b border-[var(--paper-border)]">
              <h3 className="text-base font-medium">添加阅读批注</h3>
              <button
                type="button"
                onClick={() => setNoteComposer(null)}
                className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg hover:bg-[var(--paper-surface)]"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <p className="mt-3 text-xs text-[var(--paper-muted)] line-clamp-3 p-3 rounded-lg bg-[var(--paper-surface)]">
              「{noteComposer.quote}」
            </p>
            <div className="mt-3 flex items-center gap-2">
              {HIGHLIGHT_OPTIONS.map((opt) => (
                <button
                  key={opt.color}
                  type="button"
                  onClick={() =>
                    setNoteComposer((prev) => (prev ? { ...prev, color: opt.color } : prev))
                  }
                  className={`w-8 h-8 rounded-full flex items-center justify-center border ${
                    noteComposer.color === opt.color
                      ? 'border-[var(--paper-ink)] scale-110'
                      : 'border-transparent'
                  }`}
                  aria-label={opt.label}
                >
                  <span className={`w-5 h-5 rounded-full ${opt.dotClass}`} />
                </button>
              ))}
            </div>
            <textarea
              rows={3}
              value={noteComposer.draft}
              onChange={(e) =>
                setNoteComposer((prev) => (prev ? { ...prev, draft: e.target.value } : prev))
              }
              placeholder="写下您对这段文字的批注与思考..."
              className="mt-3 w-full p-3 text-sm rounded-xl border border-[var(--paper-border)] bg-[var(--paper-bg)] text-[var(--paper-ink)] focus:outline-none focus:border-[var(--paper-accent)]"
            />
            <div className="mt-4 flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setNoteComposer(null)}
                className="min-h-[40px] px-4 rounded-lg border border-[var(--paper-border)] text-xs font-medium"
              >
                取消
              </button>
              <button
                type="submit"
                className="min-h-[40px] px-4 rounded-lg bg-[var(--paper-accent)] text-[var(--paper-accent-ink)] text-xs font-medium"
              >
                保存批注
              </button>
            </div>
          </form>
        </div>
      )}

      {/* Left Drawer: TOC / Bookmarks & Highlights / Full-Text Search */}
      {drawerOpen && (
        <div className="fixed inset-0 z-50 flex">
          <div
            className="fixed inset-0 bg-black/40 backdrop-blur-xs"
            onClick={() => setDrawerOpen(false)}
          />
          <aside className="relative z-10 w-full max-w-sm bg-[var(--paper-elevated)] border-r border-[var(--paper-border)] h-full flex flex-col shadow-2xl">
            <div className="p-4 border-b border-[var(--paper-border)] flex items-center justify-between gap-2">
              <div className="min-w-0">
                <p className="text-[11px] text-[var(--paper-subtle)]">
                  {formatLabel(book.format, book.extension)} · 进度 {book.progress}%
                </p>
                <h2 className="text-sm font-semibold truncate">{book.title}</h2>
              </div>
              <button
                type="button"
                onClick={() => setDrawerOpen(false)}
                className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-lg hover:bg-[var(--paper-surface)] shrink-0"
                aria-label="关闭侧栏"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="grid grid-cols-3 border-b border-[var(--paper-border)] text-xs font-medium">
              {(
                [
                  { id: 'toc', label: '目录大纲' },
                  { id: 'annotations', label: `笔记 (${annotations.length})` },
                  { id: 'search', label: '全文搜索' },
                ] as const
              ).map((tab) => (
                <button
                  key={tab.id}
                  type="button"
                  onClick={() => setDrawerTab(tab.id)}
                  className={`min-h-[44px] border-b-2 transition-colors whitespace-nowrap ${
                    drawerTab === tab.id
                      ? 'border-[var(--paper-accent)] text-[var(--paper-ink)]'
                      : 'border-transparent text-[var(--paper-muted)]'
                  }`}
                >
                  {tab.label}
                </button>
              ))}
            </div>

            <div className="flex-1 overflow-y-auto p-3">
              {drawerTab === 'toc' && (
                <div className="space-y-0.5">
                  {parsed.outline.length === 0 ? (
                    <p className="p-6 text-center text-xs text-[var(--paper-muted)]">
                      该文档暂无层级目录
                    </p>
                  ) : (
                    parsed.outline.map((item) => {
                      const isSub = item.level >= 2;
                      return (
                        <button
                          key={item.id}
                          type="button"
                          onClick={() => {
                            handleUnitChange(item.unitIndex, item.anchorId, item.title);
                            setDrawerOpen(false);
                          }}
                          style={{ paddingLeft: `${12 + (item.level - 1) * 14}px` }}
                          className={`w-full min-h-[40px] py-2 pr-3 text-left rounded-lg transition-colors flex items-center justify-between gap-2 ${
                            item.unitIndex === currentUnitIndex
                              ? 'bg-[var(--paper-accent-soft)] text-[var(--paper-accent)] font-semibold'
                              : isSub
                              ? 'text-xs text-[var(--paper-muted)] hover:text-[var(--paper-ink)] hover:bg-[var(--paper-surface)]'
                              : 'text-sm font-medium text-[var(--paper-ink)] hover:bg-[var(--paper-surface)]'
                          }`}
                        >
                          <span className="truncate flex items-center gap-2">
                            {isSub && <span className="text-[10px] opacity-60">•</span>}
                            <span className="truncate">{item.title}</span>
                          </span>
                          <span className="text-[11px] tabular-nums text-[var(--paper-subtle)] shrink-0">
                            {item.unitIndex + 1}
                          </span>
                        </button>
                      );
                    })
                  )}
                </div>
              )}

              {drawerTab === 'annotations' && (
                <div className="space-y-3">
                  {annotations.length === 0 ? (
                    <div className="p-8 text-center text-xs text-[var(--paper-muted)] space-y-2">
                      <BookOpen className="w-6 h-6 mx-auto opacity-50" />
                      <p>暂无书签或高亮笔记</p>
                      <p>点击右上角书签图标，或在阅读区选中文本即可添加高亮与边注。</p>
                    </div>
                  ) : (
                    annotations.map((ann) => (
                      <div
                        key={ann.id}
                        className="p-3 rounded-xl border border-[var(--paper-border)] bg-[var(--paper-bg)]"
                      >
                        <div className="flex items-center justify-between gap-2 text-[11px] text-[var(--paper-subtle)]">
                          <span>
                            {ann.kind === 'bookmark'
                              ? '书签'
                              : ann.kind === 'note'
                              ? '笔记'
                              : '高亮'}{' '}
                            · {ann.unitLabel}
                          </span>
                          <button
                            type="button"
                            onClick={() => onDeleteAnnotation(ann.id)}
                            className="p-1 text-[var(--paper-subtle)] hover:text-red-600"
                            aria-label="删除"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                        <button
                          type="button"
                          onClick={() => {
                            handleUnitChange(ann.unitIndex);
                            setDrawerOpen(false);
                          }}
                          className="mt-1.5 text-left w-full"
                        >
                          <p className="text-xs leading-relaxed text-[var(--paper-ink)] line-clamp-3">
                            {ann.quote}
                          </p>
                          {ann.note && (
                            <p className="mt-2 pt-2 border-t border-[var(--paper-border)] text-xs text-[var(--paper-muted)]">
                              {ann.note}
                            </p>
                          )}
                        </button>
                      </div>
                    ))
                  )}
                </div>
              )}

              {drawerTab === 'search' && (
                <div>
                  <div className="relative mb-3">
                    <Search className="w-4 h-4 text-[var(--paper-subtle)] absolute left-3 top-1/2 -translate-y-1/2" />
                    <input
                      type="search"
                      value={searchInput}
                      onChange={(e) => setSearchInput(e.target.value)}
                      placeholder="输入关键词检索全文..."
                      className="w-full min-h-[42px] pl-9 pr-3 text-sm rounded-lg border border-[var(--paper-border)] bg-[var(--paper-bg)] text-[var(--paper-ink)] focus:outline-none focus:border-[var(--paper-accent)]"
                      autoFocus
                    />
                  </div>
                  {searchInput.trim() && (
                    <p className="text-[11px] tabular-nums text-[var(--paper-subtle)] mb-2">
                      共找到 {searchResults.length} 处匹配
                    </p>
                  )}
                  <div className="space-y-2">
                    {searchResults.map((res) => (
                      <button
                        key={res.id}
                        type="button"
                        onClick={() => {
                          handleUnitChange(res.unitIndex);
                          setDrawerOpen(false);
                        }}
                        className="w-full p-3 text-left rounded-xl border border-[var(--paper-border)] bg-[var(--paper-bg)] hover:border-[var(--paper-accent)] transition-colors"
                      >
                        <div className="text-[11px] font-medium text-[var(--paper-accent)]">
                          {res.unitLabel}
                        </div>
                        <p className="mt-1 text-xs leading-relaxed text-[var(--paper-ink)]">
                          {res.snippet}
                        </p>
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </div>
          </aside>
        </div>
      )}

      {/* Typography & Theme Sheet / Popover */}
      {typographyOpen && (
        <div className="fixed inset-0 z-50 flex items-end sm:items-start sm:justify-end sm:pt-16 sm:pr-6">
          <div
            className="fixed inset-0 bg-black/35"
            onClick={() => setTypographyOpen(false)}
          />
          <div className="relative z-10 w-full sm:w-88 rounded-t-3xl sm:rounded-2xl border border-[var(--paper-border)] bg-[var(--paper-elevated)] shadow-2xl p-5 space-y-5">
            <div className="flex items-center justify-between pb-3 border-b border-[var(--paper-border)]">
              <h2 className="text-sm font-semibold">排版与纸张主题</h2>
              <button
                type="button"
                onClick={() => setTypographyOpen(false)}
                className="min-h-[38px] min-w-[38px] flex items-center justify-center rounded-lg hover:bg-[var(--paper-surface)]"
                aria-label="关闭排版面板"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            {/* Theme Selection */}
            <div>
              <p className="text-xs text-[var(--paper-muted)] mb-2">纸张主题</p>
              <div className="grid grid-cols-3 gap-2">
                {(
                  [
                    { id: 'day', label: '日间纸白', previewBg: '#FBF9F5', previewInk: '#1C1917' },
                    { id: 'sepia', label: '羊皮纸', previewBg: '#F4ECD8', previewInk: '#3D2F20' },
                    { id: 'night', label: '深邃夜间', previewBg: '#161513', previewInk: '#E6E1D6' },
                  ] as { id: ThemeMode; label: string; previewBg: string; previewInk: string }[]
                ).map((t) => (
                  <button
                    key={t.id}
                    type="button"
                    onClick={() => onSettingsChange({ theme: t.id })}
                    style={{ backgroundColor: t.previewBg, color: t.previewInk }}
                    className={`min-h-[44px] rounded-xl border text-xs font-medium transition-all ${
                      settings.theme === t.id
                        ? 'border-[var(--paper-accent)] ring-2 ring-[var(--paper-accent)]/30'
                        : 'border-[var(--paper-border)]'
                    }`}
                  >
                    {t.label}
                  </button>
                ))}
              </div>
            </div>

            {/* Font Family */}
            {isProseFormat && (
              <div>
                <p className="text-xs text-[var(--paper-muted)] mb-2">正文字体</p>
                <div className="grid grid-cols-4 gap-1.5">
                  {(
                    [
                      { id: 'serif', label: '宋体' },
                      { id: 'sans', label: '黑体' },
                      { id: 'kai', label: '楷韵' },
                      { id: 'mono', label: '等宽' },
                    ] as { id: FontFamily; label: string }[]
                  ).map((f) => (
                    <button
                      key={f.id}
                      type="button"
                      onClick={() => onSettingsChange({ fontFamily: f.id })}
                      className={`min-h-[40px] rounded-lg border text-xs font-medium transition-colors ${
                        settings.fontFamily === f.id
                          ? 'border-[var(--paper-accent)] bg-[var(--paper-accent-soft)] text-[var(--paper-accent)]'
                          : 'border-[var(--paper-border)] bg-[var(--paper-bg)] text-[var(--paper-ink)]'
                      }`}
                    >
                      {f.label}
                    </button>
                  ))}
                </div>
              </div>
            )}

            {/* Font Size & Line Height */}
            {(isProseFormat || isCodeFormat) && (
              <div className="space-y-3">
                <div className="flex items-center justify-between text-xs">
                  <span className="text-[var(--paper-muted)]">字号大小</span>
                  <div className="flex items-center gap-2 tabular-nums">
                    <button
                      type="button"
                      onClick={() =>
                        onSettingsChange({ fontSize: Math.max(14, settings.fontSize - 1) })
                      }
                      className="min-h-[36px] min-w-[40px] rounded-lg border border-[var(--paper-border)] bg-[var(--paper-bg)]"
                    >
                      A-
                    </button>
                    <span className="w-10 text-center font-medium">{settings.fontSize}px</span>
                    <button
                      type="button"
                      onClick={() =>
                        onSettingsChange({ fontSize: Math.min(28, settings.fontSize + 1) })
                      }
                      className="min-h-[36px] min-w-[40px] rounded-lg border border-[var(--paper-border)] bg-[var(--paper-bg)]"
                    >
                      A+
                    </button>
                  </div>
                </div>

                {isProseFormat && (
                  <>
                    <div className="flex items-center justify-between text-xs">
                      <span className="text-[var(--paper-muted)]">行距</span>
                      <div className="flex items-center gap-1.5">
                        {[1.5, 1.8, 2.1].map((lh) => (
                          <button
                            key={lh}
                            type="button"
                            onClick={() => onSettingsChange({ lineHeight: lh })}
                            className={`min-h-[34px] px-2.5 rounded-lg border tabular-nums ${
                              Math.abs(settings.lineHeight - lh) < 0.05
                                ? 'border-[var(--paper-accent)] bg-[var(--paper-accent-soft)] text-[var(--paper-accent)] font-medium'
                                : 'border-[var(--paper-border)] bg-[var(--paper-bg)]'
                            }`}
                          >
                            {lh}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="flex items-center justify-between text-xs">
                      <span className="text-[var(--paper-muted)]">版心宽度</span>
                      <div className="flex items-center gap-1.5">
                        {(
                          [
                            { id: 'narrow', label: '窄版' },
                            { id: 'medium', label: '适中' },
                            { id: 'wide', label: '宽版' },
                          ] as const
                        ).map((w) => (
                          <button
                            key={w.id}
                            type="button"
                            onClick={() => onSettingsChange({ contentWidth: w.id })}
                            className={`min-h-[34px] px-2.5 rounded-lg border ${
                              settings.contentWidth === w.id
                                ? 'border-[var(--paper-accent)] bg-[var(--paper-accent-soft)] text-[var(--paper-accent)] font-medium'
                                : 'border-[var(--paper-border)] bg-[var(--paper-bg)]'
                            }`}
                          >
                            {w.label}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="flex items-center justify-between text-xs">
                      <span className="text-[var(--paper-muted)]">段落间距</span>
                      <div className="flex items-center gap-1.5">
                        {[
                          { v: 10, label: '紧凑' },
                          { v: 16, label: '适中' },
                          { v: 24, label: '疏朗' },
                        ].map((sp) => (
                          <button
                            key={sp.v}
                            type="button"
                            onClick={() => onSettingsChange({ paragraphSpacing: sp.v })}
                            className={`min-h-[34px] px-2.5 rounded-lg border ${
                              Math.abs(settings.paragraphSpacing - sp.v) < 3
                                ? 'border-[var(--paper-accent)] bg-[var(--paper-accent-soft)] text-[var(--paper-accent)] font-medium'
                                : 'border-[var(--paper-border)] bg-[var(--paper-bg)]'
                            }`}
                          >
                            {sp.label}
                          </button>
                        ))}
                      </div>
                    </div>

                    <div className="flex items-center justify-between text-xs">
                      <span className="text-[var(--paper-muted)]">中文首行缩进</span>
                      <button
                        type="button"
                        onClick={() =>
                          onSettingsChange({ firstLineIndent: !settings.firstLineIndent })
                        }
                        className={`min-h-[34px] px-3 rounded-lg border transition-colors ${
                          settings.firstLineIndent
                            ? 'border-[var(--paper-accent)] bg-[var(--paper-accent-soft)] text-[var(--paper-accent)] font-medium'
                            : 'border-[var(--paper-border)] bg-[var(--paper-bg)] text-[var(--paper-ink)]'
                        }`}
                      >
                        {settings.firstLineIndent ? '已开启' : '已关闭'}
                      </button>
                    </div>
                  </>
                )}
              </div>
            )}

            {/* Page Layout Mode */}
            {(isProseFormat || parsed.format === 'pdf') && (
              <div>
                <p className="text-xs text-[var(--paper-muted)] mb-2">阅读翻页方式</p>
                <div className="grid grid-cols-2 gap-2">
                  {(
                    [
                      { id: 'scroll', label: '连续滚动' },
                      { id: 'paginated', label: '分页翻阅' },
                    ] as const
                  ).map((m) => (
                    <button
                      key={m.id}
                      type="button"
                      onClick={() => onSettingsChange({ pageLayout: m.id })}
                      className={`min-h-[42px] rounded-xl border text-xs font-medium ${
                        settings.pageLayout === m.id
                          ? 'border-[var(--paper-accent)] bg-[var(--paper-accent-soft)] text-[var(--paper-accent)]'
                          : 'border-[var(--paper-border)] bg-[var(--paper-bg)]'
                      }`}
                    >
                      {m.label}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Floating TTS Player Bar */}
      {ttsOpen && (
        <TtsPlayerBar
          isPlaying={ttsPlaying}
          isSupported={isWebTtsSupported()}
          currentSentence={sentences[ttsSentenceIdx]}
          currentIndex={ttsSentenceIdx}
          totalSentences={sentences.length}
          rate={settings.ttsRate}
          pitch={settings.ttsPitch}
          sleepRemainingSeconds={sleepRemaining}
          sleepMinutes={settings.ttsSleepMinutes}
          stopAfterChapter={settings.ttsStopAfterChapter}
          voices={webVoices}
          selectedVoiceURI={settings.ttsVoiceURI}
          onTogglePlay={toggleTtsPlay}
          onPrevSentence={() => handleTtsStep(-1)}
          onNextSentence={() => handleTtsStep(1)}
          onRateChange={(rate) => {
            settingsRef.current = { ...settingsRef.current, ttsRate: rate };
            onSettingsChange({ ttsRate: rate });
            if (ttsPlaying) speakAt(ttsSentenceIdx);
          }}
          onPitchChange={(pitch) => {
            settingsRef.current = { ...settingsRef.current, ttsPitch: pitch };
            onSettingsChange({ ttsPitch: pitch });
            if (ttsPlaying) speakAt(ttsSentenceIdx);
          }}
          onVoiceChange={(ttsVoiceURI) => {
            settingsRef.current = { ...settingsRef.current, ttsVoiceURI };
            onSettingsChange({ ttsVoiceURI });
            if (ttsPlaying) speakAt(ttsSentenceIdx);
          }}
          onSleepMinutesChange={(minutes) => onSettingsChange({ ttsSleepMinutes: minutes })}
          onToggleStopAfterChapter={() =>
            onSettingsChange({ ttsStopAfterChapter: !settings.ttsStopAfterChapter })
          }
          onClose={() => {
            ttsPlayingRef.current = false;
            setTtsPlaying(false);
            stopWebTts();
            setTtsOpen(false);
          }}
        />
      )}

      {/* Quiet Progress Pill When Bars Are Hidden */}
      {!barsVisible && !ttsOpen && (
        <button
          type="button"
          onClick={() => setBarsVisible(true)}
          className="fixed bottom-3 left-1/2 -translate-x-1/2 z-20 px-3 py-1 rounded-full bg-[var(--paper-elevated)]/85 border border-[var(--paper-border)] text-[11px] text-[var(--paper-muted)] shadow-sm backdrop-blur-xs"
        >
          {parsed.title || book.title} · {book.progress}% · 点击中上区呼出菜单
        </button>
      )}

      {/* Full-Screen Zoomable Illustration Preview Modal */}
      {previewImage && (
        <div
          className="fixed inset-0 z-50 bg-black/92 backdrop-blur-xs flex flex-col items-center justify-center p-4"
          onClick={() => setPreviewImage(null)}
        >
          <div
            className="absolute top-4 right-4 z-10 flex items-center gap-2"
            onClick={(e) => e.stopPropagation()}
          >
            <button
              type="button"
              onClick={() => setPreviewZoom((z) => Math.max(0.75, Number((z - 0.35).toFixed(2))))}
              className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-full bg-white/15 text-white hover:bg-white/25 transition-colors"
              aria-label="缩小插图"
            >
              <ZoomOut className="w-4 h-4" />
            </button>
            <button
              type="button"
              onClick={() => setPreviewZoom(1)}
              className="min-h-[40px] px-3 rounded-full bg-white/15 text-white text-xs tabular-nums hover:bg-white/25 transition-colors"
            >
              {Math.round(previewZoom * 100)}%
            </button>
            <button
              type="button"
              onClick={() => setPreviewZoom((z) => Math.min(3.5, Number((z + 0.35).toFixed(2))))}
              className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-full bg-white/15 text-white hover:bg-white/25 transition-colors"
              aria-label="放大插图"
            >
              <ZoomIn className="w-4 h-4" />
            </button>
            <button
              type="button"
              onClick={() => setPreviewImage(null)}
              className="min-h-[40px] min-w-[40px] flex items-center justify-center rounded-full bg-white/15 text-white hover:bg-white/25 transition-colors"
              aria-label="关闭大图预览"
            >
              <X className="w-4 h-4" />
            </button>
          </div>

          <div
            className="max-w-full max-h-[85vh] overflow-auto flex items-center justify-center p-2"
            onClick={(e) => e.stopPropagation()}
          >
            <img
              src={previewImage.src}
              alt={previewImage.alt}
              onDoubleClick={() => setPreviewZoom((z) => (z > 1.1 ? 1 : 2))}
              style={{ transform: `scale(${previewZoom})`, transformOrigin: 'center center' }}
              className="max-w-full max-h-[82vh] object-contain rounded-lg transition-transform duration-150 cursor-zoom-out"
            />
          </div>

          <p className="mt-3 text-xs text-white/75">
            {previewImage.alt} · 双击图片缩放 · 按 Esc 或点击背景关闭
          </p>
        </div>
      )}
    </div>
  );
}
