import {useState} from 'react';
import {Link} from 'react-router-dom';
import {useQuery,useQueryClient} from '@tanstack/react-query';
import {inventoryApi} from '../../shared/api';
import {Dialog,Button,Input,Skeleton} from '../../shared/components/ui';
import {formatVND,formatDate} from '../../shared/utils/format';
interface Props{contractId:string;contractCode?:string;isOpen:boolean;onClose:()=>void;isLandlord?:boolean}
const labels:Record<string,string>={HELD:'Đang giữ cọc',REFUNDED:'Đã hoàn cọc',DEDUCTED:'Đã hoàn và khấu trừ',TRANSFERRED:'Đã chuyển sang hợp đồng kế tiếp'};
export function DepositModal({contractId,contractCode,isOpen,onClose,isLandlord=true}:Props){
 const q=useQueryClient(),[amount,setAmount]=useState(''),[error,setError]=useState(''),[busy,setBusy]=useState(false);
 const query=useQuery({queryKey:['contract-deposit',contractId],queryFn:async()=>{try{return await inventoryApi.getDeposit(contractId);}catch(e){if((e as {status?:number}).status===404)return null;throw e;}},enabled:isOpen});
 const d=query.data;
 return <Dialog isOpen={isOpen} onClose={onClose} title={`Tiền cọc · ${contractCode||contractId.slice(0,8)}`} maxWidth="md"><div className="space-y-4">
 {query.isPending?<Skeleton className="h-32"/>:query.isError?<p role="alert">Không tải được tiền cọc. <button onClick={()=>query.refetch()}>Thử lại</button></p>:d?<><p className="font-medium">{labels[d.status]}</p><p>Số cọc: <strong>{formatVND(d.amount)}</strong></p><p className="text-sm text-ink-secondary">Ghi nhận: {formatDate(d.held_at)}</p>{d.status!=='HELD'&&<p className="text-sm">Đã hoàn: {formatVND(d.refund_amount)} · Khấu trừ: {formatVND(d.deduction_amount)}{d.deduction_reason&&` · ${d.deduction_reason}`}</p>}</>:<><p>Chưa có khoản cọc được ghi nhận.</p>{isLandlord&&<form className="space-y-3" onSubmit={async e=>{e.preventDefault();setBusy(true);setError('');try{await inventoryApi.recordDeposit(contractId,{amount:Number(amount)});await q.invalidateQueries({queryKey:['contract-deposit',contractId]});}catch(e){setError(e instanceof Error?e.message:'Không ghi nhận được tiền cọc.');}finally{setBusy(false);}}}><Input label="Tiền cọc thực nhận (đồng)" type="number" min={0} step={1} required value={amount} onChange={e=>setAmount(e.target.value)} helperText="Số tiền phải khớp thỏa thuận hợp đồng. Chỉ ghi nhận sau khi đã nhận tiền."/><Button type="submit" isLoading={busy}>Ghi nhận tiền cọc thực nhận</Button></form>}</>}
 {error&&<p role="alert" className="text-sm text-status-error">{error}</p>}
 <p className="text-sm text-ink-secondary">Hoàn cọc hoặc chuyển cọc cần hai bên xác nhận trong hồ sơ hợp đồng và chứng từ tiền thực tế.</p><Link className="text-link inline-flex min-h-11 items-center" to={`/cases/contract/${contractId}`} onClick={onClose}>Mở hồ sơ gia hạn và trả phòng</Link><div className="flex justify-end"><Button variant="outline" onClick={onClose}>Đóng</Button></div></div></Dialog>;
}
