import { ContextAiPanel } from '../contextual-ai/ContextAiPanel';
import { ChevronDown } from 'lucide-react';
import { useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../shared/api/client';
import { mediaApi } from '../../shared/api/mediaApi';
import { useAuth } from '../../shared/context/AuthContext';
import { Button, Input, Textarea, ImageUploader } from '../../shared/components/ui';
import { formatDateTime } from '../../shared/utils/format';
import { CaseThread as Thread } from './caseTypes';
export type CaseType = 'contract'|'invoice'|'maintenance_request';

const states:Record<string,string>={PENDING:'Chờ bên kia phản hồi',ACCEPTED:'Đã thống nhất',DECLINED:'Đã từ chối',REPLACED:'Đã có đề xuất khác'};
export function CasePanel({type,id,sourceVersion="",collapsible=false}:{type:CaseType;id:string;sourceVersion?:string;collapsible?:boolean}){
 const {user}=useAuth(),q=useQueryClient();const [body,setBody]=useState(''),[busy,setBusy]=useState(false),[error,setError]=useState(''),[success,setSuccess]=useState(''),[page,setPage]=useState(1);
 const messageKey=useRef(crypto.randomUUID()),appointmentKey=useRef(crypto.randomUUID());const base=`/api/cases/${type}/${id}`;
 const thread=useQuery({queryKey:['case',user?.id,type,id,page],queryFn:()=>apiClient<Thread>(base,{params:{page,page_size:50}}),refetchInterval:15000});
 const operations=useQuery({queryKey:['contract-operations',id,user?.id],queryFn:()=>apiClient(`/api/contracts/${id}/operations`),enabled:type==='contract',refetchInterval:15000});
 const mediaType=type==='maintenance_request'?'MAINTENANCE':type==='invoice'?'INVOICE':'CONTRACT';
 const media=useQuery({queryKey:['media',mediaType,id],queryFn:()=>mediaApi.list(mediaType,id)});
 async function refresh(){await Promise.all([q.invalidateQueries({queryKey:['case']}),q.invalidateQueries({queryKey:['work-inbox']})]);}
 async function run(work:()=>Promise<unknown>,message:string){setError('');setSuccess('');setBusy(true);try{await work();await refresh();setSuccess(message);}catch(e){setError(e instanceof Error?e.message:'Không lưu được. Nội dung nhập vẫn được giữ.');}finally{setBusy(false);}}
 function submit(e:React.FormEvent){e.preventDefault();void run(async()=>{await apiClient(base+'/messages',{method:'POST',body:JSON.stringify({submission_key:messageKey.current,body,revision:thread.data?.revision})});setBody('');messageKey.current=crypto.randomUUID();},'Đã gửi trao đổi cho bên kia.');}
 function propose(e:React.FormEvent<HTMLFormElement>){e.preventDefault();const f=new FormData(e.currentTarget);void run(async()=>{await apiClient(base+'/appointments',{method:'POST',body:JSON.stringify({submission_key:appointmentKey.current,starts_at:new Date(String(f.get('start'))).toISOString(),ends_at:new Date(String(f.get('end'))).toISOString(),note:f.get('note'),revision:thread.data?.revision})});appointmentKey.current=crypto.randomUUID();},'Đã gửi lịch đề xuất. Lịch chỉ được chốt khi bên kia đồng ý.');}
 const content = <>
 {error&&<p role="alert" className="text-sm text-status-error">{error} <button className="underline" onClick={()=>thread.refetch()}>Tải phiên bản mới</button></p>}{success&&<p role="status" className="text-sm text-status-success">{success}</p>}
 {thread.isPending?<p role="status">Đang tải trao đổi…</p>:thread.isError?<p role="alert">Không tải được trao đổi. <button onClick={()=>thread.refetch()}>Thử lại</button></p>:<>
 <div className="flex flex-wrap items-center justify-between gap-3"><span className="text-sm text-ink-secondary">Trao đổi mới nhất{!collapsible||page>1?` · trang ${page}`:''}</span><Button size="sm" variant="ghost" isLoading={busy} onClick={()=>run(()=>apiClient(base+'/read',{method:'POST',body:JSON.stringify({revision:thread.data.revision})}),'Đã đánh dấu xem hồ sơ.')}>Đánh dấu đã xem</Button></div>
 <ol className="divide-y divide-border">{thread.data.messages.length?thread.data.messages.map(m=><li key={m.id} className="py-4"><div className="flex flex-wrap justify-between gap-2 text-xs text-ink-secondary"><strong>{m.author_id===user?.id?'Bạn':'Bên kia'}</strong><time>{formatDateTime(m.created_at)}</time></div><p className="mt-2 whitespace-pre-wrap break-words text-sm leading-relaxed">{m.body}</p></li>):<li className="py-4 text-sm text-ink-secondary">Chưa có trao đổi. Gửi thông tin cần làm rõ ngay tại đây.</li>}</ol>
 {(!collapsible||page>1||thread.data.messages.length>=50)&&<div className="flex gap-3"><Button variant="ghost" disabled={page===1} onClick={()=>setPage(p=>p-1)}>Mới hơn</Button><Button variant="ghost" disabled={thread.data.messages.length<50} onClick={()=>setPage(p=>p+1)}>Cũ hơn</Button></div>}
 <form className="space-y-3" onSubmit={submit}><Textarea label="Nội dung gửi cho bên kia" value={body} onChange={e=>{setBody(e.target.value);messageKey.current=crypto.randomUUID();}} maxLength={4000} required/><Button type="submit" isLoading={busy} disabled={!body.trim()}>Gửi trao đổi</Button></form>
 <ImageUploader targetType={mediaType} targetId={id} files={media.data??[]} onFileUploaded={()=>q.invalidateQueries({queryKey:['media',mediaType,id]})} onFileDeleted={()=>q.invalidateQueries({queryKey:['media',mediaType,id]})} maxFiles={10}/>
 {type!=='maintenance_request'&&<><div className="space-y-3"><h3 className="font-semibold">Lịch hẹn</h3>{thread.data.appointments.map(a=><div key={a.id} className="border-b border-border py-3 text-sm"><p className="font-medium">{formatDateTime(a.starts_at)} – {formatDateTime(a.ends_at)}</p><p className="mt-1 whitespace-pre-wrap break-words">{a.note}</p><p className="mt-1 text-ink-secondary">{states[a.state]??a.state}</p>{a.state==='PENDING'&&a.author_id!==user?.id&&<div className="mt-3 flex gap-3">{[['ACCEPTED','Đồng ý lịch'],['DECLINED','Từ chối lịch']].map(([state,label])=><Button key={state} size="sm" variant="outline" isLoading={busy} onClick={()=>run(()=>apiClient(base+`/appointments/${a.id}/response`,{method:'POST',body:JSON.stringify({state,revision:thread.data.revision})}),'Đã phản hồi lịch hẹn.')}>{label}</Button>)}</div>}</div>)}</div>
 <details><summary className="min-h-11 cursor-pointer py-3 text-sm font-medium text-primary">Đề xuất lịch mới hoặc lịch thay thế</summary><form className="mt-3 space-y-4" onSubmit={propose} onChange={()=>{appointmentKey.current=crypto.randomUUID();}}><div className="grid gap-4 sm:grid-cols-2"><Input label="Bắt đầu" type="datetime-local" name="start" required/><Input label="Kết thúc" type="datetime-local" name="end" required/></div><Input label="Nội dung và địa điểm hẹn" name="note" maxLength={1000} required/><Button type="submit" variant="outline" isLoading={busy}>Gửi lịch đề xuất</Button></form></details></>}
 </>}
 <ContextAiPanel key={`${user?.id}:${type}:${id}`} type={type} id={id} sourceVersion={JSON.stringify([sourceVersion,thread.data,operations.data])} onDraft={draft=>{setBody(previous=>previous?previous+'\n\n'+draft:draft);messageKey.current=crypto.randomUUID();}}/>
 </>;
 return collapsible ? <details className="group/discussion border-t border-border">
   <summary className="flex min-h-16 cursor-pointer list-none items-center justify-between gap-4 py-4 text-sm font-semibold text-ink [&::-webkit-details-marker]:hidden"><span>Trao đổi & hình ảnh</span><ChevronDown className="h-4 w-4 shrink-0 text-ink-secondary transition-transform group-open/discussion:rotate-180" aria-hidden="true"/></summary>
   <section aria-label="Trao đổi về sự cố" className="space-y-5 pb-6">{content}</section>
 </details> : <section className="space-y-6 border-t border-border pt-6">
   <div><h2 className="text-lg">{type==='maintenance_request'?'Trao đổi về sự cố':'Trao đổi & lịch hẹn'}</h2><p className="mt-1 text-sm text-ink-secondary">Nội dung và ảnh chỉ hiển thị cho hai bên được quyền xem hồ sơ này.</p></div>{content}
 </section>;
}
