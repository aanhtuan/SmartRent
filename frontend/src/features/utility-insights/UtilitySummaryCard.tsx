import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { useAuth } from '../../shared/context/AuthContext';
import { formatVND } from '../../shared/utils/format';
import { utilityInsightsApi,highUsage,metricMessage } from './utilityInsightsApi';
export function UtilitySummaryCard({contractId}:{contractId?:string}) {
 const {user}=useAuth();
 const query=useQuery({queryKey:['utility-insights',user?.id,contractId,1],queryFn:()=>utilityInsightsApi.get(contractId!,1),enabled:!!contractId});
 const month=query.data?.months[0];
 return <section className="space-y-3 rounded-card border border-border bg-surface p-5" aria-label="Điện nước tháng này">
  <div className="flex flex-wrap items-center justify-between gap-3"><h2 className="font-semibold text-ink">Điện nước tháng này</h2><Link className="text-link text-sm" to={`/tenant/utility-insights${contractId?'?contract='+contractId:''}`}>Xem thống kê điện nước</Link></div>
  {query.isFetching&&!month?<p role="status">Đang tải điện nước…</p>:query.error?<p role="alert">Chưa tải được thống kê. <button className="text-link" onClick={()=>query.refetch()}>Thử lại</button></p>:!month?<p className="text-sm text-ink-secondary">Chưa có hóa đơn đã phát hành để thống kê.</p>:<>
   <p className="text-xs text-ink-secondary">Kỳ gần nhất: {month.billing_period.slice(0,7)}</p>
   <div className="grid gap-4 sm:grid-cols-3"><p>Điện: <strong>{month.electricity.quantity??'—'} kWh</strong></p><p>Nước: <strong>{month.water.quantity??'—'} m³</strong></p><p>Điện + nước: <strong>{formatVND(Number(month.electricity.amount)+Number(month.water.amount))}</strong></p></div>
   <p className={`text-sm ${highUsage(month)?'text-status-error':'text-ink-secondary'}`}>Điện: {metricMessage(month.electricity)}</p><p className="text-sm text-ink-secondary">Nước: {metricMessage(month.water)}</p>
  </>}
 </section>;
}
