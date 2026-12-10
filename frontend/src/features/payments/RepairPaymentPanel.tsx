import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, ReceiptText } from 'lucide-react';
import { repairPaymentApi, RepairPayment, RepairPaymentStatus } from '../../shared/api/repairPaymentApi';
import { useAuth } from '../../shared/context/AuthContext';
import { useRepairCommand } from '../../shared/hooks/useRepairCommand';
import { Badge, Button, Input, Pagination, Textarea } from '../../shared/components/ui';
import { MediaImage } from '../../shared/components/ui/MediaImage';
import { formatDateTime, formatVND } from '../../shared/utils/format';

const states: Record<RepairPaymentStatus, { label: string; description: string; variant: 'warning' | 'success' | 'inactive' | 'info' }> = {
  AWAITING_REVIEW: { label: 'Chờ chủ trọ duyệt', description: 'Chủ trọ kiểm tra báo cáo và gửi người thuê nghiệm thu.', variant: 'info' },
  AWAITING_TENANT: { label: 'Chờ nghiệm thu', description: 'Chờ người thuê kiểm tra và phản hồi kết quả sửa chữa.', variant: 'warning' },
  READY_TO_PAY: { label: 'Chờ thanh toán', description: 'Người thuê đã xác nhận đạt. Chủ trọ kiểm tra phản hồi rồi chuyển khoản cho thợ.', variant: 'warning' },
  PAID: { label: 'Đã thanh toán', description: 'Chủ trọ đã ghi nhận chuyển khoản. Thợ kiểm tra tiền nhận trong tài khoản ngân hàng.', variant: 'success' },
  NO_CHARGE: { label: 'Không tính phí', description: 'Đã nghiệm thu. Báo cáo này không có phí sửa chữa.', variant: 'success' },
  REJECTED: { label: 'Cần bổ sung', description: 'Báo cáo chưa được duyệt. Thợ gửi báo cáo mới sau khi bổ sung.', variant: 'inactive' },
  SUPERSEDED: { label: 'Chưa đủ điều kiện chi', description: 'Yêu cầu đã đổi phân công, hủy hoặc cần sửa lại. Giữ báo cáo này để đối chiếu lịch sử.', variant: 'inactive' },
};

function ConfirmRepairPayment({ payment }: { payment: RepairPayment }) {
  const [reference, setReference] = useState(''), [note, setNote] = useState(''), [confirmed, setConfirmed] = useState(false);
  const key = useRepairCommand(); const cache = useQueryClient();
  const mutation = useMutation({
    mutationFn: () => repairPaymentApi.confirm(payment.request_id, payment.report_id, {
      transfer_reference: reference.trim(), note: note.trim(), confirmed,
      ...key.command([payment.request_id, payment.report_id, reference.trim(), note.trim(), confirmed], payment.revision),
    }),
    onError: async error => { key.rejected(error); await cache.invalidateQueries({ queryKey: ['repair-payments'] }); },
    onSuccess: async () => { key.reset(); await Promise.all(['repair-payments', 'notifications', 'work-inbox'].map(k => cache.invalidateQueries({ queryKey: [k] }))); },
  });
  return <div className="grid gap-6 pt-4 lg:grid-cols-[224px_minmax(0,1fr)]">
    <div className="space-y-2">
      <p className="text-sm font-medium">QR nhận tiền của thợ</p>
      {payment.payment_qr_media_id && <MediaImage file={{ id: payment.payment_qr_media_id, file_name: 'Mã QR nhận phí sửa chữa của thợ' }} className="h-52 w-52 max-w-full rounded-control border border-border bg-white p-2 object-contain" />}
      <p className="max-w-64 text-xs leading-relaxed text-ink-secondary">Quét bằng ứng dụng ngân hàng. Kiểm tra người nhận và số tiền trước khi chuyển.</p>
    </div>
    <form className="space-y-4" onSubmit={e => { e.preventDefault(); if (confirmed && reference.trim()) mutation.mutate(); }}>
      <Input label="Mã giao dịch chuyển khoản" required maxLength={200} value={reference} disabled={mutation.isPending} onChange={e => setReference(e.target.value)} helperText="Nhập mã giao dịch sau khi ngân hàng báo chuyển tiền thành công." />
      <Textarea label="Ghi chú thanh toán (không bắt buộc)" maxLength={1000} value={note} disabled={mutation.isPending} onChange={e => setNote(e.target.value)} rows={2} />
      <label className="flex min-h-11 cursor-pointer items-start gap-3 text-sm leading-relaxed">
        <input type="checkbox" className="mt-1 h-4 w-4 shrink-0 accent-primary" checked={confirmed} disabled={mutation.isPending} onChange={e => setConfirmed(e.target.checked)} />
        <span>Tôi đã kiểm tra phản hồi người thuê và đã chuyển {formatVND(payment.amount)} cho thợ.</span>
      </label>
      {mutation.error && <p role="alert" className="text-sm text-status-error">{mutation.error.message} Thông tin đã nhập được giữ lại.</p>}
      <Button type="submit" leftIcon={<CheckCircle2 className="h-4 w-4" aria-hidden="true" />} isLoading={mutation.isPending} disabled={!confirmed || !reference.trim()}>Xác nhận đã thanh toán</Button>
      <p className="text-xs leading-relaxed text-ink-secondary">Hệ thống lưu xác nhận của chủ trọ; trạng thái chuyển tiền do ngân hàng cung cấp.</p>
    </form>
  </div>;
}

export function RepairPaymentPanel({ requestId, technician = false }: { requestId?: string; technician?: boolean }) {
  const { user } = useAuth(); const [page, setPage] = useState(1);
  const query = useQuery({ queryKey: ['repair-payments', user?.id, requestId ?? 'own', page],
    queryFn: () => technician ? repairPaymentApi.technician(page) : repairPaymentApi.list(requestId!, page),
    refetchInterval: 15000,
  });
  const payments = query.data?.items ?? [];
  return <section className="space-y-4 border-t border-border pt-5" aria-label="Thanh toán phí sửa chữa">
    <div className="flex items-center gap-2"><ReceiptText className="h-5 w-5 text-primary" aria-hidden="true" /><h3 className="font-semibold">Thanh toán phí sửa chữa</h3></div>
    <p className="max-w-prose text-sm leading-relaxed text-ink-secondary">{technician ? 'Theo dõi chi phí đã báo và khoản chủ trọ đã chuyển, kể cả khi công việc kết thúc.' : 'Thợ báo chi phí → người thuê nghiệm thu → chủ trọ kiểm tra và thanh toán.'}</p>
    {query.isPending ? <p role="status" className="text-sm">Đang tải thanh toán…</p> : query.error ? <p role="alert" className="text-sm text-status-error">Không tải được thanh toán. <button className="underline" onClick={() => query.refetch()}>Thử lại</button></p> : !payments.length ? <p className="text-sm text-ink-secondary">{technician ? 'Chưa có chi phí sửa chữa nào được gửi.' : 'Chưa có chi phí được báo. Thợ nhập số tiền và đính kèm QR khi gửi kết quả sửa chữa.'}</p> : <div className="divide-y divide-border">{payments.map(payment => {
      const state = states[payment.status];
      return <article key={payment.report_id} className="space-y-4 py-5 first:pt-0">
        <div className="flex flex-wrap items-start justify-between gap-3"><div><p className="text-xl font-semibold text-ink">{formatVND(payment.amount)}</p><p className="mt-1 text-xs text-ink-secondary">Báo ngày {formatDateTime(payment.created_at)}</p></div><Badge variant={state.variant}>{state.label}</Badge></div>
        <p className="max-w-prose whitespace-pre-wrap break-words text-sm">{payment.work_description}</p>
        <p className="max-w-prose text-sm text-ink-secondary">{state.description}</p>
        {payment.tenant_feedback && <div className="flex gap-3 rounded-control bg-surface-subtle p-4"><CheckCircle2 aria-hidden="true" className="mt-0.5 h-5 w-5 shrink-0 text-primary" /><div className="min-w-0 space-y-1"><p className="text-sm font-medium">{payment.tenant_feedback.status === 'COMPLETED' ? 'Người thuê đã xác nhận sửa đạt' : 'Người thuê yêu cầu xử lý tiếp'}</p><p className="text-xs text-ink-secondary">{formatDateTime(payment.tenant_feedback.created_at)}</p>{payment.tenant_feedback.note && <p className="whitespace-pre-wrap break-words text-sm">{payment.tenant_feedback.note}</p>}</div></div>}
        {payment.receipt && <dl className="grid gap-3 rounded-control bg-status-success-soft p-4 text-sm sm:grid-cols-2"><div><dt className="text-status-success">Mã giao dịch</dt><dd className="mt-1 break-words font-medium text-ink">{payment.receipt.transfer_reference}</dd></div><div><dt className="text-status-success">Ghi nhận lúc</dt><dd className="mt-1 text-ink">{formatDateTime(payment.receipt.paid_at)}</dd></div>{payment.receipt.note && <div className="sm:col-span-2"><dt className="text-status-success">Ghi chú</dt><dd className="mt-1 whitespace-pre-wrap break-words text-ink">{payment.receipt.note}</dd></div>}</dl>}
        {!technician && payment.status === 'READY_TO_PAY' && <ConfirmRepairPayment key={payment.report_id} payment={payment} />}
      </article>;
    })}</div>}
    <Pagination currentPage={page} pageSize={20} totalItems={payments.length} onPageChange={setPage} />
  </section>;
}
