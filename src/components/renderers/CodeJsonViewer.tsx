import { useState } from 'react';
import { Check, ChevronDown, ChevronRight, Copy, WrapText } from 'lucide-react';

interface JsonNodeProps {
  name?: string;
  value: unknown;
  depth?: number;
}

function JsonNode({ name, value, depth = 0 }: JsonNodeProps) {
  const [expanded, setExpanded] = useState(depth < 2);
  const isObject = value !== null && typeof value === 'object';

  if (!isObject) {
    const colorClass =
      typeof value === 'string'
        ? 'text-emerald-700 dark:text-emerald-400'
        : typeof value === 'number'
        ? 'text-amber-700 dark:text-amber-400'
        : typeof value === 'boolean'
        ? 'text-sky-700 dark:text-sky-400'
        : 'text-[var(--paper-subtle)]';

    return (
      <div className="py-0.5 pl-5 font-code text-[13px] leading-relaxed">
        {name !== undefined && (
          <span className="text-[var(--paper-muted)]">"{name}": </span>
        )}
        <span className={colorClass}>
          {typeof value === 'string' ? `"${value}"` : String(value)}
        </span>
      </div>
    );
  }

  const isArray = Array.isArray(value);
  const entries = isArray
    ? value.map((v, i) => [String(i), v] as const)
    : Object.entries(value as Record<string, unknown>);

  return (
    <div className="font-code text-[13px] leading-relaxed">
      <button
        type="button"
        onClick={() => setExpanded((e) => !e)}
        className="flex items-center gap-1 py-0.5 px-1 rounded hover:bg-[var(--paper-surface)] text-left"
      >
        {expanded ? (
          <ChevronDown className="w-3.5 h-3.5 text-[var(--paper-subtle)] shrink-0" />
        ) : (
          <ChevronRight className="w-3.5 h-3.5 text-[var(--paper-subtle)] shrink-0" />
        )}
        {name !== undefined && (
          <span className="text-[var(--paper-ink)] font-medium">"{name}": </span>
        )}
        <span className="text-[var(--paper-subtle)]">
          {isArray ? `[${entries.length}]` : `{${entries.length}}`}
        </span>
      </button>
      {expanded && (
        <div className="pl-4 border-l border-[var(--paper-border)] ml-2">
          {entries.map(([k, v]) => (
            <JsonNode key={k} name={isArray ? undefined : k} value={v} depth={depth + 1} />
          ))}
        </div>
      )}
    </div>
  );
}

interface CodeJsonViewerProps {
  raw: string;
  language: string;
  jsonTree?: unknown;
  fontSize: number;
}

export function CodeJsonViewer({
  raw,
  language,
  jsonTree,
  fontSize,
}: CodeJsonViewerProps) {
  const [viewMode, setViewMode] = useState<'tree' | 'raw'>(
    jsonTree !== undefined ? 'tree' : 'raw'
  );
  const [wrapLines, setWrapLines] = useState(true);
  const [copied, setCopied] = useState(false);

  const lines = raw.replace(/\r\n/g, '\n').split('\n');

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(raw);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // ignore
    }
  };

  return (
    <div className="max-w-5xl mx-auto px-4 sm:px-8 py-6 pb-28">
      <div className="flex flex-wrap items-center justify-between gap-3 mb-4">
        <div className="flex items-center gap-2 text-xs text-[var(--paper-muted)]">
          <span className="uppercase font-code font-medium text-[var(--paper-ink)]">
            {language}
          </span>
          <span aria-hidden="true">·</span>
          <span className="tabular-nums">{lines.length} 行</span>
        </div>

        <div className="flex items-center gap-2">
          {jsonTree !== undefined && (
            <div className="flex items-center gap-1 p-1 rounded-lg bg-[var(--paper-surface)] border border-[var(--paper-border)]">
              <button
                type="button"
                onClick={() => setViewMode('tree')}
                className={`min-h-[34px] px-3 py-1 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                  viewMode === 'tree'
                    ? 'bg-[var(--paper-elevated)] text-[var(--paper-ink)] shadow-sm'
                    : 'text-[var(--paper-muted)]'
                }`}
              >
                结构树
              </button>
              <button
                type="button"
                onClick={() => setViewMode('raw')}
                className={`min-h-[34px] px-3 py-1 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 ${
                  viewMode === 'raw'
                    ? 'bg-[var(--paper-elevated)] text-[var(--paper-ink)] shadow-sm'
                    : 'text-[var(--paper-muted)]'
                }`}
              >
                源码
              </button>
            </div>
          )}

          {viewMode === 'raw' && (
            <button
              type="button"
              onClick={() => setWrapLines((w) => !w)}
              className={`min-h-[40px] px-3 py-1.5 text-xs font-medium rounded-lg border transition-colors flex items-center gap-1.5 whitespace-nowrap shrink-0 ${
                wrapLines
                  ? 'border-[var(--paper-accent)] bg-[var(--paper-accent-soft)] text-[var(--paper-accent)]'
                  : 'border-[var(--paper-border)] bg-[var(--paper-elevated)] text-[var(--paper-muted)]'
              }`}
            >
              <WrapText className="w-3.5 h-3.5" />
              自动换行
            </button>
          )}

          <button
            type="button"
            onClick={handleCopy}
            className="min-h-[40px] px-3 py-1.5 text-xs font-medium rounded-lg border border-[var(--paper-border)] bg-[var(--paper-elevated)] text-[var(--paper-ink)] hover:border-[var(--paper-accent)] transition-colors flex items-center gap-1.5 whitespace-nowrap shrink-0"
          >
            {copied ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
            {copied ? '已复制' : '复制全文'}
          </button>
        </div>
      </div>

      {viewMode === 'tree' && jsonTree !== undefined ? (
        <div className="p-5 rounded-xl border border-[var(--paper-border)] bg-[var(--paper-code-bg)] overflow-x-auto">
          <JsonNode value={jsonTree} depth={0} />
        </div>
      ) : (
        <div className="rounded-xl border border-[var(--paper-border)] bg-[var(--paper-code-bg)] overflow-x-auto">
          <div className="py-4 font-code" style={{ fontSize: `${Math.max(12, fontSize - 4)}px` }}>
            {lines.map((line, i) => (
              <div key={i} className="flex hover:bg-[var(--paper-surface)]/50 px-4">
                <span className="w-12 shrink-0 select-none text-right pr-4 text-[var(--paper-subtle)] tabular-nums">
                  {i + 1}
                </span>
                <span
                  className={`flex-1 text-[var(--paper-ink)] ${
                    wrapLines ? 'whitespace-pre-wrap break-all' : 'whitespace-pre'
                  }`}
                >
                  {line || ' '}
                </span>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  );
}
