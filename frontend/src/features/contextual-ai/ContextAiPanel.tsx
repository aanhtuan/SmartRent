import { useState } from 'react';
import { ArrowUpRight, FileText, MessageSquareText } from 'lucide-react';
import { AiContent, AiList } from './AiContent';
import { draftAiText } from './aiText';
import { AiFeedback, AiLoading } from './AiFeedback';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { apiClient } from '../../shared/api/client';
import { useAuth } from '../../shared/context/AuthContext';
import { Button, Textarea } from '../../shared/components/ui';
import { useTransientAi } from './useTransientAi';
import { aiStatusMessage } from './aiStatusMessage';

export type CaseKind = 'invoice' | 'contract' | 'maintenance_request';
export interface ContextPreview {
  state: string; facts: string; summary: string; suggestion: string;
  missing_information: string[]; next_steps: string[]; requires_more_information?: boolean;
  fact_items: { id: string; label: string; value: string; source_type: CaseKind; source_id: string }[];
  citations: { kind: string; id: string; quote: string; source_type?: CaseKind }[];
  source_version: string; context_is_partial: boolean; model: string; expires_at: string;
}
const labels = { invoice: 'Giải thích hóa đơn', contract: 'Giải thích điều khoản', maintenance_request: 'Tóm tắt tình trạng sửa chữa' };

export function ContextAiPanel({ type, id, sourceVersion, onDraft }: {
  type: CaseKind; id: string; sourceVersion: string; watchSource?: boolean; onDraft?: (draft: string) => void;
}) {
  const { user } = useAuth();
  const [question, setQuestion] = useState('');
  const caps = useQuery({ queryKey: ['runtime-capabilities', user?.id], queryFn: () => apiClient<{ ai_enabled: boolean }>('/api/runtime-capabilities') });
  const watched = useQuery({ queryKey: ['context-ai-source', user?.id, type, id], enabled: !!caps.data?.ai_enabled,
    retry: false, refetchInterval: 15000, queryFn: () => apiClient<{ source_version: string }>(`/api/cases/${type}/${id}/ai-source`) });
  const scope = JSON.stringify([user?.id, type, id, sourceVersion, question, watched.data?.source_version, watched.isError]);
  const preview = useTransientAi<ContextPreview>(scope);
  const ask = (purpose: string, prompt: string) => preview.run(signal => apiClient<ContextPreview>(`/api/cases/${type}/${id}/ai-preview`, {
    method: 'POST', signal, body: JSON.stringify({ purpose, question: prompt }),
  }));
  if (!caps.data?.ai_enabled) return null;
  const result = watched.isError ? undefined : preview.data;
  const sourceUnavailable = watched.isPending || watched.isError;
  const disabled = sourceUnavailable || preview.busy || preview.coolingDown;
  return <section aria-label="Trợ lý AI theo hồ sơ" className="min-w-0 space-y-5 rounded-card border border-border bg-surface p-4 sm:p-6">
    <header className="space-y-2">
      <h2 className="text-lg font-semibold text-primary">Trợ lý AI trên hồ sơ</h2>
      <p className="max-w-prose text-sm leading-6 text-ink-secondary">Giải thích thông tin và soạn phản hồi từ hồ sơ bạn được quyền xem. Bạn kiểm tra kết quả trước khi sử dụng.</p>
    </header>
    <div className="flex flex-col gap-2 sm:flex-row sm:flex-wrap" aria-label="Chọn nội dung AI hỗ trợ">
      <Button disabled={disabled} onClick={() => ask(type === 'maintenance_request' ? 'SUMMARY' : 'EXPLAIN', labels[type])}>{labels[type]}</Button>
      {type === 'invoice' && <Button variant="outline" disabled={disabled} onClick={() => ask('EXPLAIN', 'Vì sao hóa đơn thay đổi so với đúng tháng liền trước? Phân biệt lượng dùng, đơn giá và điều chỉnh; chỉ nói điều có dữ liệu.')}>Vì sao thay đổi so với tháng trước?</Button>}
      {type === 'contract' && <><Button variant="outline" disabled={disabled} onClick={() => ask('EXPLAIN', 'So sánh hợp đồng cũ và hợp đồng kế tiếp, trích đúng điều khoản đã thay đổi.')}>So sánh hợp đồng kế tiếp</Button><Button variant="outline" disabled={disabled} onClick={() => ask('EXPLAIN', 'Giải thích phương án cọc, phân biệt đề xuất, xác nhận và giao dịch đã thực hiện.')}>Giải thích phương án cọc</Button></>}
      {onDraft && <Button variant="outline" disabled={disabled} onClick={() => ask('DRAFT_REPLY', 'Soạn câu hỏi hoặc phản hồi phù hợp vai trò của tôi để làm rõ hồ sơ; không xác nhận đã trả tiền hay đồng ý thay tôi.')}>Soạn phản hồi</Button>}
    </div>
    <form className="space-y-3 border-t border-border pt-5" onSubmit={event => { event.preventDefault(); if (!disabled && question.trim()) void ask('EXPLAIN', question); }}>
      <Textarea label="Câu hỏi cho trợ lý" placeholder="Nhập khoản phí hoặc điều khoản bạn muốn làm rõ…" rows={2} value={question} onChange={event => setQuestion(event.target.value)} maxLength={2000} />
      <Button type="submit" variant="outline" isLoading={preview.busy} disabled={sourceUnavailable || !question.trim() || preview.coolingDown}>Xem gợi ý AI</Button>
    </form>
    {watched.isError && <AiFeedback>Không đối chiếu được phiên bản nguồn. Vui lòng tải lại hồ sơ; thao tác thủ công vẫn dùng được.</AiFeedback>}
    {preview.busy && <AiLoading />}
    {preview.coolingDown && !result && <AiFeedback>Đã chạm giới hạn AI. Vui lòng chờ một phút trước khi thử lại.</AiFeedback>}
    {preview.error && <AiFeedback error>Chưa thể lấy kết quả AI. Vui lòng thử lại sau; nội dung bạn nhập vẫn được giữ và thao tác thủ công vẫn dùng được.</AiFeedback>}
    {result && <div className="min-w-0 space-y-6 border-t border-border pt-5" aria-label="Kết quả phân tích AI">
      {result.state === 'AVAILABLE' ? <>
        <section className="space-y-3">
          <h3 className="font-semibold text-ink">Giải thích của AI</h3>
          <AiContent text={result.summary} />
          <p className="text-sm leading-6 text-ink-secondary">Đây là nhận định AI. Đối chiếu dữ kiện và nguồn bên dưới trước khi sử dụng.</p>
        </section>
        {result.requires_more_information && <AiFeedback>Cần thêm thông tin để kết luận chắc chắn hơn.</AiFeedback>}
        {(!!result.missing_information?.length || !!result.next_steps?.length) && <div className="grid min-w-0 gap-6 border-t border-border pt-5 lg:grid-cols-2">
          {!!result.missing_information?.length && <section className="min-w-0 space-y-3"><h3 className="font-semibold">Thông tin cần bổ sung</h3><AiList items={result.missing_information} /></section>}
          {!!result.next_steps?.length && <section className="min-w-0 space-y-3"><h3 className="font-semibold">Bước nên kiểm tra</h3><AiList items={result.next_steps} ordered /></section>}
        </div>}
      </> : <AiFeedback>{aiStatusMessage(result.state)}</AiFeedback>}
      <details className="group border-y border-border py-1">
        <summary className="flex min-h-11 cursor-pointer items-center justify-between gap-3 py-2 font-medium text-ink">
          <span className="flex items-center gap-2"><FileText className="h-4 w-4 shrink-0 text-ink-secondary" aria-hidden="true" /><span>Dữ kiện từ hệ thống</span></span>
          <span className="shrink-0 text-sm font-normal text-ink-secondary group-open:hidden">Xem đối chiếu</span>
        </summary>
        <div className="space-y-5 pb-4 pt-2">
          <AiContent text={result.facts} literal />
          {!!result.fact_items?.length && <dl className="grid min-w-0 gap-x-6 sm:grid-cols-2">{result.fact_items.map(fact => <div key={fact.id} className="min-w-0 space-y-1 border-t border-border py-3">
            <dt className="text-sm leading-6 text-ink-secondary [overflow-wrap:anywhere]">{fact.label}</dt>
            <dd className="flex min-w-0 items-start justify-between gap-3"><span className="min-w-0 whitespace-pre-wrap font-medium tabular-nums [overflow-wrap:anywhere]">{fact.value}</span><Link className="text-link inline-flex min-h-11 shrink-0 items-center text-sm" to={`/cases/${fact.source_type}/${fact.source_id}`}>Nguồn<ArrowUpRight className="ml-1 h-3 w-3" aria-hidden="true" /></Link></dd>
          </div>)}</dl>}
        </div>
      </details>
      {result.state === 'AVAILABLE' && !!result.citations?.length && <section className="space-y-4">
        <h3 className="font-semibold">Nguồn đối chiếu</h3>
        {result.citations.map((source, i) => <blockquote key={i} className="min-w-0 space-y-2 border-l border-border pl-4">
          <p className="text-sm leading-6 text-ink-secondary">{source.kind === 'conversation' ? 'Trao đổi do hai bên cung cấp; chưa phải xác nhận tài chính' : source.kind === 'record' ? 'Dữ kiện hệ thống' : 'Trích điều khoản gốc'}</p>
          <AiContent text={source.quote} literal />
          {source.kind === 'record' && source.source_type && <Link className="text-link inline-flex min-h-11 items-center text-sm" to={`/cases/${source.source_type}/${source.id}`}>Mở dữ kiện nguồn<ArrowUpRight className="ml-1 h-4 w-4" aria-hidden="true" /></Link>}
          {source.kind === 'contract_terms' && <Link className="text-link inline-flex min-h-11 items-center text-sm" to={`/cases/contract/${source.id}`}>Mở hợp đồng nguồn<ArrowUpRight className="ml-1 h-4 w-4" aria-hidden="true" /></Link>}
        </blockquote>)}
      </section>}
      {result.state === 'AVAILABLE' && onDraft && result.suggestion && <section className="space-y-4 rounded-control bg-surface-subtle p-4 sm:p-5">
        <h3 className="flex items-center gap-2 font-semibold"><MessageSquareText className="h-4 w-4 shrink-0" aria-hidden="true" />Bản nháp để bạn kiểm tra</h3>
        <AiContent text={result.suggestion} />
        <Button variant="outline" className="w-full sm:w-auto" onClick={() => onDraft(draftAiText(result.suggestion))}>Đưa vào ô soạn</Button>
        <p className="text-sm leading-6 text-ink-secondary">Bản nháp được thêm vào ô soạn. Chỉ nút gửi trao đổi mới gửi cho bên kia.</p>
      </section>}
      <footer className="space-y-2">
        <Link className="text-link inline-flex min-h-11 items-center gap-1 text-sm" to={`/cases/${type}/${id}`}>Mở hồ sơ nguồn và trao đổi<ArrowUpRight className="h-4 w-4" aria-hidden="true" /></Link>
        {result.context_is_partial && <p className="max-w-prose text-sm leading-6 text-ink-secondary">Ngữ cảnh gồm hồ sơ và các trao đổi gần nhất, không phải toàn bộ lịch sử.</p>}
      </footer>
    </div>}
  </section>;
}
