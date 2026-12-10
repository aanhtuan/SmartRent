import { useState } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { useSearchParams } from 'react-router-dom';
import { technicianApi, TechnicianJob, WorkReport } from '../../shared/api/technicianApi';
import { mediaApi } from '../../shared/api/mediaApi';
import { useAuth } from '../../shared/context/AuthContext';
import { useRepairCommand } from '../../shared/hooks/useRepairCommand';
import { Button, Card, EmptyState, ErrorState, Input, Pagination, Select, Textarea } from '../../shared/components/ui';
import { PageHeader } from '../../shared/components/ui/PageHeader';
import { MaintenanceAttachments } from '../maintenance/MaintenanceAttachments';
import { WorkReportList } from './WorkReportList';
import { MediaImage } from '../../shared/components/ui/MediaImage';
import { RepairPaymentPanel } from '../payments/RepairPaymentPanel';
import { RepairImagePicker } from './RepairImagePicker';

function JobReportForm({ job }: { job: TechnicianJob }) {
  const cache = useQueryClient(); const key = useRepairCommand();
  const [kind, setKind] = useState<WorkReport['kind']>('PROGRESS'), [description, setDescription] = useState('');
  const [images, setImages] = useState<string[]>([]), [uploadError, setUploadError] = useState('');
  const [amount, setAmount] = useState(''), [qr, setQr] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);
  const [sent, setSent] = useState(false);
  const cost = kind === 'RESULT' ? Number(amount) : undefined;
  const receivingQr = kind === 'RESULT' && Number(amount) > 0 ? qr : null;
  const validCost = kind === 'PROGRESS' || (amount.trim() !== '' && Number.isSafeInteger(cost) && Number(amount) >= 0 && Number(amount) <= 999999999999 && (Number(amount) === 0 || !!qr));
  const report = useMutation({ mutationFn: () => technicianApi.report(job.id, {
    kind, description, media_ids: images, ...(kind === 'RESULT' ? { repair_amount: cost, payment_qr_media_id: receivingQr } : {}),
    ...key.command([job.id, kind, description, images, cost, receivingQr], job.workflow_revision),
  }), onError: async (error) => { key.rejected(error); await Promise.all(['technician-jobs', 'work-reports'].map(k => cache.invalidateQueries({ queryKey: [k] }))); }, onSuccess: async () => {
    key.reset(); setDescription(''); setImages([]); setAmount(''); setQr(null); setSent(true);
    await Promise.all(['technician-jobs', 'work-reports', 'repair-payments'].map(k => cache.invalidateQueries({ queryKey: [k] })));
  } });
  async function upload(files: FileList | null) {
    if (!files?.length) return;
    setUploading(true); setUploadError('');
    try {
      if (images.length + files.length > 10) throw new Error('Mỗi báo cáo tối đa 10 ảnh.');
      // Keep each completed upload if a later file fails, so retry cannot lose evidence.
      for (const file of Array.from(files)) {
        const saved = await mediaApi.upload(file, 'MAINTENANCE', job.id);
        setImages(old => [...old, saved.id]);
      }
      await cache.invalidateQueries({ queryKey: ['media', 'MAINTENANCE', job.id] });
    } catch (error) { setUploadError(error instanceof Error ? error.message : 'Không tải được ảnh.'); }
    finally { setUploading(false); }
  }
  async function uploadQr(file?: File) {
    if (!file) return;
    setUploading(true); setUploadError('');
    try { const saved = await mediaApi.upload(file, 'MAINTENANCE', job.id); setQr(saved.id); }
    catch (error) { setUploadError(error instanceof Error ? error.message : 'Không tải được QR.'); }
    finally { setUploading(false); }
  }
  return <form className="space-y-4 border-t border-border pt-5" onSubmit={e => { e.preventDefault(); if (validCost && !uploading) report.mutate(); }}>
    <h3 className="font-semibold">Ghi tiến độ hoặc báo kết quả</h3>
    <Select label="Loại báo cáo" disabled={report.isPending} value={kind} onChange={e => setKind(e.target.value as WorkReport['kind'])} options={[{ value: 'PROGRESS', label: 'Cập nhật tiến độ' }, { value: 'RESULT', label: 'Báo kết quả sửa chữa' }]} />
    <Textarea label="Công việc đã thực hiện" disabled={report.isPending} required maxLength={2000} value={description} onChange={e => setDescription(e.target.value)} rows={4} />
    <RepairImagePicker label="Ảnh sửa chữa" buttonLabel="Thêm ảnh công việc" multiple disabled={uploading || report.isPending} onSelect={files => void upload(files)} />
    {kind === 'RESULT' && <div className="space-y-4 border-t border-border pt-4">
      <Input label="Chi phí sửa chữa (đ)" type="number" min={0} max={999999999999} step={1} required value={amount} disabled={report.isPending} onChange={e => setAmount(e.target.value)} helperText="Tổng chi phí đề nghị chủ trọ thanh toán. Nhập 0 nếu không tính phí." />
      {Number(amount) > 0 && <>
        <RepairImagePicker label="Ảnh QR nhận tiền" buttonLabel={qr ? 'Đổi ảnh QR' : 'Thêm QR nhận tiền'} disabled={uploading || report.isPending} onSelect={files => void uploadQr(files?.[0])} helperText="QR tài khoản nhận tiền của bạn; chủ trọ dùng để chuyển phí sửa chữa." />
        {qr && <div className="flex flex-wrap items-start gap-3"><MediaImage file={{ id: qr, file_name: 'QR nhận tiền đã đính kèm' }} className="h-36 w-36 rounded-control border border-border bg-white p-2 object-contain" /><Button type="button" size="sm" variant="ghost" disabled={report.isPending || uploading} onClick={() => setQr(null)}>Bỏ QR này</Button></div>}
      </>}
    </div>}
    {(uploading || images.length > 0) && <p role="status" className="text-sm text-ink-secondary">{uploading ? 'Đang tải ảnh…' : `Đã đính kèm ${images.length} ảnh cho báo cáo này.`}</p>}
    {sent && <p role="status" className="text-sm text-status-success">Đã gửi báo cáo cho chủ trọ.</p>}
    {uploadError && <p role="alert" className="text-sm text-status-error">{uploadError}</p>}
    {report.error && <p role="alert" className="text-sm text-status-error">{report.error.message} Nội dung đã được giữ lại.</p>}
    <p className="text-sm leading-relaxed text-ink-secondary">Chủ trọ duyệt báo cáo, người thuê nghiệm thu rồi chủ trọ chuyển phí sửa chữa. Báo cáo và chi phí đã gửi được lưu lịch sử; bổ sung bằng báo cáo mới.</p>
    <Button type="submit" isLoading={report.isPending} disabled={uploading || !description.trim() || !validCost}>Gửi báo cáo</Button>
  </form>;
}

export function TechnicianJobsPage() {
  const { user } = useAuth(); const [page, setPage] = useState(1); const [params, setParams] = useSearchParams();
  const id = params.get('job');
  const payments = params.get('view') === 'payments';
  const list = useQuery({ queryKey: ['technician-jobs', user?.id, page], queryFn: () => technicianApi.jobs(page), enabled: !payments, staleTime: 0, refetchInterval: 15000, refetchIntervalInBackground: true });
  const detail = useQuery({ queryKey: ['technician-jobs', user?.id, 'detail', id], queryFn: () => technicianApi.job(id!), enabled: !!id, retry: false, staleTime: 0, refetchInterval: 15000, refetchIntervalInBackground: true });
  const jobs = list.data?.items ?? []; const job = detail.error ? undefined : detail.data;
  return <div className="space-y-6"><PageHeader title="Việc của tôi" description="Công việc sửa chữa đang được chủ trọ giao cho bạn." />
    <div className="flex flex-wrap gap-2" aria-label="Nội dung công việc"><Button variant={payments ? 'outline' : 'primary'} aria-pressed={!payments} onClick={() => { setParams({}); setPage(1); }}>Việc đang nhận</Button><Button variant={payments ? 'primary' : 'outline'} aria-pressed={payments} onClick={() => setParams({ view: 'payments' })}>Chi phí & thanh toán</Button></div>
    {payments ? <RepairPaymentPanel technician /> : id ? <>
      <Button variant="outline" onClick={() => setParams({})}>Trở về danh sách</Button>
      {detail.isPending ? <p role="status">Đang tải công việc…</p> : detail.error ? <ErrorState title="Không truy cập được công việc" message="Công việc có thể đã hoàn tất, chuyển người hoặc thu hồi. Bạn có thể trở về danh sách để kiểm tra." onRetry={() => detail.refetch()} /> : job && <Card className="space-y-5 p-4 sm:p-6">
        <div className="space-y-2"><h2 className="text-lg">{job.property_name} · Phòng {job.room_code}</h2><p className="text-sm text-ink-secondary break-words">{job.address}</p><p className="whitespace-pre-wrap break-words">{job.original_description}</p><p className="whitespace-pre-wrap text-sm text-ink-secondary">Hướng dẫn và lịch: {job.assignment.instructions}</p></div>
        <MaintenanceAttachments id={job.id} />
        {job.status === 'PROCESSING' ? <JobReportForm key={`form-${job.assignment.id}`} job={job} /> : <p role="status" className="text-sm">Chủ trọ đã gửi kết quả, đang chờ người thuê xác nhận.</p>}
        <WorkReportList key={`history-${job.assignment.id}`} id={job.id} technician revision={job.workflow_revision} processing={job.status === 'PROCESSING'} />
      </Card>}
    </> : <>
      {list.isPending ? <p role="status">Đang tải công việc…</p> : list.error ? <ErrorState title="Không tải được công việc" message="Vui lòng thử lại." onRetry={() => list.refetch()} /> : !jobs.length ? <EmptyState title="Chưa có việc được giao" description="Khi chủ trọ giao việc, bạn sẽ nhận được thông báo tại đây." /> : <div className="grid gap-4 md:grid-cols-2">{jobs.map(item => <Card key={item.id} className="space-y-3 p-5"><h2 className="font-semibold">{item.property_name} · Phòng {item.room_code}</h2><p className="whitespace-pre-wrap break-words text-sm">{item.original_description}</p><p className="text-sm text-ink-secondary">{item.status === 'PROCESSING' ? 'Đang thực hiện' : 'Chờ người thuê xác nhận'}</p><Button onClick={() => setParams({ job: item.id })}>Mở công việc</Button></Card>)}</div>}
      <Pagination currentPage={page} pageSize={20} totalItems={jobs.length} onPageChange={setPage} />
    </>}
  </div>;
}
