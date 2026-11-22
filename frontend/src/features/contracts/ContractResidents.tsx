import { useState } from 'react';
import { useQuery,useMutation,useQueryClient } from '@tanstack/react-query';
import { Users,Plus } from 'lucide-react';
import { apiClient } from '../../shared/api/client';
import { Contract } from '../../shared/types';
import { Button,Input,ErrorState } from '../../shared/components/ui';
import { formatDate } from '../../shared/utils/format';
interface Resident{id:string;full_name:string;phone_number:string|null;move_in:string;move_out:string|null;}
export function ContractResidents({contract,owner}:{contract:Contract;owner:boolean}) {
 const [open,setOpen]=useState(false),[adding,setAdding]=useState(false),[error,setError]=useState('');const q=useQueryClient();
 const query=useQuery({queryKey:['residents',contract.id],queryFn:()=>apiClient<Resident[]>(`/api/contracts/${contract.id}/residents`),enabled:open});
 const mutate=useMutation({mutationFn:(data:{id?:string;body:unknown})=>apiClient(`/api/contracts/${contract.id}/residents${data.id?'/'+data.id:''}`,{method:data.id?'PATCH':'POST',body:JSON.stringify(data.body)}),onSuccess:()=>{setAdding(false);setError('');q.invalidateQueries({queryKey:['residents',contract.id]});q.invalidateQueries({queryKey:['rooms']});},onError:(e:Error & {status?:number})=>setError(e.status===422?'Phòng đã đạt số người tối đa hoặc hợp đồng đã kết thúc.':e.message)});
 const active=!['TERMINATED','EXPIRED','CANCELLED'].includes(contract.status);
 return <details className="mt-4 border-t border-border pt-3" onToggle={e=>setOpen(e.currentTarget.open)}><summary className="inline-flex min-h-10 cursor-pointer items-center gap-2 text-sm font-medium text-primary"><Users className="h-4 w-4"/>Người ở cùng & lịch sử cư trú</summary><p className="my-3 text-sm text-ink-secondary">Người đứng tên hợp đồng là đại diện chịu trách nhiệm thanh toán. Danh sách dưới đây lưu những người ở cùng.</p>
 {error&&<p role="alert" className="my-3 text-sm text-status-error">{error}</p>}
 {query.isPending?<p className="text-sm">Đang tải người ở cùng…</p>:query.error?<ErrorState title="Không tải được danh sách cư trú" message="Vui lòng thử lại." onRetry={()=>query.refetch()}/>:query.data?.length?<ul className="divide-y divide-border">{query.data.map(r=><li key={r.id} className="flex flex-wrap items-center justify-between gap-3 py-3 text-sm"><div><strong>{r.full_name}</strong>{r.phone_number&&<span className="ml-2 text-ink-secondary">{r.phone_number}</span>}<p className="mt-1 text-ink-secondary">Vào ở {formatDate(r.move_in)}{r.move_out?` · Đã rời phòng ${formatDate(r.move_out)}`:''}</p></div>{owner&&active&&!r.move_out&&<Button type="button" variant="outline" size="sm" isLoading={mutate.isPending} onClick={()=>mutate.mutate({id:r.id,body:{move_out:new Date().toLocaleDateString('en-CA')}})}>Ghi nhận rời phòng</Button>}</li>)}</ul>:<p className="my-3 text-sm text-ink-secondary">Chưa có người ở cùng được ghi nhận.</p>}
 {owner&&active&&!adding&&<Button className="mt-3" type="button" variant="outline" size="sm" leftIcon={<Plus className="h-4 w-4"/>} onClick={()=>setAdding(true)}>Thêm người ở cùng</Button>}
 {owner&&adding&&<form className="mt-4 space-y-3 rounded-control bg-surface-subtle p-4" onSubmit={e=>{e.preventDefault();const f=new FormData(e.currentTarget);mutate.mutate({body:{full_name:f.get('name'),phone_number:f.get('phone')||null,move_in:f.get('date')}});}}><Input label="Họ tên người ở cùng" name="name" maxLength={200} required/><Input label="Số điện thoại người ở cùng" name="phone" maxLength={30}/><Input label="Ngày vào ở" name="date" type="date" min={contract.start_date} max={contract.end_date} defaultValue={contract.start_date} required/><div className="flex gap-2"><Button type="submit" isLoading={mutate.isPending}>Lưu người ở cùng</Button><Button type="button" variant="ghost" onClick={()=>setAdding(false)}>Hủy</Button></div></form>}
 </details>;
}
