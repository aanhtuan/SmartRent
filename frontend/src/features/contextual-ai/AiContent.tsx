import { Fragment, type ReactNode } from 'react';

import { readableAiText } from './aiText';

function inline(text: string): ReactNode[] {
  const tokens = text.split(/(\*\*[^*]+\*\*|__[^_]+__|`[^`]+`|!?\[[^\]]*\]\([^)]*\))/g);
  return tokens.map((token, index) => {
    if (/^(\*\*|__)/.test(token)) return <strong key={index} className="font-semibold text-ink">{token.slice(2, -2)}</strong>;
    if (token.startsWith('`') && token.endsWith('`')) return <code key={index} className="rounded bg-surface-subtle px-1 text-[0.9em]">{token.slice(1, -1)}</code>;
    const link = token.match(/^!?\[([^\]]*)\]\([^)]*\)$/);
    // Links are provided separately by backend-checked references, never model text.
    return <Fragment key={index}>{link ? link[1] : token}</Fragment>;
  });
}

const listItem = (line: string) => line.match(/^\s*(?:[-*+] |(\d+)[.)] )(.*)$/);
const tableCells = (line: string) => line.trim().replace(/^\||\|$/g, '').split('|').map(cell => cell.trim());
const tableDivider = (line: string) => /^\s*\|?\s*:?-{3,}:?\s*(?:\|\s*:?-{3,}:?\s*)+\|?\s*$/.test(line);

/** A small, deliberately limited rich-text renderer. Everything else stays escaped text. */
export function AiContent({ text, literal = false }: { text: string; literal?: boolean }) {
  if (literal) return <div className="max-w-prose whitespace-pre-wrap text-base leading-7 text-ink [overflow-wrap:anywhere]">{text}</div>;
  const lines = readableAiText(text).replace(/\r\n?/g, '\n').split('\n');
  const blocks: ReactNode[] = [];
  for (let index = 0; index < lines.length;) {
    const line = lines[index];
    if (!line.trim() || /^\s*(?:---+|\*\*\*+)\s*$/.test(line)) { index++; continue; }
    if (/^\s*```/.test(line)) {
      const code: string[] = []; index++;
      while (index < lines.length && !/^\s*```/.test(lines[index])) code.push(lines[index++]);
      index++;
      blocks.push(<pre key={index} className="max-w-full whitespace-pre-wrap rounded-control bg-surface-subtle p-3 font-mono text-sm leading-6 [overflow-wrap:anywhere]">{code.join('\n')}</pre>);
      continue;
    }
    if (/^\s*#{1,6}\s+/.test(line)) {
      blocks.push(<h4 key={index} className="pt-2 font-semibold text-ink">{inline(line.replace(/^\s*#{1,6}\s+/, ''))}</h4>); index++; continue;
    }
    if (index + 1 < lines.length && line.includes('|') && tableDivider(lines[index + 1])) {
      const headers = tableCells(line); const rows: string[][] = []; index += 2;
      while (index < lines.length && lines[index].includes('|') && lines[index].trim()) rows.push(tableCells(lines[index++]));
      blocks.push(<div key={index} role="region" aria-label="Bảng trong phản hồi AI" tabIndex={0} className="max-w-full overflow-x-auto rounded-control border border-border">
        <table className="w-full text-left text-sm leading-6"><thead className="bg-surface-subtle"><tr>{headers.map((header, i) => <th key={i} scope="col" className="px-3 py-2 font-semibold">{inline(header)}</th>)}</tr></thead>
          <tbody>{rows.map((row, i) => <tr key={i} className="border-t border-border">{headers.map((_, j) => <td key={j} className="min-w-28 px-3 py-2 align-top">{inline(row[j] ?? '')}</td>)}</tr>)}</tbody></table>
      </div>); continue;
    }
    const item = listItem(line);
    if (item) {
      const ordered = !!item[1]; const items: ReactNode[] = []; const start = Number(item[1] ?? 1);
      while (index < lines.length) {
        const next = listItem(lines[index]);
        if (!next || !!next[1] !== ordered) break;
        items.push(<li key={index} className="pl-1">{inline(next[2])}</li>); index++;
      }
      blocks.push(ordered ? <ol key={index} start={start} className="list-decimal space-y-2 pl-5">{items}</ol> : <ul key={index} className="list-disc space-y-2 pl-5">{items}</ul>); continue;
    }
    const paragraph: string[] = [line]; index++;
    while (index < lines.length && lines[index].trim() && !listItem(lines[index]) && !/^\s*(?:#{1,6}\s|```)/.test(lines[index]) && !(index + 1 < lines.length && tableDivider(lines[index + 1]))) paragraph.push(lines[index++]);
    blocks.push(<p key={index} className="whitespace-pre-line">{inline(paragraph.join('\n'))}</p>);
  }
  return <div className="min-w-0 max-w-prose space-y-3 text-base leading-7 text-ink [overflow-wrap:anywhere]">{blocks}</div>;
}

export function AiList({ items, ordered = false }: { items: string[]; ordered?: boolean }) {
  if (!items.length) return null;
  const Tag = ordered ? 'ol' : 'ul';
  return <Tag className={`${ordered ? 'list-decimal' : 'list-disc'} min-w-0 space-y-3 pl-5 marker:text-ink-secondary`}>
    {items.map((item, index) => <li key={index} className="pl-1"><AiContent text={item} /></li>)}
  </Tag>;
}
