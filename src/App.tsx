import { useCallback, useEffect, useRef, useState } from 'react';
import { AndroidBuildModal } from './components/AndroidBuildModal';
import { BookshelfView } from './components/BookshelfView';
import { ReaderView } from './components/ReaderView';
import {
  detectDocumentFormat,
  getFileExtension,
  parseBookDocument,
} from './lib/formatParsers';
import { SAMPLE_BOOKS } from './lib/sampleLibrary';
import {
  deleteAnnotation,
  deleteBook,
  getAllBooks,
  getAnnotationsForBook,
  getBookBuffer,
  loadSettings,
  saveAnnotation,
  saveBook,
  saveSettings,
  updateBookMetadata,
  updateBookProgress,
} from './lib/storage';
import type {
  AnnotationRecord,
  BookRecord,
  ParsedDocument,
  ReaderSettings,
} from './types/reader';

export default function App() {
  const [books, setBooks] = useState<BookRecord[]>([]);
  const [settings, setSettings] = useState<ReaderSettings>(() => loadSettings());
  const [activeBook, setActiveBook] = useState<BookRecord | null>(null);
  const [parsedDoc, setParsedDoc] = useState<ParsedDocument | null>(null);
  const [annotations, setAnnotations] = useState<AnnotationRecord[]>([]);
  const [isImporting, setIsImporting] = useState(false);
  const [isOpening, setIsOpening] = useState(false);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [androidModalOpen, setAndroidModalOpen] = useState(false);

  const activeBookRef = useRef<BookRecord | null>(null);
  activeBookRef.current = activeBook;
  const parsedDocRef = useRef<ParsedDocument | null>(null);
  parsedDocRef.current = parsedDoc;
  const androidModalOpenRef = useRef(false);
  androidModalOpenRef.current = androidModalOpen;
  const readerBackHandlerRef = useRef<(() => boolean) | null>(null);

  // Sync theme attributes to <html>
  useEffect(() => {
    const root = document.documentElement;
    root.setAttribute('data-theme', settings.theme);
    if (settings.theme === 'night') {
      root.classList.add('dark');
    } else {
      root.classList.remove('dark');
    }
    saveSettings(settings);
  }, [settings]);

  // Seed sample books on first launch and load local IndexedDB books
  const refreshBooks = useCallback(async () => {
    try {
      let existing = await getAllBooks();
      if (existing.length === 0) {
        for (const sample of SAMPLE_BOOKS) {
          await saveBook(sample);
        }
        existing = await getAllBooks();
      }
      setBooks(existing);
    } catch {
      setBooks(SAMPLE_BOOKS);
    }
  }, []);

  useEffect(() => {
    refreshBooks();
  }, [refreshBooks]);

  const handleSettingsChange = useCallback((patch: Partial<ReaderSettings>) => {
    setSettings((prev) => ({ ...prev, ...patch }));
  }, []);

  const handleOpenBook = useCallback(async (book: BookRecord) => {
    setIsOpening(true);
    setErrorMessage(null);
    try {
      const buffer = book.isSample ? undefined : await getBookBuffer(book.id);
      const parsed = await parseBookDocument(book, buffer);
      const bookAnnotations = await getAnnotationsForBook(book.id);
      setParsedDoc((prev) => {
        prev?.cleanup?.();
        return parsed;
      });
      setAnnotations(bookAnnotations);
      setActiveBook(book);
      if (window.history.state?.suyeView !== 'reader') {
        window.history.pushState({ suyeView: 'reader' }, '');
      }
    } catch (err) {
      setErrorMessage(
        err instanceof Error ? err.message : '文档解析失败，请检查文件是否损坏。'
      );
    } finally {
      setIsOpening(false);
    }
  }, []);

  useEffect(() => {
    const onPopState = () => {
      if (androidModalOpenRef.current) {
        setAndroidModalOpen(false);
        return;
      }
      if (activeBookRef.current && parsedDocRef.current) {
        const consumed = readerBackHandlerRef.current?.() ?? false;
        if (consumed) {
          window.history.pushState({ suyeView: 'reader' }, '');
          return;
        }
        parsedDocRef.current.cleanup?.();
        setParsedDoc(null);
        setActiveBook(null);
        void refreshBooks();
      }
    };

    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && androidModalOpenRef.current) {
        e.preventDefault();
        setAndroidModalOpen(false);
      }
    };

    window.addEventListener('popstate', onPopState);
    window.addEventListener('keydown', onKeyDown);
    return () => {
      window.removeEventListener('popstate', onPopState);
      window.removeEventListener('keydown', onKeyDown);
    };
  }, [refreshBooks]);

  const handleImportFiles = useCallback(
    async (fileList: FileList | File[]) => {
      const files = Array.from(fileList);
      if (files.length === 0) return;

      setIsImporting(true);
      setErrorMessage(null);
      let lastImported: BookRecord | null = null;

      try {
        for (const file of files) {
          const format = detectDocumentFormat(file.name);
          if (!format) {
            setErrorMessage(
              `暂不支持「${file.name}」的文件格式。目前支持 PDF、EPUB、MOBI、AZW3、DOCX、XLSX、CSV、CBZ、Markdown、TXT、HTML、JSON、常见图片与代码文件。`
            );
            continue;
          }

          const buffer = await file.arrayBuffer();
          const extension = getFileExtension(file.name);
          const cleanTitle = file.name.replace(/\.[^.]+$/, '');
          const newBook: BookRecord = {
            id: `book-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
            title: cleanTitle,
            author: '本地导入文档',
            format,
            extension,
            fileSize: file.size,
            addedAt: Date.now(),
            lastReadAt: Date.now(),
            progress: 0,
            currentUnitIndex: 0,
            scrollRatio: 0,
            totalUnits: 1,
          };

          // Pre-parse to verify file integrity and extract metadata (title/author/unit count)
          const parsed = await parseBookDocument(newBook, buffer);
          newBook.title = parsed.title || cleanTitle;
          if (parsed.author) newBook.author = parsed.author;
          if (parsed.pdfProxy?.numPages) newBook.totalUnits = parsed.pdfProxy.numPages;
          else if (parsed.chapters) newBook.totalUnits = parsed.chapters.length;
          else if (parsed.comicPages) newBook.totalUnits = parsed.comicPages.length;
          else if (parsed.sheets) newBook.totalUnits = parsed.sheets.length;
          parsed.cleanup?.();

          await saveBook(newBook, buffer);
          lastImported = newBook;
        }

        await refreshBooks();
        if (files.length === 1 && lastImported) {
          await handleOpenBook(lastImported);
        }
      } catch (err) {
        setErrorMessage(
          err instanceof Error ? err.message : '导入文件时发生错误，请重试。'
        );
      } finally {
        setIsImporting(false);
      }
    },
    [handleOpenBook, refreshBooks]
  );

  const handleDeleteBook = useCallback(
    async (bookId: string) => {
      await deleteBook(bookId);
      await refreshBooks();
    },
    [refreshBooks]
  );

  const handleRenameBook = useCallback(
    async (bookId: string, title: string, author: string) => {
      await updateBookMetadata(bookId, { title, author });
      await refreshBooks();
    },
    [refreshBooks]
  );

  const handleResetProgress = useCallback(
    async (bookId: string) => {
      await updateBookMetadata(bookId, { progress: 0, currentUnitIndex: 0, scrollRatio: 0 });
      await refreshBooks();
    },
    [refreshBooks]
  );

  const handleProgressUpdate = useCallback(
    async (
      bookId: string,
      patch: Partial<
        Pick<
          BookRecord,
          'progress' | 'currentUnitIndex' | 'scrollRatio' | 'totalUnits' | 'lastReadAt'
        >
      >
    ) => {
      await updateBookProgress(bookId, patch);
      setBooks((prev) =>
        prev.map((b) => (b.id === bookId ? { ...b, ...patch } : b))
      );
      setActiveBook((prev) => (prev && prev.id === bookId ? { ...prev, ...patch } : prev));
    },
    []
  );

  const handleAddAnnotation = useCallback(async (ann: AnnotationRecord) => {
    await saveAnnotation(ann);
    setAnnotations((prev) => [ann, ...prev]);
  }, []);

  const handleDeleteAnnotation = useCallback(async (id: string) => {
    await deleteAnnotation(id);
    setAnnotations((prev) => prev.filter((a) => a.id !== id));
  }, []);

  if (isOpening) {
    return (
      <div className="min-h-screen flex flex-col items-center justify-center bg-[var(--paper-bg)] text-[var(--paper-ink)] p-6">
        <div className="w-full max-w-md space-y-4">
          <div className="h-6 w-48 rounded bg-[var(--paper-surface)] animate-pulse" />
          <div className="h-4 w-full rounded bg-[var(--paper-surface)] animate-pulse" />
          <div className="h-4 w-5/6 rounded bg-[var(--paper-surface)] animate-pulse" />
          <div className="h-4 w-4/6 rounded bg-[var(--paper-surface)] animate-pulse" />
          <p className="pt-2 text-xs text-[var(--paper-muted)]">正在本地解析文档内容...</p>
        </div>
      </div>
    );
  }

  if (activeBook && parsedDoc) {
    return (
      <ReaderView
        book={activeBook}
        parsed={parsedDoc}
        annotations={annotations}
        settings={settings}
        onRegisterBackHandler={(fn) => {
          readerBackHandlerRef.current = fn;
        }}
        onBack={() => {
          parsedDoc.cleanup?.();
          setParsedDoc(null);
          setActiveBook(null);
          if (window.history.state?.suyeView === 'reader') {
            window.history.replaceState({ suyeView: 'home' }, '');
          }
          refreshBooks();
        }}
        onSettingsChange={handleSettingsChange}
        onProgressUpdate={handleProgressUpdate}
        onAddAnnotation={handleAddAnnotation}
        onDeleteAnnotation={handleDeleteAnnotation}
      />
    );
  }

  return (
    <>
      <BookshelfView
        books={books}
        theme={settings.theme}
        isImporting={isImporting}
        importError={errorMessage}
        onImportFiles={handleImportFiles}
        onOpenBook={handleOpenBook}
        onRenameBook={handleRenameBook}
        onResetProgress={handleResetProgress}
        onDeleteBook={handleDeleteBook}
        onThemeChange={(theme) => handleSettingsChange({ theme })}
        viewLayout={settings.bookshelfLayout}
        onViewLayoutChange={(bookshelfLayout) => handleSettingsChange({ bookshelfLayout })}
        onOpenAndroidModal={() => setAndroidModalOpen(true)}
      />
      <AndroidBuildModal
        open={androidModalOpen}
        onClose={() => setAndroidModalOpen(false)}
      />
    </>
  );
}
