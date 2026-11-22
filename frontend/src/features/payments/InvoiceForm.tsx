import { useState } from 'react';
import {useQuery} from '@tanstack/react-query';
import {apiClient} from '../../shared/api/client';
import { Plus,Trash2 } from 'lucide-react';
import { Link } from 'react-router-dom';
import { useLandlordWorkspace } from '../../shared/hooks/useLandlordWorkspace';
import { invoiceApi } from '../../shared/api/invoiceApi';
import { invoiceCategories } from '../../shared/types/invoice';
import { Button,Input,Select,Textarea,ErrorState,Skeleton } from '../../shared/components/ui';
import { formatVND } from '../../shared/utils/format';
export function InvoiceForm({onSaved,onClose}:{onSaved:()=>void;onClose:()=>void}) {
 const data=useLandlordWorkspace();const [busy,setBusy]=useState(false);const [error,setError]=useState('');
 const [selected,setSelected]=useState('');
 const [month,setMonth]=useState(new Date().toLocaleDateString('en-CA').slice(0,7));
 const [lines,setLines]=useState([{category:'RENT',description:'Tiền phòng theo thỏa thuận',amount:''}]);
 const eligible=data.contracts.filter(c=>!['CANCELLED','DRAFT','PENDING_CONFIRMATION'].includes(c.status));
 const selectedId=selected||eligible[0]?.id;
 const quote=useQuery({queryKey:['rent-quote',selectedId,month],queryFn:()=>apiClient<{amount:number;days:number;month_days:number;from:string;through:string}>('/api/invoices/rent-quote',{params:{contract_id:selectedId,billing_period:month+'-01'}}),enabled:!!selectedId&&!!month});
 async function submit(e:React.FormEvent<HTMLFormElement>) {
  e.preventDefault();const f=new FormData(e.currentTarget);setBusy(true);setError('');
  try {await invoiceApi.create({contract_id:f.get('contract'),billing_period:month+'-01',due_date:f.get('due'),adjustment_reason:f.get('reason')||null,items:lines.map(l=>({...l,amount:Number(l.amount)}))});onSaved();}
  catch(e){setError(e instanceof Error?e.message:'Không lưu được hóa đơn. Vui lòng thử lại.');}finally{setBusy(false);}
 }
 if(data.isLoading)return <Skeleton className="h-56"/>;
 if(data.error)return <ErrorState title="Không tải được hợp đồng" message="Vui lòng thử lại." onRetry={()=>data.refetch()}/>;
 if(!eligible.length)return <div className="space-y-4"><p>Chưa có hợp đồng để lập hóa đơn.</p><Link to="/landlord/contracts" className="text-link">Tạo hợp đồng trước</Link></div>;
 const total=lines.reduce((n,l)=>n+Number(l.amount||0),0);
 return <form onSubmit={submit} className="space-y-5">
  {error&&<p role="alert" className="rounded-control bg-status-error-soft p-3 text-sm text-status-error">{error}</p>}
  <Select label="Hợp đồng / phòng" name="contract" value={selectedId??''} onChange={e=>setSelected(e.target.value)} required options={eligible.map(c=>({value:c.id,label:`${data.rooms.find(r=>r.id===c.room_id)?.room_code??'Phòng'} · ${data.tenants.find(t=>t.id===c.tenant_profile_id)?.full_name??'Người thuê'} · ${c.monthly_rent!=null?formatVND(c.monthly_rent):'Chưa có giá'}`}))}/>
  <div className="grid gap-4 sm:grid-cols-2"><Input label="Kỳ hóa đơn" type="month" required value={month} onChange={e=>setMonth(e.target.value)}/><Input label="Hạn thanh toán" type="date" name="due" min={month+'-01'} required/></div>
  {quote.data&&<div className="rounded-control bg-surface-subtle p-4 text-sm"><p>Tiền phòng theo ngày thực tế: <strong>{formatVND(quote.data.amount)}</strong> ({quote.data.days}/{quote.data.month_days} ngày, gồm ngày nhận và trả).</p><Button type="button" variant="outline" size="sm" className="mt-3" onClick={()=>setLines(v=>[{category:'RENT',description:`Tiền phòng ${quote.data!.from} – ${quote.data!.through}`,amount:String(quote.data!.amount)},...v.filter(x=>x.category!=='RENT')])}>Áp dụng tiền phòng đã tính</Button></div>}
  {quote.isError&&<p role="status" className="text-sm text-status-warning">Không tính được tiền phòng kỳ này. Kiểm tra ngày hợp đồng hoặc chọn kỳ khác.</p>}
  <fieldset className="space-y-4"><legend className="mb-3 text-sm font-semibold">Các khoản phải thu</legend>{lines.map((line,i)=><div key={i} className="grid gap-3 rounded-control border border-border p-4 sm:grid-cols-[1fr_1.2fr_1fr_auto]"><Select label={`Khoản ${i+1}`} value={line.category} onChange={e=>setLines(v=>v.map((x,k)=>k===i?{...x,category:e.target.value}:x))} options={Object.entries(invoiceCategories).map(([value,label])=>({value,label}))}/><Input label={`Mô tả khoản ${i+1}`} required maxLength={300} value={line.description} onChange={e=>setLines(v=>v.map((x,k)=>k===i?{...x,description:e.target.value}:x))}/><Input label={`Số tiền khoản ${i+1}`} type="number" min={1} max={9999999999} step={1} required value={line.amount} onChange={e=>setLines(v=>v.map((x,k)=>k===i?{...x,amount:e.target.value}:x))}/><Button className="self-end" type="button" variant="ghost" aria-label={`Bỏ khoản ${i+1}`} disabled={lines.length===1} onClick={()=>setLines(v=>v.filter((_,k)=>k!==i))}><Trash2 className="h-4 w-4"/></Button></div>)}<Button type="button" variant="outline" size="sm" leftIcon={<Plus className="h-4 w-4"/>} disabled={lines.length>=30} onClick={()=>setLines(v=>[...v,{category:'ELECTRICITY',description:'Tiền điện',amount:''}])}>Thêm khoản thu</Button></fieldset>
  <Textarea label="Lý do điều chỉnh / thỏa thuận tháng đầu, cuối" name="reason" maxLength={1000} rows={2} helperText="Tiền phòng được chia theo ngày thực tế của tháng và làm tròn đến đồng. Phí dịch vụ theo thỏa thuận; điện nước theo chỉ số. Khoản điều chỉnh cần ghi rõ lý do."/>
  <div className="flex flex-wrap items-center justify-between gap-4 border-t border-border pt-5"><p className="text-sm">Tổng hóa đơn <strong className="ml-2 text-lg tabular-nums">{formatVND(total)}</strong></p><div className="flex gap-2"><Button type="button" variant="outline" onClick={onClose} disabled={busy}>Hủy</Button><Button type="submit" isLoading={busy}>Lưu bản nháp</Button></div></div>
 </form>;
}
