import { ChevronDown } from 'lucide-react';
import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../shared/api/client';
import { useAuth } from '../../shared/context/AuthContext';
import { Badge, ErrorState } from '../../shared/components/ui';
import type { Maintenance } from '../../shared/types';
import { formatDate, maintenanceCategoryMap, maintenancePriorityMap, maintenanceStatusMap } from '../../shared/utils/format';
import { MaintenanceActions } from '../maintenance/MaintenanceActions';
import { MaintenanceTimeline } from '../maintenance/MaintenanceTimeline';
import { MaintenanceWorkLogSection } from '../maintenance/MaintenanceWorkLogSection';
import { TechnicianAssignmentPanel } from '../technicians/TechnicianAssignmentPanel';
import { CasePanel } from './CasePanel';
import { MaintenanceSchedule } from './MaintenanceSchedule';

export function MaintenanceCase({ id, owner }: { id: string; owner: boolean }) {
  const { user } = useAuth();
  const request = useQuery({
    queryKey: ['case-source', 'maintenance_request', id, user?.id],
    queryFn: () => apiClient<Maintenance>(`/api/maintenance-requests/${id}`),
    refetchInterval: 15000,
  });
  if (request.isPending) return <p role="status">Đang tải yêu cầu…</p>;
  if (request.isError) return <ErrorState title="Không xem được yêu cầu" message="Kiểm tra quyền truy cập hoặc thử lại." onRetry={() => request.refetch()}/>;

  const item = request.data;
  const status = maintenanceStatusMap[item.status];
  return <div className="min-w-0">
    <section aria-label="Tổng quan sửa chữa" className="space-y-5 pb-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-lg">Nội dung yêu cầu</h2>
        <Badge variant={status.variant} dot>{status.label}</Badge>
      </div>
      <p className="max-w-prose whitespace-pre-wrap break-words text-base leading-relaxed">{item.original_description}</p>
      <dl className="flex flex-wrap gap-x-6 gap-y-2 text-sm text-ink-secondary">
        {item.created_at && <div className="flex gap-2"><dt>Ngày báo</dt><dd>{formatDate(item.created_at)}</dd></div>}
        {item.category && <div className="flex gap-2"><dt>Loại</dt><dd>{maintenanceCategoryMap[item.category]}</dd></div>}
        {item.priority && <div className="flex gap-2"><dt>Ưu tiên</dt><dd>{maintenancePriorityMap[item.priority].label}</dd></div>}
      </dl>
      {item.cancellation_reason && <p className="whitespace-pre-wrap break-words text-sm text-status-error">Lý do hủy: {item.cancellation_reason}</p>}
      <div className="border-t border-border pt-1"><MaintenanceActions item={item} owner={owner} collapseReopen/></div>
    </section>

    <MaintenanceSchedule key={`schedule-${id}`} id={id} collapsible/>
    {owner && <TechnicianAssignmentPanel key={id} item={item}/>}
    <CasePanel key={id} type="maintenance_request" id={id} sourceVersion={JSON.stringify(item)} collapsible/>
    <details className="group/logs border-t border-border">
      <summary className="flex min-h-16 cursor-pointer list-none items-center justify-between gap-4 py-4 text-sm font-semibold text-ink [&::-webkit-details-marker]:hidden">
        <span>Nhật ký sửa chữa</span><ChevronDown className="h-4 w-4 shrink-0 text-ink-secondary transition-transform group-open/logs:rotate-180" aria-hidden="true"/>
      </summary>
      <div className="pb-5"><MaintenanceWorkLogSection maintenanceRequestId={id} canAdd={false} showHeading={false}/></div>
    </details>
    <MaintenanceTimeline id={id}/>
  </div>;
}
