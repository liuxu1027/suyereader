import { useRef, useState } from 'react';
import {
  BookOpen,
  FileCode2,
  FileSpreadsheet,
  FileText,
  FolderOpen,
  Grid2x2,
  Image as ImageIcon,
  List,
  Moon,
  Search,
  Smartphone,
  Sun,
  Trash2,
  Upload,
} from 'lucide-react';
import { formatLabel } from '../lib/formatParsers';
import type { BookRecord, FormatCategory, ThemeMode } from '../types/reader';

interface BookshelfViewProps {
  books: BookRecord[];
  theme: ThemeMode;
  isImporting: boolean;
  importError: string | null;
  onImportFiles: (files: FileList | File[]) => void;
  onOpenBook: (book: BookRecord) => void;
  onDeleteBook: (bookId: string) => void;
  onThemeChange: (theme: ThemeMode) => void;
  onOpenAndroidModal: () => void;
}

const CATEGORIES: { id: FormatCategory; label: string }[] = [
  { id: 'all', label: '全部典藏' },
  { id: 'ebook', label: '电子书与文稿' },
  { id: 'office', label: '办公与表格' },
  { id: 'comic', label: '漫画与图集' },
  { id: 'code', label: '代码与数据' },
];

function matchCategory(book: BookRecord, category: FormatCategory): boolean {
  if (category === 'all') return true;
  if (category === 'ebook') {
    return ['pdf', 'epub', 'mobi', 'azw3', 'markdown', 'txt', 'html'].includes(book.format);
  }
  if (category === 'office') {
    return ['docx', 'xlsx', 'csv'].includes(book.format);
  }
  if (category === 'comic') {
    return ['cbz', 'image'].includes(book.format);
  }
  return ['json', 'code'].includes(book.format);
}

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

function formatDateShort(ts: number): string {
  const d = new Date(ts);
  return `${d.getMonth() + 1}月${d.getDate()}日`;
}

function BookplateCover({ book }: { book: BookRecord }) {
  if (book.coverUrl) {
    return (
      <img
        src={book.coverUrl}
        alt={book.title}
        referrerPolicy="no-referrer"
        className="w-full h-full object-cover transition-transform duration-300 group-hover:scale-[1.02]"
      />
    );
  }

  const Icon =
    book.format === 'xlsx' || book.format === 'csv'
      ? FileSpreadsheet
      : book.format === 'code' || book.format === 'json'
      ? FileCode2
      : book.format === 'cbz' || book.format === 'image'
      ? ImageIcon
      : book.format === 'epub' || book.format === 'pdf' || book.format === 'mobi' || book.format === 'azw3'
      ? BookOpen
      : FileText;

  return (
    <div className="w-full h-full flex flex-col justify-between p-4 bg-[var(--paper-surface)] text-[var(--paper-ink)]">
      <div className="flex items-center justify-between text-[11px] uppercase tracking-wider text-[var(--paper-subtle)]">
        <span className="font-code">{formatLabel(book.format, book.extension)}</span>
        <Icon className="w-4 h-4 opacity-70" />
      </div>
      <div className="my-auto py-2">
        <div className="w-8 h-px bg-[var(--paper-border)] mb-3" />
        <p className="font-editorial font-medium text-base leading-snug line-clamp-3">
          {book.title}
        </p>
      </div>
      <div className="text-[11px] text-[var(--paper-muted)] truncate">
        {book.author}
      </div>
    </div>
  );
}

export function BookshelfView({
  books,
  theme,
  isImporting,
  importError,
  onImportFiles,
  onOpenBook,
  onDeleteBook,
  onThemeChange,
  onOpenAndroidModal,
}: BookshelfViewProps) {
  const fileInputRef = useRef<HTMLInputElement>(null);
  const [category, setCategory] = useState<FormatCategory>('all');
  const [searchQuery, setSearchQuery] = useState('');
  const [viewLayout, setViewLayout] = useState<'grid' | 'list'>('grid');
  const [isDragging, setIsDragging] = useState(false);
  const [confirmDeleteId, setConfirmDeleteId] = useState<string | null>(null);

  const filteredBooks = books.filter((book) => {
    if (!matchCategory(book, category)) return false;
    const q = searchQuery.trim().toLowerCase();
    if (!q) return true;
    return (
      book.title.toLowerCase().includes(q) ||
      book.author.toLowerCase().includes(q) ||
      book.extension.toLowerCase().includes(q)
    );
  });

  const handleDrop = (e: React.DragEvent) => {
    e.preventDefault();
    setIsDragging(false);
    if (e.dataTransfer.files && e.dataTransfer.files.length > 0) {
      onImportFiles(e.dataTransfer.files);
    }
  };

  return (
    <div
      className="min-h-screen flex flex-col bg-[var(--paper-bg)] text-[var(--paper-ink)]"
      onDragOver={(e) => {
        e.preventDefault();
        setIsDragging(true);
      }}
      onDragLeave={(e) => {
        if (e.currentTarget.contains(e.relatedTarget as Node)) return;
        setIsDragging(false);
      }}
      onDrop={handleDrop}
    >
      {/* Strict 3-Zone Top Bar Contract */}
      <header className="sticky top-0 z-30 border-b border-[var(--paper-border)] bg-[var(--paper-bg)]/95 backdrop-blur-md">
        <div className="max-w-7xl mx-auto px-4 sm:px-8 h-16 flex items-center justify-between gap-8">
          {/* Zone 1: Single-line Brand Wordmark */}
          <button
            type="button"
            onClick={() => {
              setCategory('all');
              setSearchQuery('');
            }}
            className="text-xl font-editorial font-semibold tracking-tight text-[var(--paper-ink)] whitespace-nowrap shrink-0 text-left"
          >
            素页阅览
          </button>

          {/* Zone 2: 5 Clean Single-Line Nav Links */}
          <nav
            aria-label="文档分类"
            className="hidden lg:flex items-center gap-6 text-sm font-medium text-[var(--paper-muted)]"
          >
            {CATEGORIES.map((cat) => (
              <button
                key={cat.id}
                type="button"
                onClick={() => setCategory(cat.id)}
                className={`py-1 transition-colors whitespace-nowrap shrink-0 border-b-2 ${
                  category === cat.id
                    ? 'text-[var(--paper-ink)] border-[var(--paper-accent)]'
                    : 'border-transparent hover:text-[var(--paper-ink)]'
                }`}
              >
                {cat.label}
              </button>
            ))}
          </nav>

          {/* Zone 3: Single Primary Action CTA */}
          <div className="flex items-center shrink-0">
            <input
              ref={fileInputRef}
              type="file"
              multiple
              accept=".pdf,.epub,.mobi,.azw3,.azw,.prc,.docx,.xlsx,.xls,.csv,.tsv,.cbz,.md,.markdown,.txt,.log,.html,.htm,.json,.xml,.yaml,.yml,.js,.jsx,.ts,.tsx,.py,.java,.kt,.rs,.go,.css,.sql,.sh,.png,.jpg,.jpeg,.webp,.gif,.svg"
              className="hidden"
              onChange={(e) => {
                if (e.target.files && e.target.files.length > 0) {
                  onImportFiles(e.target.files);
                  e.target.value = '';
                }
              }}
            />
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              disabled={isImporting}
              className="min-h-[42px] px-4 py-2 rounded-lg bg-[var(--paper-accent)] text-[var(--paper-accent-ink)] text-xs sm:text-sm font-medium flex items-center gap-2 hover:opacity-90 disabled:opacity-50 transition-opacity whitespace-nowrap shrink-0"
            >
              <FolderOpen className="w-4 h-4" />
              {isImporting ? '正在解析...' : '导入本地文档'}
            </button>
          </div>
        </div>
      </header>

      {/* Main Bookshelf Content */}
      <main className="flex-1 max-w-7xl w-full mx-auto px-4 sm:px-8 py-8 pb-24">
        {/* Mobile Category Filter Strip */}
        <div className="flex lg:hidden items-center gap-2 overflow-x-auto pb-3 mb-4 border-b border-[var(--paper-border)]">
          {CATEGORIES.map((cat) => (
            <button
              key={cat.id}
              type="button"
              onClick={() => setCategory(cat.id)}
              className={`min-h-[40px] px-3 py-1.5 text-xs font-medium rounded-lg transition-colors whitespace-nowrap shrink-0 ${
                category === cat.id
                  ? 'bg-[var(--paper-surface)] text-[var(--paper-ink)]'
                  : 'text-[var(--paper-muted)]'
              }`}
            >
              {cat.label}
            </button>
          ))}
        </div>

        {/* Workspace Toolbar & Editorial Intro */}
        <section className="flex flex-col md:flex-row md:items-end justify-between gap-6 pb-6 border-b border-[var(--paper-border)]">
          <div className="max-w-2xl">
            <p className="text-xs text-[var(--paper-subtle)]">
              本地书库 · 支持 PDF / EPUB / MOBI / AZW3 / DOCX / XLSX / CBZ / Markdown / 代码与 TTS 听书
            </p>
            <h1 className="mt-1.5 text-2xl sm:text-3xl font-editorial font-semibold tracking-tight text-balance">
              案头书架与多格式文档阅览室
            </h1>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            {/* Search Input */}
            <div className="relative flex-1 sm:w-56">
              <Search className="w-4 h-4 text-[var(--paper-subtle)] absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="search"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="检索书名或格式..."
                className="w-full min-h-[42px] pl-9 pr-3 text-xs sm:text-sm rounded-lg border border-[var(--paper-border)] bg-[var(--paper-elevated)] text-[var(--paper-ink)] focus:outline-none focus:border-[var(--paper-accent)]"
              />
            </div>

            {/* Theme Segmented Control */}
            <div
              role="group"
              aria-label="阅读主题"
              className="flex items-center gap-0.5 p-1 rounded-lg border border-[var(--paper-border)] bg-[var(--paper-surface)]"
            >
              <button
                type="button"
                onClick={() => onThemeChange('day')}
                className={`min-h-[34px] px-2.5 text-xs rounded-md transition-colors flex items-center gap-1 whitespace-nowrap shrink-0 ${
                  theme === 'day'
                    ? 'bg-[var(--paper-elevated)] text-[var(--paper-ink)] shadow-sm font-medium'
                    : 'text-[var(--paper-muted)]'
                }`}
              >
                <Sun className="w-3.5 h-3.5" />
                纸白
              </button>
              <button
                type="button"
                onClick={() => onThemeChange('sepia')}
                className={`min-h-[34px] px-2.5 text-xs rounded-md transition-colors whitespace-nowrap shrink-0 ${
                  theme === 'sepia'
                    ? 'bg-[var(--paper-elevated)] text-[var(--paper-ink)] shadow-sm font-medium'
                    : 'text-[var(--paper-muted)]'
                }`}
              >
                羊皮纸
              </button>
              <button
                type="button"
                onClick={() => onThemeChange('night')}
                className={`min-h-[34px] px-2.5 text-xs rounded-md transition-colors flex items-center gap-1 whitespace-nowrap shrink-0 ${
                  theme === 'night'
                    ? 'bg-[var(--paper-elevated)] text-[var(--paper-ink)] shadow-sm font-medium'
                    : 'text-[var(--paper-muted)]'
                }`}
              >
                <Moon className="w-3.5 h-3.5" />
                夜间
              </button>
            </div>

            {/* View Toggle */}
            <div className="flex items-center gap-0.5 p-1 rounded-lg border border-[var(--paper-border)] bg-[var(--paper-surface)]">
              <button
                type="button"
                onClick={() => setViewLayout('grid')}
                className={`min-h-[34px] min-w-[34px] flex items-center justify-center rounded-md transition-colors ${
                  viewLayout === 'grid'
                    ? 'bg-[var(--paper-elevated)] text-[var(--paper-ink)] shadow-sm'
                    : 'text-[var(--paper-muted)]'
                }`}
                aria-label="网格视图"
              >
                <Grid2x2 className="w-4 h-4" />
              </button>
              <button
                type="button"
                onClick={() => setViewLayout('list')}
                className={`min-h-[34px] min-w-[34px] flex items-center justify-center rounded-md transition-colors ${
                  viewLayout === 'list'
                    ? 'bg-[var(--paper-elevated)] text-[var(--paper-ink)] shadow-sm'
                    : 'text-[var(--paper-muted)]'
                }`}
                aria-label="列表视图"
              >
                <List className="w-4 h-4" />
              </button>
            </div>
          </div>
        </section>

        {/* Dropzone & Import Error Alert */}
        {importError && (
          <div
            role="alert"
            className="mt-5 p-4 rounded-xl border border-red-300 dark:border-red-900/60 bg-red-50/70 dark:bg-red-950/30 text-sm text-red-800 dark:text-red-200"
          >
            {importError}
          </div>
        )}

        <div
          onClick={() => fileInputRef.current?.click()}
          role="button"
          tabIndex={0}
          onKeyDown={(e) => {
            if (e.key === 'Enter' || e.key === ' ') fileInputRef.current?.click();
          }}
          className={`mt-6 rounded-xl border border-dashed transition-colors cursor-pointer px-5 py-4 flex flex-col sm:flex-row items-center justify-between gap-3 ${
            isDragging
              ? 'border-[var(--paper-accent)] bg-[var(--paper-accent-soft)]'
              : 'border-[var(--paper-border)] bg-[var(--paper-surface)]/55 hover:border-[var(--paper-accent)]'
          }`}
        >
          <div className="flex items-center gap-3 text-sm">
            <Upload className="w-4 h-4 text-[var(--paper-accent)] shrink-0" />
            <span>
              将本地文件拖放至页面任意位置，或点击此处选择文件（所有解析均在本地完成，不上传服务器）
            </span>
          </div>
          <span className="text-xs text-[var(--paper-subtle)] whitespace-nowrap shrink-0 tabular-nums">
            共 {filteredBooks.length} 份文档
          </span>
        </div>

        {/* Books Grid / List */}
        {filteredBooks.length === 0 ? (
          <div className="py-20 text-center">
            <p className="text-base font-medium text-[var(--paper-ink)]">
              当前分类或搜索条件下暂无文档
            </p>
            <p className="mt-1.5 text-sm text-[var(--paper-muted)]">
              您可以切换全部分类，或直接导入本地文档开始阅读。
            </p>
            <button
              type="button"
              onClick={() => fileInputRef.current?.click()}
              className="mt-5 min-h-[44px] px-5 py-2 rounded-lg bg-[var(--paper-accent)] text-[var(--paper-accent-ink)] text-sm font-medium"
            >
              选择本地文件
            </button>
          </div>
        ) : viewLayout === 'grid' ? (
          <div className="mt-7 grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-5 gap-x-5 gap-y-8">
            {filteredBooks.map((book) => (
              <div key={book.id} className="group flex flex-col">
                <div
                  onClick={() => onOpenBook(book)}
                  role="button"
                  tabIndex={0}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' || e.key === ' ') onOpenBook(book);
                  }}
                  className="relative aspect-[3/4] w-full rounded-xl overflow-hidden border border-[var(--paper-border)] bg-[var(--paper-elevated)] cursor-pointer transition-shadow hover:shadow-md"
                >
                  <BookplateCover book={book} />
                  {/* Hairline Reading Progress Bar */}
                  <div className="absolute bottom-0 left-0 right-0 h-1 bg-[var(--paper-border)]/70">
                    <div
                      className="h-full bg-[var(--paper-accent)] transition-all"
                      style={{ width: `${Math.min(100, Math.max(0, book.progress))}%` }}
                    />
                  </div>
                </div>

                <div className="mt-3 flex items-start justify-between gap-2">
                  <button
                    type="button"
                    onClick={() => onOpenBook(book)}
                    className="text-left min-w-0 flex-1"
                  >
                    <h3 className="text-sm font-medium leading-snug text-[var(--paper-ink)] line-clamp-2 group-hover:text-[var(--paper-accent)] transition-colors">
                      {book.title}
                    </h3>
                    <div className="mt-1 flex items-center gap-1.5 text-xs text-[var(--paper-subtle)] tabular-nums truncate">
                      <span>{formatLabel(book.format, book.extension)}</span>
                      <span aria-hidden="true">·</span>
                      <span>{formatFileSize(book.fileSize)}</span>
                      <span aria-hidden="true">·</span>
                      <span>{book.progress}%</span>
                    </div>
                  </button>

                  {!book.isSample && (
                    <div className="shrink-0">
                      {confirmDeleteId === book.id ? (
                        <button
                          type="button"
                          onClick={() => {
                            onDeleteBook(book.id);
                            setConfirmDeleteId(null);
                          }}
                          className="min-h-[32px] px-2 text-[11px] font-medium text-red-700 dark:text-red-300 bg-red-100 dark:bg-red-950/60 rounded"
                        >
                          确认移除
                        </button>
                      ) : (
                        <button
                          type="button"
                          onClick={() => setConfirmDeleteId(book.id)}
                          className="min-h-[36px] min-w-[36px] flex items-center justify-center rounded-lg text-[var(--paper-subtle)] hover:text-red-600 hover:bg-[var(--paper-surface)] transition-colors"
                          aria-label={`移除 ${book.title}`}
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      )}
                    </div>
                  )}
                </div>
              </div>
            ))}
          </div>
        ) : (
          <div className="mt-6 divide-y divide-[var(--paper-border)] border-t border-b border-[var(--paper-border)]">
            {filteredBooks.map((book) => (
              <div
                key={book.id}
                className="py-3.5 px-2 flex items-center justify-between gap-4 hover:bg-[var(--paper-surface)]/45 transition-colors"
              >
                <button
                  type="button"
                  onClick={() => onOpenBook(book)}
                  className="flex items-center gap-4 min-w-0 flex-1 text-left"
                >
                  <div className="w-11 h-14 rounded border border-[var(--paper-border)] overflow-hidden shrink-0">
                    <BookplateCover book={book} />
                  </div>
                  <div className="min-w-0 flex-1">
                    <h3 className="text-sm sm:text-base font-medium text-[var(--paper-ink)] truncate">
                      {book.title}
                    </h3>
                    <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-[var(--paper-subtle)] tabular-nums">
                      <span>{book.author}</span>
                      <span aria-hidden="true">·</span>
                      <span>{formatLabel(book.format, book.extension)}</span>
                      <span aria-hidden="true">·</span>
                      <span>{formatFileSize(book.fileSize)}</span>
                      <span aria-hidden="true">·</span>
                      <span>更新于 {formatDateShort(book.lastReadAt || book.addedAt)}</span>
                    </div>
                  </div>
                </button>

                <div className="flex items-center gap-4 shrink-0">
                  <div className="hidden sm:flex items-center gap-2 w-28">
                    <div className="flex-1 h-1.5 rounded-full bg-[var(--paper-border)] overflow-hidden">
                      <div
                        className="h-full bg-[var(--paper-accent)]"
                        style={{ width: `${book.progress}%` }}
                      />
                    </div>
                    <span className="text-xs tabular-nums text-[var(--paper-muted)] w-9 text-right">
                      {book.progress}%
                    </span>
                  </div>

                  {!book.isSample && (
                    <button
                      type="button"
                      onClick={() => {
                        if (confirmDeleteId === book.id) {
                          onDeleteBook(book.id);
                          setConfirmDeleteId(null);
                        } else {
                          setConfirmDeleteId(book.id);
                        }
                      }}
                      className="min-h-[40px] px-2.5 rounded-lg text-xs text-[var(--paper-subtle)] hover:text-red-600 hover:bg-[var(--paper-surface)] transition-colors"
                    >
                      {confirmDeleteId === book.id ? '确认删除' : '移除'}
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        )}
      </main>

      {/* Quiet Editorial Footer with Native Android & GitHub CI Reference */}
      <footer className="border-t border-[var(--paper-border)] bg-[var(--paper-surface)]/45">
        <div className="max-w-7xl mx-auto px-4 sm:px-8 py-5 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3 text-xs text-[var(--paper-muted)]">
          <span>素页阅览 · 本地文档解析与听书工作台</span>
          <button
            type="button"
            onClick={onOpenAndroidModal}
            className="min-h-[40px] px-3 py-1.5 rounded-lg border border-[var(--paper-border)] bg-[var(--paper-elevated)] text-[var(--paper-ink)] hover:border-[var(--paper-accent)] transition-colors flex items-center gap-2 whitespace-nowrap shrink-0"
          >
            <Smartphone className="w-3.5 h-3.5 text-[var(--paper-accent)]" />
            原生 Android 工程与 GitHub APK 构建说明
          </button>
        </div>
      </footer>
    </div>
  );
}
