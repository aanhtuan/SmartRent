import {useRef,useState} from 'react';
import {useQuery,useQueryClient} from '@tanstack/react-query';
import {technicianApi} from '../../shared/api/technicianApi';
import {useAuth} from '../../shared/context/AuthContext';
import {maintenanceApi} from '../../shared/api/maintenanceApi';
import {Maintenance,MaintenanceStatusUpdateRequest} from '../../shared/types';
import {Button,Textarea} from '../../shared/components/ui';
import { ChevronDown } from 'lucide-react';
export function MaintenanceActions({item:m,owner,collapseReopen=false}:{item:Maintenance;owner:boolean;collapseReopen?:boolean}){
 const {user}=useAuth();
 const assignment=useQuery({queryKey:['repair-assignment',user?.id,m.id],queryFn:()=>technicianApi.assignment(m.id),enabled:owner&&m.status==='PROCESSING'});
 const assigned=owner&&m.status==='PROCESSING'&&!!assignment.data;
 const command=useRef({input:'',key:crypto.randomUUID()});
 const [note,setNote]=useState(''),[error,setError]=useState(''),[busy,setBusy]=useState(false);const q=useQueryClient();
 async function act(status:MaintenanceStatusUpdateRequest['status']){setBusy(true);setError('');try{const input=JSON.stringify([m.id,status,m.workflow_revision,note]);if(command.current.input!==input)command.current={input,key:crypto.randomUUID()};await maintenanceApi.updateStatus(m.id,{submission_key:command.current.key,status,revision:m.workflow_revision??0,...(status==='CANCELLED'?{cancellation_reason:note}:{completion_note:note||undefined})});setNote('');await Promise.all(['maintenance','case-source','maintenance-history','work-inbox','repair-payments','repair-assignment','work-reports'].map(key=>q.invalidateQueries({queryKey:[key]})));}catch(e){setError(e instanceof Error?e.message:'Không cập nhật được.');}finally{setBusy(false);}}
 const canDescribe=owner&&['PENDING','PROCESSING'].includes(m.status)||!owner&&['AWAITING_CONFIRMATION','COMPLETED'].includes(m.status);
 const controls = <>{canDescribe&&<Textarea label={owner?(assigned?'Lý do hủy yêu cầu':'Kết quả xử lý / lý do hủy'):m.status==='AWAITING_CONFIRMATION'?'Phản hồi sau sửa chữa':'Lý do cần xử lý tiếp'} helperText={!owner&&m.status==='AWAITING_CONFIRMATION'?'Nhận xét này được gửi cho chủ trọ để kiểm tra trước khi thanh toán phí sửa chữa.':undefined} value={note} onChange={e=>setNote(e.target.value)} maxLength={owner&&m.status==='PENDING'?500:1000}/>}
 {owner&&m.status==='PROCESSING'&&assignment.isError&&<p role="alert" className="text-sm text-status-error">Không tải được phân công. <button className="underline" onClick={()=>assignment.refetch()}>Thử lại</button></p>}
 {assigned&&<p className="text-sm font-medium text-primary">Đang giao thợ thực hiện. Duyệt báo cáo bên dưới để gửi người thuê nghiệm thu; thanh toán sau khi người thuê xác nhận đạt.</p>}
 <div className="flex flex-wrap gap-3">{owner&&m.status==='PENDING'&&<Button isLoading={busy} onClick={()=>act('PROCESSING')}>Tiếp nhận</Button>}{owner&&m.status==='PROCESSING'&&!assigned&&<Button isLoading={busy} disabled={!note.trim()||assignment.isPending||assignment.isError} onClick={()=>act('AWAITING_CONFIRMATION')}>Báo xử lý xong, chờ xác nhận</Button>}{owner&&['PENDING','PROCESSING'].includes(m.status)&&<Button variant="danger" isLoading={busy} disabled={!note.trim()||note.length>500} onClick={()=>act('CANCELLED')}>Hủy có lý do</Button>}{!owner&&m.status==='AWAITING_CONFIRMATION'&&<Button isLoading={busy} onClick={()=>act('COMPLETED')}>Xác nhận đã giải quyết</Button>}{!owner&&['AWAITING_CONFIRMATION','COMPLETED'].includes(m.status)&&<Button variant="outline" isLoading={busy} disabled={!note.trim()} onClick={()=>act('PROCESSING')}>{m.status==='COMPLETED'?'Mở lại yêu cầu':'Chưa đạt, yêu cầu xử lý tiếp'}</Button>}</div></>;
 return <div className="mt-4 space-y-4">
   {m.completion_note&&<div className="space-y-1"><h3 className="text-sm font-semibold">Kết quả / phản hồi</h3><p className="max-w-prose whitespace-pre-wrap break-words text-sm leading-relaxed">{m.completion_note}</p></div>}
   <p className="max-w-prose text-sm leading-relaxed text-ink-secondary">{m.status==='PENDING'?'Đang chờ chủ trọ tiếp nhận.':m.status==='PROCESSING'?'Chủ trọ cần thống nhất lịch và cập nhật kết quả.':m.status==='AWAITING_CONFIRMATION'?'Đang chờ người thuê kiểm tra kết quả. Nhắc sau 24 giờ; chủ trọ theo dõi sau 48 giờ.':m.status==='COMPLETED'?'Người thuê đã xác nhận hoàn thành. Có thể mở lại nếu vấn đề chưa được giải quyết.':'Yêu cầu đã hủy.'}</p>
   {error&&<p role="alert" className="text-sm text-status-error">{error}</p>}
   {collapseReopen&&!owner&&m.status==='COMPLETED'?<details className="group/reopen">
     <summary className="inline-flex min-h-11 cursor-pointer list-none items-center gap-2 text-sm font-medium text-primary [&::-webkit-details-marker]:hidden">Yêu cầu sửa lại<ChevronDown className="h-4 w-4 transition-transform group-open/reopen:rotate-180" aria-hidden="true"/></summary>
     <div className="space-y-3 pt-2">{controls}</div>
   </details>:<div className="space-y-3">{controls}</div>}
 </div>;
}
