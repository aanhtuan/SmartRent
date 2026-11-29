import { apiClient } from '../../shared/api/client';
import { contractApi } from '../../shared/api/contractApi';
import type { Contract } from '../../shared/types';
export interface UtilityMetric {
 quantity: number|null; unit_rate: number|null; amount: number;
 measured_from: string|null; measured_through: string|null; measurement_days: number|null;
 daily_average: number|null; baseline_daily_average: number|null;
 change_percent: number|null; rate_change_percent: number|null; status: string;
}
export interface UtilityMonth {
 invoice_id: string; billing_period: string; electricity: UtilityMetric; water: UtilityMetric;
 rent_amount: number; fixed_fees_amount: number; total_amount: number; adjusted: boolean;
}
export interface UtilityInsights { contract_id: string; threshold_percent: number; baseline_periods: number; months: UtilityMonth[] }
export interface UtilityAdvice { summary:string; possible_causes:string[]; checks:string[]; saving_tips:string[]; evidence_periods:string[]; requires_more_information:boolean }
export const utilityInsightsApi = {
 get:(contract:string,months=12)=>apiClient<UtilityInsights>(`/api/contracts/${contract}/utility-insights`,{params:{months}}),
 preview:(contract:string,period:string)=>apiClient<UtilityAdvice>(`/api/contracts/${contract}/utility-insights/ai-preview`,{method:'POST',body:JSON.stringify({billing_period:period})}),
 contracts:async()=>{
  const contracts:Contract[]=[];
  for(let page=1;page<=100;page++) {
   const batch=await contractApi.list({page,page_size:100});contracts.push(...batch.items);
   if(batch.items.length<100)return contracts;
  }
  throw new Error('Danh sách hợp đồng quá dài. Vui lòng liên hệ hỗ trợ.');
 },
};
export const highUsage=(month:UtilityMonth)=>[month.electricity,month.water].some(m=>m.status==='HIGH_USAGE');
export function metricMessage(metric:UtilityMetric) {
 if(metric.status==='HIGH_USAGE')return `Tăng ${Number(metric.change_percent).toLocaleString('vi-VN')}% so với mức dùng/ngày của 3 kỳ trước — cần kiểm tra.`;
 if(metric.status==='NORMAL'&&Number(metric.change_percent)===50)return 'Mức tăng dưới 50% trước khi làm tròn; chưa đạt ngưỡng cảnh báo.';
 if(metric.status==='NORMAL')return `Thay đổi ${Number(metric.change_percent).toLocaleString('vi-VN')}% so với mức dùng/ngày của 3 kỳ trước.`;
 if(metric.status==='ZERO_BASELINE')return 'Mức dùng trước đây bằng 0; không tính phần trăm tăng.';
 if(metric.status==='PARTIAL_PERIOD')return 'Kỳ thuê chưa đủ tháng; không đánh giá bất thường.';
 if(['INVALID_READING','INVALID_INTERVAL'].includes(metric.status))return 'Khoảng đo chưa hợp lệ; cần đối chiếu chỉ số và ngày ghi.';
 if(metric.status==='MISSING_READING')return 'Chưa có chỉ số điện nước cho hóa đơn này.';
 return 'Chưa đủ lịch sử: cần 3 kỳ trước có khoảng đo hợp lệ.';
}
