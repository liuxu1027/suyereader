import type { AnnotationRecord, BookRecord, ReaderSettings } from '../types/reader';

const DB_NAME = 'suye_reader_db';
const DB_VERSION = 1;
const STORE_BOOKS = 'books';
const STORE_BLOBS = 'blobs';
const STORE_ANNOTATIONS = 'annotations';
const SETTINGS_KEY = 'suye_reader_settings_v1';

export const DEFAULT_SETTINGS: ReaderSettings = {
  theme: 'day',
  fontFamily: 'serif',
  fontSize: 18,
  lineHeight: 1.8,
  paragraphSpacing: 16,
  firstLineIndent: false,
  contentWidth: 'medium',
  pageLayout: 'scroll',
  comicViewMode: 'single',
  ttsRate: 1.0,
  ttsPitch: 1.0,
  ttsSleepMinutes: 0,
  ttsStopAfterChapter: false,
  ttsVoiceURI: '',
  bookshelfLayout: 'grid',
};

let pendingProgressWrite: Promise<void> = Promise.resolve();

export function loadSettings(): ReaderSettings {
  try {
    const raw = localStorage.getItem(SETTINGS_KEY);
    if (!raw) return DEFAULT_SETTINGS;
    return { ...DEFAULT_SETTINGS, ...JSON.parse(raw) };
  } catch {
    return DEFAULT_SETTINGS;
  }
}

export function saveSettings(settings: ReaderSettings): void {
  try {
    localStorage.setItem(SETTINGS_KEY, JSON.stringify(settings));
  } catch {
    // Ignore storage quota issues for settings
  }
}

function openDB(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(DB_NAME, DB_VERSION);
    request.onupgradeneeded = () => {
      const db = request.result;
      if (!db.objectStoreNames.contains(STORE_BOOKS)) {
        db.createObjectStore(STORE_BOOKS, { keyPath: 'id' });
      }
      if (!db.objectStoreNames.contains(STORE_BLOBS)) {
        db.createObjectStore(STORE_BLOBS);
      }
      if (!db.objectStoreNames.contains(STORE_ANNOTATIONS)) {
        const annStore = db.createObjectStore(STORE_ANNOTATIONS, { keyPath: 'id' });
        annStore.createIndex('bookId', 'bookId', { unique: false });
      }
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

export async function getAllBooks(): Promise<BookRecord[]> {
  await pendingProgressWrite.catch(() => {});
  const db = await openDB();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_BOOKS, 'readonly');
    const req = tx.objectStore(STORE_BOOKS).getAll();
    req.onsuccess = () => {
      const items = (req.result as BookRecord[]) || [];
      items.sort((a, b) => (b.lastReadAt || b.addedAt) - (a.lastReadAt || a.addedAt));
      resolve(items);
    };
    req.onerror = () => reject(req.error);
  });
}

export async function saveBook(book: BookRecord, buffer?: ArrayBuffer): Promise<void> {
  const db = await openDB();
  return new Promise((resolve, reject) => {
    const stores = buffer ? [STORE_BOOKS, STORE_BLOBS] : [STORE_BOOKS];
    const tx = db.transaction(stores, 'readwrite');
    tx.objectStore(STORE_BOOKS).put(book);
    if (buffer) {
      tx.objectStore(STORE_BLOBS).put(buffer, book.id);
    }
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

export function updateBookProgress(
  bookId: string,
  patch: Partial<Pick<BookRecord, 'progress' | 'currentUnitIndex' | 'scrollRatio' | 'totalUnits' | 'lastReadAt'>>
): Promise<void> {
  const run = async () => {
    const db = await openDB();
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE_BOOKS, 'readwrite');
      const store = tx.objectStore(STORE_BOOKS);
      const getReq = store.get(bookId);
      getReq.onsuccess = () => {
        const existing = getReq.result as BookRecord | undefined;
        if (existing) {
          store.put({ ...existing, ...patch });
        }
      };
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
  };
  const next = pendingProgressWrite.then(run, run);
  pendingProgressWrite = next;
  return next;
}

export async function updateBookMetadata(
  bookId: string,
  patch: Partial<Pick<BookRecord, 'title' | 'author' | 'progress' | 'currentUnitIndex' | 'scrollRatio'>>
): Promise<void> {
  const db = await openDB();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_BOOKS, 'readwrite');
    const store = tx.objectStore(STORE_BOOKS);
    const getReq = store.get(bookId);
    getReq.onsuccess = () => {
      const existing = getReq.result as BookRecord | undefined;
      if (existing) {
        store.put({ ...existing, ...patch });
      }
    };
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

export async function getBookBuffer(bookId: string): Promise<ArrayBuffer | undefined> {
  const db = await openDB();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_BLOBS, 'readonly');
    const req = tx.objectStore(STORE_BLOBS).get(bookId);
    req.onsuccess = () => resolve(req.result as ArrayBuffer | undefined);
    req.onerror = () => reject(req.error);
  });
}

export async function deleteBook(bookId: string): Promise<void> {
  const db = await openDB();
  return new Promise((resolve, reject) => {
    const tx = db.transaction([STORE_BOOKS, STORE_BLOBS, STORE_ANNOTATIONS], 'readwrite');
    tx.objectStore(STORE_BOOKS).delete(bookId);
    tx.objectStore(STORE_BLOBS).delete(bookId);
    const annStore = tx.objectStore(STORE_ANNOTATIONS);
    const index = annStore.index('bookId');
    const cursorReq = index.openCursor(IDBKeyRange.only(bookId));
    cursorReq.onsuccess = () => {
      const cursor = cursorReq.result;
      if (cursor) {
        cursor.delete();
        cursor.continue();
      }
    };
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

export async function getAnnotationsForBook(bookId: string): Promise<AnnotationRecord[]> {
  const db = await openDB();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_ANNOTATIONS, 'readonly');
    const index = tx.objectStore(STORE_ANNOTATIONS).index('bookId');
    const req = index.getAll(IDBKeyRange.only(bookId));
    req.onsuccess = () => {
      const list = (req.result as AnnotationRecord[]) || [];
      list.sort((a, b) => b.createdAt - a.createdAt);
      resolve(list);
    };
    req.onerror = () => reject(req.error);
  });
}

export async function saveAnnotation(record: AnnotationRecord): Promise<void> {
  const db = await openDB();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_ANNOTATIONS, 'readwrite');
    tx.objectStore(STORE_ANNOTATIONS).put(record);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

export async function deleteAnnotation(id: string): Promise<void> {
  const db = await openDB();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE_ANNOTATIONS, 'readwrite');
    tx.objectStore(STORE_ANNOTATIONS).delete(id);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}
