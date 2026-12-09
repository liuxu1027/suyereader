export type DocumentFormat =
  | 'pdf'
  | 'epub'
  | 'mobi'
  | 'azw3'
  | 'docx'
  | 'xlsx'
  | 'csv'
  | 'cbz'
  | 'image'
  | 'markdown'
  | 'txt'
  | 'html'
  | 'json'
  | 'code';

export type FormatCategory = 'all' | 'ebook' | 'office' | 'comic' | 'code';

export type ThemeMode = 'day' | 'sepia' | 'night';

export type FontFamily = 'serif' | 'sans' | 'kai' | 'mono';

export type PageLayoutMode = 'scroll' | 'paginated';

export type ComicViewMode = 'single' | 'double' | 'webtoon';

export type HighlightColor = 'amber' | 'sage' | 'sky' | 'terracotta';

export interface ReaderSettings {
  theme: ThemeMode;
  fontFamily: FontFamily;
  fontSize: number; // 14 - 28 px
  lineHeight: number; // 1.4 - 2.2
  paragraphSpacing: number; // 8 - 28 px
  firstLineIndent: boolean;
  contentWidth: 'narrow' | 'medium' | 'wide';
  pageLayout: PageLayoutMode;
  comicViewMode: ComicViewMode;
  ttsRate: number; // 0.5 - 2.2
  ttsPitch: number; // 0.7 - 1.4
  ttsSleepMinutes: number; // 0 = off, 15, 30, 45, 60
  ttsStopAfterChapter: boolean;
  ttsVoiceURI: string;
  bookshelfLayout: 'grid' | 'list';
}

export interface BookRecord {
  id: string;
  title: string;
  author: string;
  format: DocumentFormat;
  extension: string;
  fileSize: number;
  addedAt: number;
  lastReadAt: number;
  progress: number; // 0 - 100
  currentUnitIndex: number; // page index (0-based) or chapter index
  scrollRatio: number; // 0 - 1 within current unit
  totalUnits: number;
  coverUrl?: string;
  isSample?: boolean;
  sampleKey?: string;
}

export interface AnnotationRecord {
  id: string;
  bookId: string;
  kind: 'bookmark' | 'highlight' | 'note';
  unitIndex: number;
  unitLabel: string;
  quote: string;
  note?: string;
  color: HighlightColor;
  createdAt: number;
}

export interface OutlineItem {
  id: string;
  title: string;
  level: number;
  unitIndex: number;
  anchorId?: string;
  children?: OutlineItem[];
}

export interface SearchResult {
  id: string;
  unitIndex: number;
  unitLabel: string;
  snippet: string;
  matchText: string;
}

export interface TextChapter {
  id: string;
  title: string;
  html: string;
  text: string;
}

export interface SheetData {
  name: string;
  headers: string[];
  rows: string[][];
}

export interface ComicPage {
  name: string;
  url: string;
}

export interface PlainTextChunk {
  unitIndex: number;
  label: string;
  text: string;
}

export interface ParsedDocument {
  format: DocumentFormat;
  title: string;
  author?: string;
  outline: OutlineItem[];
  plainTextChunks: PlainTextChunk[];
  // eslint-disable-next-line @typescript-eslint/no-explicit-any
  pdfProxy?: any;
  chapters?: TextChapter[];
  sheets?: SheetData[];
  comicPages?: ComicPage[];
  codeContent?: {
    raw: string;
    language: string;
    jsonTree?: unknown;
  };
  cleanup?: () => void;
}
