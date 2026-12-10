import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery,useMutation,useQueryClient } from '@tanstack/react-query';
import { Bell,Check,Mail,ArrowRight } from 'lucide-react';
import { notificationApi } from '../../shared/api';
import { useAuth } from '../../shared/context/AuthContext';
import { Button,EmptyState,ErrorState,Pagination,Skeleton } from '../../shared/components/ui';
import { PageHeader } from '../../shared/components/ui/PageHeader';
import { formatDateTime } from '../../shared/utils/format';
export function NotificationsPage() {
 const {user}=useAuth();const [page,setPage]=useState(1),[unread,setUnread]=useState(false);const q=useQueryClient();
 const query=useQuery({queryKey:['notifications',user?.id,page,unread],queryFn:()=>notificationApi.list({page,page_size:20,unread:unread?true:undefined})});
 const change=useMutation({mutationFn:({id,read}:{id:string;read:boolean})=>read?notificationApi.markAsRead(id):notificationApi.markAsUnread(id),onSuccess:()=>q.invalidateQueries({queryKey:['notifications']})});
 const owner=user?.role==='LANDLORD';
 const url=(type:string,id:string,noticeType:string)=>user?.role==='TECHNICIAN'?(noticeType==='REPAIR_PAYMENT_RECORDED'?'/technician/jobs?view=payments':`/technician/jobs?job=${encodeURIComponent(id)}`):noticeType==='UTILITY_USAGE_ALERT'?`/tenant/utility-insights?invoice=${encodeURIComponent(id)}`:['contract','invoice','maintenance_request'].includes(type)?`/cases/${type}/${id}`:owner?'/landlord/dashboard':'/tenant/dashboard';
 const list=query.data?.items??[];
 return <div className="space-y-6"><PageHeader title="Thông báo" description="Hóa đơn, hạn thanh toán, hợp đồng và tiến độ xử lý sự cố trong hệ thống." actions={<div className="flex gap-2"><Button variant={unread?'outline':'primary'} onClick={()=>{setUnread(false);setPage(1);}} aria-pressed={!unread}>Tất cả</Button><Button variant={unread?'primary':'outline'} onClick={()=>{setUnread(true);setPage(1);}} aria-pressed={unread}>Chưa đọc</Button></div>}/>
 {change.error&&<p role="alert" className="text-sm text-status-error">Không cập nhật được trạng thái. Vui lòng thử lại.</p>}
 {query.isPending?<div className="space-y-3">{[1,2,3].map(i=><Skeleton key={i} className="h-24"/>)}</div>:query.error?<ErrorState title="Không tải được thông báo" message="Vui lòng kiểm tra kết nối và thử lại." onRetry={()=>query.refetch()}/>:!list.length?<EmptyState icon={<Bell className="h-7 w-7"/>} title={unread?'Không có thông báo chưa đọc':'Chưa có thông báo nào'} description="Các cập nhật về hóa đơn, hợp đồng và sửa chữa sẽ xuất hiện tại đây."/>:<section className="divide-y divide-border rounded-card border border-border bg-surface">{list.map(n=><article key={n.id} className={`flex flex-col justify-between gap-4 p-5 sm:flex-row ${!n.read_at?'bg-primary-soft/30':''}`}><div className="min-w-0 space-y-2"><div className="flex items-start gap-3">{!n.read_at&&<span className="mt-2 h-2 w-2 shrink-0 rounded-full bg-primary" aria-label="Chưa đọc"/>}<p className={`text-sm leading-relaxed break-words ${!n.read_at?'font-medium':''}`}>{n.message}</p></div><time className="block text-xs text-ink-secondary">{formatDateTime(n.created_at)}</time><Link className="text-link inline-flex min-h-10 items-center gap-2 text-sm" to={url(n.source.type,n.source.id,n.type)}>Mở nội dung liên quan<ArrowRight className="h-4 w-4"/></Link></div><Button className="self-start shrink-0" variant="ghost" size="sm" isLoading={change.isPending&&change.variables?.id===n.id} onClick={()=>change.mutate({id:n.id,read:!n.read_at})} leftIcon={n.read_at?<Mail className="h-4 w-4"/>:<Check className="h-4 w-4"/>}>{n.read_at?'Đánh dấu chưa đọc':'Đánh dấu đã đọc'}</Button></article>)}</section>}
 <Pagination currentPage={page} pageSize={20} totalItems={list.length} onPageChange={setPage}/>
 </div>;
}
