import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { technicianApi, WorkReport } from '../../shared/api/technicianApi';
import { useRepairCommand } from '../../shared/hooks/useRepairCommand';
import { useAuth } from '../../shared/context/AuthContext';
import { Button, Pagination, Textarea } from '../../shared/components/ui';
import { MediaImage } from '../../shared/components/ui/MediaImage';
import { formatDateTime, formatVND } from '../../shared/utils/format';

function ReportReview({ report, request, revision }: { report: WorkReport; request: string; revision: number }) {
  const [reason, setReason] = useState(''); const key = useRepairCommand(); const cache = useQueryClient();
  const mutation = useMutation({
    mutationFn: (decision: 'APPROVED' | 'REJECTED') => technicianApi.review(request, report.id, { decision, reason, ...key.command([request, report.id, decision, reason], revision) }),
    onError: async (error) => { key.rejected(error); await Promise.all(['maintenance', 'work-reports', 'case-source'].map(k => cache.invalidateQueries({ queryKey: [k] }))); }, onSuccess: async () => { key.reset(); setReason(''); await Promise.all(['maintenance', 'work-reports', 'case-source', 'repair-payments', 'maintenance-work-logs', 'repair-assignment', 'work-inbox'].map(k => cache.invalidateQueries({ queryKey: [k] }))); },
  });
  return <div className="space-y-3"><Textarea label="Nhận xét duyệt kết quả" disabled={mutation.isPending} required maxLength={1000} value={reason} onChange={e => setReason(e.target.value)} />
    {mutation.error && <p role="alert" className="text-sm text-status-error">{mutation.error.message}</p>}
    <div className="flex flex-wrap gap-3"><Button disabled={!reason.trim()} isLoading={mutation.isPending} onClick={() => mutation.mutate('APPROVED')}>Duyệt, gửi người thuê xác nhận</Button><Button variant="outline" disabled={!reason.trim()} isLoading={mutation.isPending} onClick={() => mutation.mutate('REJECTED')}>Yêu cầu thợ bổ sung</Button></div>
  </div>;
}

export function WorkReportList({ id, technician = false, revision, processing, activeAssignment }: { id: string; activeAssignment?: string; technician?: boolean; revision: number; processing: boolean }) {
  const { user } = useAuth(); const [page, setPage] = useState(1);
  const query = useQuery({ queryKey: ['work-reports', user?.id, id, page], queryFn: () => technicianApi.reports(id, technician, page) });
  const reports = query.data?.items ?? [];
  return <section className="space-y-4"><h3 className="font-semibold">Báo cáo của thợ</h3>
    {query.isPending ? <p role="status" className="text-sm">Đang tải báo cáo…</p> : query.error ? <p role="alert" className="text-sm text-status-error">Không tải được báo cáo. <button className="underline" onClick={() => query.refetch()}>Thử lại</button></p> : !reports.length ? <p className="text-sm text-ink-secondary">Chưa có báo cáo nào.</p> : reports.map(report => <article key={report.id} className="space-y-3 rounded-control border border-border p-4">
      <p className="text-sm font-medium">{report.kind === 'RESULT' ? 'Kết quả sửa chữa' : 'Tiến độ công việc'} · {formatDateTime(report.created_at)}</p><p className="whitespace-pre-wrap break-words text-sm">{report.description}</p>
      {report.repair_amount != null && <p className="text-sm font-medium">Chi phí đề nghị: {formatVND(report.repair_amount)}{report.payment_qr_media_id ? ' · Đã đính kèm QR nhận tiền' : ''}</p>}
      {!!report.media_ids?.length && <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">{report.media_ids.map(id => <MediaImage key={id} file={{ id, file_name: 'Ảnh báo cáo sửa chữa' }} className="aspect-square w-full rounded-control object-cover" />)}</div>}
      {report.decision && <p className="text-sm">{report.decision === 'APPROVED' ? 'Đã duyệt' : 'Cần bổ sung'}: {report.review_reason}</p>}
      {!technician && processing && report.assignment_id === activeAssignment && report.kind === 'RESULT' && !report.decision && <ReportReview report={report} request={id} revision={revision} />}
    </article>)}
    <Pagination currentPage={page} pageSize={20} totalItems={reports.length} onPageChange={setPage} />
  </section>;
}
