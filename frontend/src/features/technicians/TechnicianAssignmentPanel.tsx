import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { technicianApi } from '../../shared/api/technicianApi';
import { collectPages } from '../../shared/hooks/useLandlordWorkspace';
import { useRepairCommand } from '../../shared/hooks/useRepairCommand';
import { useAuth } from '../../shared/context/AuthContext';
import { Maintenance } from '../../shared/types';
import { Button, Select, Textarea } from '../../shared/components/ui';
import { WorkReportList } from './WorkReportList';
import { RepairPaymentPanel } from '../payments/RepairPaymentPanel';

export function TechnicianAssignmentPanel({ item, initiallyOpen = false }: { item: Maintenance; initiallyOpen?: boolean }) {
  const { user } = useAuth(); const cache = useQueryClient(); const key = useRepairCommand();
  const [open, setOpen] = useState(initiallyOpen), [technician, setTechnician] = useState(''), [instructions, setInstructions] = useState('');
  const roster = useQuery({ queryKey: ['technicians', user?.id, 'all'], queryFn: () => collectPages(page => technicianApi.list(page), 20), enabled: open });
  const assignment = useQuery({ queryKey: ['repair-assignment', user?.id, item.id], queryFn: () => technicianApi.assignment(item.id), enabled: open });
  const mutation = useMutation({ mutationFn: async (revoke: boolean) => {
    const command = key.command([item.id, revoke, technician, instructions], item.workflow_revision ?? 0);
    await (revoke ? technicianApi.revoke(item.id, command) : technicianApi.assign(item.id, { ...command, technician_id: technician, instructions }));
  }, onError: async (error) => { key.rejected(error); await Promise.all(['maintenance', 'repair-assignment'].map(k => cache.invalidateQueries({ queryKey: [k] }))); }, onSuccess: async () => { key.reset(); setInstructions(''); await Promise.all(['repair-assignment', 'maintenance', 'work-inbox'].map(k => cache.invalidateQueries({ queryKey: [k] }))); } });
  const current = roster.data?.find(t => t.id === assignment.data?.technician_id);
  return <details open={open} className="mt-4 border-t border-border pt-4" onToggle={e => setOpen(e.currentTarget.open)}><summary className="min-h-11 cursor-pointer font-medium text-primary">Phân công thợ & báo cáo</summary>
    {open && <div className="space-y-5 pt-3">
      {roster.isPending || assignment.isPending ? <p role="status" className="text-sm">Đang tải phân công…</p> : roster.error || assignment.error ? <p role="alert" className="text-sm text-status-error">Không tải được phân công. <button className="underline" onClick={() => { void roster.refetch(); void assignment.refetch(); }}>Thử lại</button></p> : <>
        <p className="text-sm">{item.status === 'COMPLETED' ? 'Người thuê đã nghiệm thu. Kiểm tra chi phí và thanh toán bên dưới.' : item.status === 'CANCELLED' ? 'Yêu cầu đã hủy, phân công đã kết thúc.' : assignment.data ? `Đang giao: ${current?.full_name ?? 'Thợ đã được phân công'}` : 'Chưa giao thợ; chủ trọ có thể tự xử lý.'}</p>
        {assignment.data && <p className="whitespace-pre-wrap text-sm text-ink-secondary">{assignment.data.instructions}</p>}
        {item.status === 'PROCESSING' && <form className="space-y-3" onSubmit={e => { e.preventDefault(); mutation.mutate(false); }}>
          <Select label="Thợ thực hiện" disabled={mutation.isPending} required value={technician} onChange={e => setTechnician(e.target.value)} options={[{ value: '', label: 'Chọn thợ đang hoạt động' }, ...(roster.data ?? []).filter(t => t.is_active).map(t => ({ value: t.id, label: t.full_name }))]} />
          <Textarea label="Hướng dẫn và lịch thực hiện" disabled={mutation.isPending} value={instructions} onChange={e => setInstructions(e.target.value)} required maxLength={2000} />
          <div className="flex flex-wrap gap-3"><Button type="submit" isLoading={mutation.isPending} disabled={!technician || !instructions.trim()}>{assignment.data ? 'Chuyển / giao lại việc' : 'Giao việc'}</Button>{assignment.data && <Button type="button" variant="outline" isLoading={mutation.isPending} onClick={() => mutation.mutate(true)}>Thu hồi phân công</Button>}</div>
        </form>}
      </>}
      {mutation.error && <p role="alert" className="text-sm text-status-error">{mutation.error.message}</p>}
      <WorkReportList key={item.id} activeAssignment={assignment.data?.id} id={item.id} revision={item.workflow_revision ?? 0} processing={item.status === 'PROCESSING'} />
      <RepairPaymentPanel key={`payments-${item.id}`} requestId={item.id} />
    </div>}
  </details>;
}
