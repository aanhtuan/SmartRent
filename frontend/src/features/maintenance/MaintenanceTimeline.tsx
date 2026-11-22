import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../../shared/api/client';
import { maintenanceStatusMap,formatDateTime } from '../../shared/utils/format';
import { MaintenanceStatus } from '../../shared/types';
export function MaintenanceTimeline({id}:{id:string}) {
 const [open,setOpen]=useState(false);
 const query=useQuery({queryKey:['maintenance-history',id],queryFn:()=>apiClient<{id:string;status:MaintenanceStatus;reason:string|null;created_at:string}[]>(`/api/maintenance-requests/${id}/history`),enabled:open});
 return <details onToggle={e=>setOpen(e.currentTarget.open)} className="mt-4 border-t border-border pt-3"><summary className="min-h-9 text-sm font-medium text-primary">Lịch sử xử lý</summary>{query.isPending?<p className="py-3 text-sm text-ink-secondary">Đang tải lịch sử…</p>:query.isError?<p role="alert" className="py-3 text-sm text-status-error">Không tải được lịch sử. <button onClick={()=>query.refetch()} className="underline">Thử lại</button></p>:<ol className="mt-3 space-y-3">{query.data?.length?query.data.map(h=><li key={h.id} className="text-sm"><span className="font-medium">{maintenanceStatusMap[h.status].label}</span><span className="ml-3 text-ink-secondary">{formatDateTime(h.created_at)}</span>{h.reason&&<p className="mt-1 text-ink-secondary">{h.reason}</p>}</li>):<li className="text-sm text-ink-secondary">Chưa có lịch sử xử lý.</li>}</ol>}</details>;
}
