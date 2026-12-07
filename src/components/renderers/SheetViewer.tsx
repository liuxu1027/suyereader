import { useMemo, useState } from 'react';
import { Search } from 'lucide-react';
import type { SheetData } from '../../types/reader';

interface SheetViewerProps {
  sheets: SheetData[];
  activeSheetIndex: number;
  onSheetChange: (index: number) => void;
}

export function SheetViewer({ sheets, activeSheetIndex, onSheetChange }: SheetViewerProps) {
  const [filterQuery, setFilterQuery] = useState('');
  const currentSheet = sheets[activeSheetIndex] || sheets[0];

  const filteredRows = useMemo(() => {
    if (!currentSheet) return [];
    const q = filterQuery.trim().toLowerCase();
    if (!q) return currentSheet.rows;
    return currentSheet.rows.filter((row) =>
      row.some((cell) => cell.toLowerCase().includes(q))
    );
  }, [currentSheet, filterQuery]);

  if (!currentSheet) {
    return (
      <div className="p-12 text-center text-sm text-[var(--paper-muted)]">
        表格内容为空。
      </div>
    );
  }

  return (
    <div className="max-w-6xl mx-auto px-4 sm:px-8 py-6 pb-28">
      <div className="flex flex-wrap items-center justify-between gap-4 mb-5">
        {/* Sheet Tabs */}
        <div className="flex items-center gap-1.5 overflow-x-auto pb-1">
          {sheets.map((sheet, idx) => (
            <button
              key={sheet.name + idx}
              type="button"
              onClick={() => onSheetChange(idx)}
              className={`min-h-[40px] px-3.5 py-1.5 text-xs font-medium rounded-lg transition-colors whitespace-nowrap shrink-0 ${
                idx === activeSheetIndex
                  ? 'bg-[var(--paper-accent)] text-[var(--paper-accent-ink)]'
                  : 'bg-[var(--paper-surface)] text-[var(--paper-muted)] hover:text-[var(--paper-ink)]'
              }`}
            >
              {sheet.name}
            </button>
          ))}
        </div>

        {/* Table Quick Filter & Row Count */}
        <div className="flex items-center gap-3 w-full sm:w-auto">
          <div className="relative flex-1 sm:w-64">
            <Search className="w-4 h-4 text-[var(--paper-subtle)] absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="search"
              value={filterQuery}
              onChange={(e) => setFilterQuery(e.target.value)}
              placeholder="筛选表格行内容..."
              className="w-full min-h-[40px] pl-9 pr-3 text-xs rounded-lg border border-[var(--paper-border)] bg-[var(--paper-elevated)] text-[var(--paper-ink)] focus:outline-none focus:border-[var(--paper-accent)]"
            />
          </div>
          <span className="text-xs tabular-nums text-[var(--paper-muted)] whitespace-nowrap shrink-0">
            共 {filteredRows.length} 行
          </span>
        </div>
      </div>

      <div className="overflow-x-auto rounded-xl border border-[var(--paper-border)] bg-[var(--paper-elevated)]">
        <table className="w-full border-collapse text-sm tabular-nums">
          <thead>
            <tr className="bg-[var(--paper-surface)] border-b border-[var(--paper-border)]">
              <th className="py-2.5 px-3 text-left text-xs font-medium text-[var(--paper-subtle)] w-12">
                #
              </th>
              {currentSheet.headers.map((header, hIdx) => (
                <th
                  key={hIdx}
                  className="py-2.5 px-3.5 text-left text-xs font-semibold text-[var(--paper-ink)] whitespace-nowrap"
                >
                  {header || `列 ${hIdx + 1}`}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {filteredRows.length === 0 ? (
              <tr>
                <td
                  colSpan={currentSheet.headers.length + 1}
                  className="py-10 text-center text-sm text-[var(--paper-muted)]"
                >
                  未找到匹配的数据行
                </td>
              </tr>
            ) : (
              filteredRows.map((row, rIdx) => (
                <tr
                  key={rIdx}
                  className="border-b border-[var(--paper-border)] last:border-b-0 hover:bg-[var(--paper-surface)]/55 transition-colors"
                >
                  <td className="py-2.5 px-3 text-xs text-[var(--paper-subtle)]">
                    {rIdx + 1}
                  </td>
                  {currentSheet.headers.map((_, cIdx) => {
                    const val = row[cIdx] ?? '';
                    const isNumeric = /^[-+]?[\d,.]+%?$/.test(val.trim());
                    return (
                      <td
                        key={cIdx}
                        className={`py-2.5 px-3.5 text-[var(--paper-ink)] ${
                          isNumeric ? 'text-right font-code text-[13px]' : ''
                        }`}
                      >
                        {val}
                      </td>
                    );
                  })}
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
