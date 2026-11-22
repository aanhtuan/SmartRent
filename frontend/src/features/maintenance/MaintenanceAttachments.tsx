import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { mediaApi } from '../../shared/api/mediaApi';
import { MediaImage } from '../../shared/components/ui/MediaImage';
export function MaintenanceAttachments({id}:{id:string}) {
 const [open,setOpen]=useState(false);
 const query=useQuery({queryKey:['media','MAINTENANCE',id],queryFn:()=>mediaApi.list('MAINTENANCE',id),enabled:open});
 return <details className="mt-3 border-t border-border pt-3" onToggle={e=>setOpen(e.currentTarget.open)}><summary className="min-h-9 text-sm font-medium text-primary">Ảnh đính kèm</summary>{query.isPending?<p className="py-3 text-sm text-ink-secondary">Đang tải ảnh…</p>:query.isError?<p role="alert" className="py-3 text-sm text-status-error">Không tải được ảnh. <button onClick={()=>query.refetch()} className="underline">Thử lại</button></p>:query.data?.length?<div className="mt-3 grid grid-cols-2 gap-3 sm:grid-cols-4">{query.data.map(file=><MediaImage key={file.id} file={file} className="aspect-square w-full object-cover rounded-control"/>)}</div>:<p className="py-3 text-sm text-ink-secondary">Chưa có ảnh đính kèm.</p>}</details>;
}
