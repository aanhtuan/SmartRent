import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { useAuth } from '../../shared/context/AuthContext';
import { apiClient } from '../../shared/api/client';
import { Button } from '../../shared/components/ui';
import { useTransientAi } from './useTransientAi';
import { aiStatusMessage } from './aiStatusMessage';
import { AiContent, AiList } from './AiContent';
import { AiFeedback, AiLoading } from './AiFeedback';
import { formatDate } from '../../shared/utils/format';
import { ArrowUpRight } from 'lucide-react';

interface InboxPreview {
  state: string; summary: string; missing_information: string[]; next_steps: string[];
  items: { key: string; title: string; source_type: string; source_id: string; due_date: string; url: string }[];
  counts: Record<string, number>; total: number; analyzed: number;
  source_version: string; context_is_partial: boolean; expires_at: string;
}
const groups: Record<string, string> = { invoice: 'Hóa đơn', contract: 'Hợp đồng', maintenance_request: 'Sửa chữa', coordination: 'Trao đổi và lịch hẹn' };

export function WorkInboxAiPanel({ sourceVersion }: { sourceVersion: string }) {
  const { user } = useAuth();
  const caps = useQuery({ queryKey: ['runtime-capabilities', user?.id], queryFn: () => apiClient<{ ai_enabled: boolean }>('/api/runtime-capabilities') });
  const source = useQuery({ queryKey: ['work-inbox-ai-source', user?.id], enabled: user?.role === 'LANDLORD', refetchInterval: 30000,
    queryFn: () => apiClient('/api/work-inbox', { params: { page: 1, page_size: 20 } }) });
  const preview = useTransientAi<InboxPreview>(JSON.stringify([user?.id, sourceVersion, source.data]));
  if (user?.role !== 'LANDLORD' || !caps.data?.ai_enabled) return null;
  const result = source.isError ? undefined : preview.data;
  return <section aria-label="Tóm tắt công việc bằng AI" className="min-w-0 space-y-4 border-t border-border p-4 sm:p-5">
    <div className="flex flex-col items-start justify-between gap-3 sm:flex-row sm:items-center">
      <div className="space-y-1"><h3 className="font-semibold text-primary">AI hỗ trợ rà soát công việc</h3><p className="max-w-prose text-sm leading-6 text-ink-secondary">Tóm tắt các việc cần theo dõi. Mở từng hồ sơ để kiểm tra và xử lý.</p></div>
      <Button variant="outline" className="w-full shrink-0 sm:w-auto" disabled={preview.coolingDown || source.isPending || source.isError} isLoading={preview.busy} onClick={() => preview.run(signal => apiClient<InboxPreview>('/api/work-inbox/ai-preview', { method: 'POST', body: '{}', signal }))}>Tóm tắt công việc</Button>
    </div>
    {preview.busy && <AiLoading />}
    {source.isError && <AiFeedback>Chưa tải được nguồn công việc. Vui lòng tải lại trang trước khi phân tích.</AiFeedback>}
    {preview.coolingDown && !result && <AiFeedback>Vui lòng chờ một phút trước khi gọi AI tiếp.</AiFeedback>}
    {preview.error && <AiFeedback error>Chưa thể lấy kết quả AI. Vui lòng thử lại sau; danh sách công việc vẫn dùng được.</AiFeedback>}
    {result && <div className="min-w-0 space-y-6 border-t border-border pt-5">
      <div className="space-y-3">
        <p className="text-sm leading-6 text-ink-secondary">Đã đưa <strong className="font-semibold text-ink">{result.analyzed}/{result.total} việc</strong> vào ngữ cảnh. {result.context_is_partial ? 'Đây là một phần danh sách, không phải toàn bộ công việc.' : ''}</p>
        <dl className="flex flex-wrap gap-x-6 gap-y-2">{Object.entries(result.counts).map(([group, count]) => <div key={group} className="flex gap-2 text-sm"><dt className="text-ink-secondary">{groups[group] ?? group}</dt><dd className="font-semibold tabular-nums">{count}</dd></div>)}</dl>
      </div>
      {result.state === 'AVAILABLE' ? <>
        <section className="space-y-3"><h4 className="font-semibold">Nhận định của AI</h4><AiContent text={result.summary} /></section>
        {!!result.next_steps.length && <section className="space-y-3"><h4 className="font-semibold">Bước nên kiểm tra</h4><AiList items={result.next_steps} ordered /></section>}
        {!!result.missing_information.length && <section className="space-y-3"><h4 className="font-semibold">Thông tin cần bổ sung</h4><AiList items={result.missing_information} /></section>}
      </> : <AiFeedback>{aiStatusMessage(result.state)}</AiFeedback>}
      {!!result.items.length && <details className="border-y border-border py-1">
        <summary className="min-h-11 py-3 text-sm font-medium">Hồ sơ được tham chiếu ({result.items.length})</summary>
        <ol className="divide-y divide-border">{result.items.map(item => <li key={item.key} className="min-w-0 py-3">
          <Link className="text-link inline-flex min-h-11 max-w-full items-center gap-2 [overflow-wrap:anywhere]" to={`/cases/${item.source_type}/${item.source_id}`}>{item.title}<ArrowUpRight className="h-4 w-4 shrink-0" aria-hidden="true" /></Link>
          <p className="text-sm text-ink-secondary">Mốc theo dõi {formatDate(item.due_date)}</p>
        </li>)}</ol>
      </details>}
      <a href="#work-inbox-list" className="text-link inline-flex min-h-11 items-center text-sm">Xem danh sách công việc và chuyển trang</a>
    </div>}
  </section>;
}
