import { AiContent, AiList } from '../contextual-ai/AiContent';
import { AiFeedback, AiLoading } from '../contextual-ai/AiFeedback';
import { ContextAiPanel } from '../contextual-ai/ContextAiPanel';
import { useQuery, useMutation } from '@tanstack/react-query';
import { Link, useSearchParams } from 'react-router-dom';
import { useAuth } from '../../shared/context/AuthContext';
import { invoiceApi } from '../../shared/api/invoiceApi';
import { Button, Skeleton, ErrorState } from '../../shared/components/ui';
import { PageHeader } from '../../shared/components/ui/PageHeader';
import { formatVND, formatDate } from '../../shared/utils/format';
import { utilityInsightsApi, highUsage, metricMessage } from './utilityInsightsApi';
import type { UtilityMonth,UtilityMetric } from './utilityInsightsApi';
import { BillingPeriodNavigation, InvoiceSpendingReport } from './InvoiceSpendingReport';

function Trend({months,title,unit,value}:{months:UtilityMonth[];title:string;unit:string;value:(m:UtilityMonth)=>number|null}) {
 const ordered=[...months].reverse();const max=Math.max(1,...ordered.map(m=>Math.abs(value(m)??0)));
 return <figure className="min-w-0 rounded-card border border-border bg-surface p-4"><figcaption className="mb-4 font-medium">{title} <span className="text-xs text-ink-secondary">({unit})</span></figcaption><ol className="space-y-2" aria-label={title}>{ordered.map(m=>{const v=value(m);return <li key={m.billing_period} className="grid grid-cols-[3rem_1fr_5rem] items-center gap-2 text-xs"><span>{m.billing_period.slice(5,7)}/{m.billing_period.slice(2,4)}</span><span className="h-3 rounded bg-surface-subtle" aria-hidden="true"><span className="block h-full rounded bg-primary" style={{width:`${Math.abs(v??0)/max*100}%`}}/></span><span className="text-right tabular-nums">{v===null?'Thiếu':v.toLocaleString('vi-VN')}</span></li>;})}</ol></figure>;
}
function MetricDetails({title,unit,metric}:{title:string;unit:string;metric:UtilityMetric}) {
 return <article className="space-y-2 rounded-card border border-border bg-surface p-5"><h3 className="font-semibold">{title}</h3><p className="text-2xl font-semibold">{metric.quantity??'—'} <span className="text-sm font-normal">{unit}</span></p><p>{formatVND(Number(metric.amount))} · Đơn giá ghi chỉ số: {metric.unit_rate===null?'—':formatVND(Number(metric.unit_rate))}/{unit}</p>
  <p className={`text-sm ${metric.status==='HIGH_USAGE'?'text-status-error':'text-ink-secondary'}`}>{metricMessage(metric)}</p>
  {metric.measurement_days!==null&&<p className="text-xs text-ink-secondary">Khoảng đo {formatDate(metric.measured_from!)} → {formatDate(metric.measured_through!)} · {metric.measurement_days} ngày · {Number(metric.daily_average).toLocaleString('vi-VN',{maximumFractionDigits:3})} {unit}/ngày</p>}
  {metric.baseline_daily_average!==null&&<p className="text-xs text-ink-secondary">Bình quân 3 kỳ trước: {Number(metric.baseline_daily_average).toLocaleString('vi-VN',{maximumFractionDigits:3})} {unit}/ngày</p>}
  {metric.rate_change_percent!==null&&metric.rate_change_percent!==0&&<p className="text-sm">Đơn giá thay đổi {metric.rate_change_percent}% so với kỳ trước. Giá thay đổi được xét riêng với lượng dùng.</p>}
 </article>;
}
export function UtilityAdvicePanel({contract,month}:{contract:string;month:UtilityMonth}) {
 const advice=useMutation({mutationFn:()=>utilityInsightsApi.preview(contract,month.billing_period),retry:false});
 const lists=advice.data?[['Nguyên nhân có thể',advice.data.possible_causes],['Các bước kiểm tra',advice.data.checks],['Gợi ý tiết kiệm',advice.data.saving_tips]] as const:[];
 return <section className="min-w-0 space-y-5 rounded-card border border-border bg-surface p-4 sm:p-6" aria-label="Gợi ý kiểm tra điện nước"><div className="flex flex-wrap items-center justify-between gap-3"><h2 className="font-semibold text-primary">Gợi ý dành cho bạn</h2><Button onClick={()=>advice.mutate()} isLoading={advice.isPending}>AI giải thích</Button></div>
  <p className="text-sm text-ink-secondary">Phân tích số liệu theo tháng giúp nhận biết thay đổi, chưa thể xác nhận rò rỉ hoặc phát hiện sự cố theo thời gian thực.</p>
  {advice.isPending && <AiLoading />}
  {advice.error&&<AiFeedback error>AI chưa trả được giải thích hợp lệ. Bạn vẫn có thể xem số liệu và làm các bước kiểm tra bên dưới.</AiFeedback>}
  {advice.data&&<div className="min-w-0 space-y-6 border-t border-border pt-5">
    <section className="space-y-3"><h3 className="font-semibold">Giải thích của AI</h3><AiContent text={advice.data.summary}/></section>
    {advice.data.requires_more_information&&<AiFeedback>Cần thêm thông tin để nhận xét chắc chắn hơn.</AiFeedback>}
    {lists.filter(([,items])=>items.length>0).map(([title,items])=><section key={title} className="min-w-0 space-y-3"><h3 className="font-semibold">{title}</h3><AiList items={items}/></section>)}
    <p className="max-w-prose text-sm leading-6 text-ink-secondary">Kỳ được tham chiếu: {advice.data.evidence_periods.map(p=>p.slice(0,7)).join(', ')}. Đây là gợi ý AI; hãy đối chiếu trước khi làm theo.</p>
  </div>}
  <details open={!!advice.error}><summary className="cursor-pointer text-sm font-medium">Các bước kiểm tra cơ bản</summary><ul className="mt-3 list-disc space-y-2 pl-5 text-sm"><li>Đối chiếu chỉ số cũ, mới, ngày ghi và đơn giá trên hóa đơn.</li><li>Kiểm tra thay đổi số người ở hoặc thời gian sử dụng thiết bị trong kỳ.</li><li>Với nước: quan sát đồng hồ khi không dùng nước, kiểm tra vòi và bồn cầu có chảy liên tục không.</li><li>Nếu chưa rõ nguyên nhân, liên hệ chủ trọ để kiểm tra thiết bị và đường ống.</li></ul></details>
 </section>;
}
export function UtilityInsightsPage() {
 const {user}=useAuth();const [params,setParams]=useSearchParams();
 const invoiceId=params.get('invoice');
 const invoice=useQuery({queryKey:['invoice',user?.id,invoiceId],queryFn:()=>invoiceApi.get(invoiceId!),enabled:!!invoiceId,retry:false});
 const contracts=useQuery({queryKey:['tenant-contracts',user?.id,'utility-insights'],queryFn:utilityInsightsApi.contracts});
 const selectedContract=params.get('contract')??invoice.data?.contract_id??contracts.data?.find(c=>c.status==='ACTIVE')?.id??contracts.data?.[0]?.id;
 const query=useQuery({queryKey:['utility-insights',user?.id,selectedContract,12],queryFn:()=>utilityInsightsApi.get(selectedContract!,12),enabled:!!selectedContract&&(!invoiceId||!!invoice.data),retry:false});
 const selectedPeriod=params.get('period')??invoice.data?.billing_period??query.data?.months[0]?.billing_period;
 const month=query.data?.months.find(m=>m.billing_period===selectedPeriod);
 const selected=contracts.data?.find(c=>c.id===selectedContract);
 if(contracts.error||query.error||invoice.error)return <ErrorState title="Không tải được thống kê điện nước" message="Vui lòng kiểm tra quyền truy cập và thử lại." onRetry={()=>{void contracts.refetch();if(selectedContract)void query.refetch();if(invoiceId)void invoice.refetch();}}/>;
 const draft=month&&selected?{roomId:selected.room_id,category:month.water.status==='HIGH_USAGE'?'PLUMBING':month.electricity.status==='HIGH_USAGE'?'ELECTRICITY':'OTHER',description:`Nhờ kiểm tra điện nước kỳ ${month.billing_period.slice(0,7)}: điện ${month.electricity.quantity??'chưa rõ'} kWh, nước ${month.water.quantity??'chưa rõ'} m³. Chưa xác định nguyên nhân; cần đối chiếu chỉ số và kiểm tra thực tế.`}:undefined;
 const selectPeriod=(period:string)=>setParams({contract:selectedContract!,period});
 return <div className="space-y-6"><PageHeader title="Thống kê điện nước" description="Báo cáo hóa đơn theo tháng: tiền phòng, điện, nước và phí khác trong hợp đồng của bạn."/>
  {contracts.isPending?<Skeleton className="h-24"/>:!contracts.data?.length?<p>Chưa có hợp đồng để thống kê.</p>:<div className="grid gap-4 rounded-card border border-border bg-surface p-5 sm:grid-cols-2"><label className="space-y-2 text-sm"><span className="block font-medium">Hợp đồng thống kê</span><select className="field-control w-full" value={selectedContract??''} onChange={e=>setParams({contract:e.target.value})}>{contracts.data.map(c=><option key={c.id} value={c.id}>{formatDate(c.start_date)} – {formatDate(c.end_date)} · {c.id.slice(0,8)}</option>)}</select></label>{query.data?.months.length? <label className="space-y-2 text-sm"><span className="block font-medium">Kỳ phân tích</span><select className="field-control w-full" value={selectedPeriod??''} onChange={e=>setParams({contract:selectedContract!,period:e.target.value})}>{query.data.months.map(m=><option key={m.invoice_id} value={m.billing_period}>{m.billing_period.slice(0,7)}</option>)}</select></label>:null}</div>}
  {(!!selectedContract&&query.isPending)||invoice.isFetching?<Skeleton className="h-64"/>:query.data&&!query.data.months.length?<p>Chưa có hóa đơn đã phát hành để thống kê.</p>:query.data&&!month?<p>Kỳ này chưa có dữ liệu thống kê hợp lệ hoặc hóa đơn đã được hủy. Hãy chọn kỳ khác.</p>:month&&<>
   <BillingPeriodNavigation months={query.data!.months} selected={month.billing_period} onSelect={selectPeriod}/>
   <InvoiceSpendingReport month={month} months={query.data!.months} onSelect={selectPeriod}/>
   <ContextAiPanel key={month.invoice_id} type="invoice" id={month.invoice_id} watchSource sourceVersion={JSON.stringify(month)}/>
   <h2 className="pt-2 text-lg font-semibold">Chi tiết sử dụng điện nước</h2>
   {highUsage(month)&&<div role="alert" className="rounded-card border border-status-error p-4"><strong>Mức dùng tăng cao — cần kiểm tra</strong><p className="mt-2 text-sm">Điện hoặc nước tăng từ 50% theo mức dùng/ngày của 3 kỳ trước. Kiểm tra chỉ số và nguyên nhân trước khi kết luận.</p></div>}
   <div className="grid gap-4 md:grid-cols-2"><MetricDetails title="Điện" unit="kWh" metric={month.electricity}/><MetricDetails title="Nước" unit="m³" metric={month.water}/></div>
   <div className="text-sm">{month.adjusted&&<p className="mb-3 text-ink-secondary">Chi phí đã gồm điều chỉnh có lịch sử; lượng tiêu thụ giữ theo chỉ số đo.</p>}<div className="flex flex-wrap gap-4"><Link className="text-link" to={`/cases/invoice/${month.invoice_id}`}>Mở hóa đơn</Link>{draft&&selected?.status==='ACTIVE'&&<Link className="text-link" to="/tenant/maintenance" state={{utilityDraft:draft}}>Báo sự cố để kiểm tra</Link>}</div></div>
   <div className="grid min-w-0 gap-4 lg:grid-cols-3"><Trend months={query.data!.months} title="Lượng điện theo tháng" unit="kWh" value={m=>m.electricity.quantity===null?null:Number(m.electricity.quantity)}/><Trend months={query.data!.months} title="Lượng nước theo tháng" unit="m³" value={m=>m.water.quantity===null?null:Number(m.water.quantity)}/><Trend months={query.data!.months} title="Chi phí điện nước theo tháng" unit="đồng" value={m=>Number(m.electricity.amount)+Number(m.water.amount)}/></div>
   <UtilityAdvicePanel key={`${selectedContract}:${JSON.stringify(month)}`} contract={selectedContract!} month={month}/>
  </>}
 </div>;
}
