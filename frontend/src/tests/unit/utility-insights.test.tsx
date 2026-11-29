import {beforeEach,describe,expect,it,vi} from 'vitest';
import {render,screen,fireEvent,waitFor} from '@testing-library/react';
import {MemoryRouter} from 'react-router-dom';
import {QueryClient,QueryClientProvider} from '@tanstack/react-query';
import {UtilityInsightsPage,UtilityAdvicePanel} from '../../features/utility-insights/UtilityInsightsPage';
import {utilityInsightsApi,metricMessage} from '../../features/utility-insights/utilityInsightsApi';
import type {UtilityMonth} from '../../features/utility-insights/utilityInsightsApi';
import {TenantMaintenance} from '../../features/maintenance/TenantMaintenance';
import {maintenanceApi,contractApi} from '../../shared/api';
vi.mock('../../shared/context/AuthContext',()=>({useAuth:()=>({user:{id:'tenant',role:'TENANT'}})}));
const metric={quantity:100,unit_rate:3000,amount:300000,measured_from:'2026-04-30',measured_through:'2026-05-31',measurement_days:31,daily_average:3.2258,baseline_daily_average:2,change_percent:61.29,rate_change_percent:0,status:'HIGH_USAGE'};
const month:UtilityMonth={invoice_id:'invoice',billing_period:'2026-05-01',electricity:metric,water:{...metric,quantity:0,status:'ZERO_BASELINE',change_percent:null,baseline_daily_average:0},rent_amount:1000000,fixed_fees_amount:100000,total_amount:1700000,adjusted:false};
const contract={id:'contract',room_id:'room',tenant_profile_id:'profile',start_date:'2026-01-01',end_date:'2026-12-31',status:'ACTIVE' as const};
function show(node:React.ReactNode,entries?:{pathname:string;state:unknown}[]){return render(<QueryClientProvider client={new QueryClient({defaultOptions:{queries:{retry:false},mutations:{retry:false}}})}><MemoryRouter initialEntries={entries}>{node}</MemoryRouter></QueryClientProvider>);}
beforeEach(()=>vi.restoreAllMocks());
describe('Tenant utility insights',()=>{
 it('shows grounded usage, money and history without calling AI automatically',async()=>{
  vi.spyOn(utilityInsightsApi,'contracts').mockResolvedValue([contract]);
  vi.spyOn(utilityInsightsApi,'get').mockResolvedValue({contract_id:'contract',threshold_percent:50,baseline_periods:3,months:[month]});
  const preview=vi.spyOn(utilityInsightsApi,'preview');show(<UtilityInsightsPage/>);
  await screen.findByText('Mức dùng tăng cao — cần kiểm tra');
  expect(screen.getByRole('list',{name:'Lượng điện theo tháng'})).toBeInTheDocument();
  expect(screen.getByRole('link',{name:'Báo sự cố để kiểm tra'})).toHaveAttribute('href','/tenant/maintenance');
  expect(preview).not.toHaveBeenCalled();
 });
 it('keeps manual checks and statistics when Gemini is unavailable without retry',async()=>{
  const preview=vi.spyOn(utilityInsightsApi,'preview').mockRejectedValue(new Error('503'));
  show(<UtilityAdvicePanel contract="contract" month={month}/>);
  fireEvent.click(screen.getByRole('button',{name:'AI giải thích'}));
  await screen.findByRole('alert');
  expect(screen.getByText(/quan sát đồng hồ/)).toBeVisible();expect(preview).toHaveBeenCalledTimes(1);
 });
 it('shows structured explanation after explicit click',async()=>{
  vi.spyOn(utilityInsightsApi,'preview').mockResolvedValue({summary:'Cần đối chiếu chỉ số.',possible_causes:['Có thể tăng thời gian sử dụng.'],checks:['Kiểm tra số ghi.'],saving_tips:['Theo dõi thiết bị.'],evidence_periods:['2026-05-01'],requires_more_information:true});
  show(<UtilityAdvicePanel contract="contract" month={month}/>);fireEvent.click(screen.getByRole('button',{name:'AI giải thích'}));
  await screen.findByText('Cần đối chiếu chỉ số.');expect(screen.getByText('Cần thêm thông tin để nhận xét chắc chắn hơn.')).toBeVisible();
 });
 it('clears the previous advice when selecting another billing period',async()=>{
  vi.spyOn(utilityInsightsApi,'contracts').mockResolvedValue([contract]);vi.spyOn(utilityInsightsApi,'get').mockResolvedValue({contract_id:'contract',threshold_percent:50,baseline_periods:3,months:[month,{...month,invoice_id:'old',billing_period:'2026-04-01'}]});
  vi.spyOn(utilityInsightsApi,'preview').mockResolvedValue({summary:'Advice for May',possible_causes:[],checks:[],saving_tips:[],evidence_periods:['2026-05-01'],requires_more_information:false});
  show(<UtilityInsightsPage/>);await screen.findByLabelText('Kỳ phân tích');fireEvent.click(screen.getByRole('button',{name:'AI giải thích'}));await screen.findByText('Advice for May');
  fireEvent.change(screen.getByLabelText('Kỳ phân tích'),{target:{value:'2026-04-01'}});await waitFor(()=>expect(screen.queryByText('Advice for May')).not.toBeInTheDocument());
 });
 it('reports empty data and insufficient history without treating them as normal',async()=>{
  expect(metricMessage({...metric,status:'NORMAL',change_percent:50})).toContain('dưới 50%');
  expect(metricMessage({...metric,status:'INSUFFICIENT_HISTORY'})).toContain('Chưa đủ lịch sử');
  vi.spyOn(utilityInsightsApi,'contracts').mockResolvedValue([contract]);vi.spyOn(utilityInsightsApi,'get').mockResolvedValue({contract_id:'contract',threshold_percent:50,baseline_periods:3,months:[]});show(<UtilityInsightsPage/>);await screen.findByText('Chưa có hóa đơn đã phát hành để thống kê.');
 });
 it('prefills an authorized maintenance draft without submitting it',async()=>{
  vi.spyOn(contractApi,'list').mockResolvedValue({items:[contract],page:1,page_size:10});vi.spyOn(maintenanceApi,'list').mockResolvedValue({items:[],page:1,page_size:10});
  const submit=vi.spyOn(maintenanceApi,'submit');
  show(<TenantMaintenance/>,[{pathname:'/tenant/maintenance',state:{utilityDraft:{roomId:'room',description:'Nhờ kiểm tra chỉ số',category:'PLUMBING'}}}]);
  expect(await screen.findByLabelText(/Mô tả sự cố chi tiết/)).toHaveValue('Nhờ kiểm tra chỉ số');expect(submit).not.toHaveBeenCalled();
 });
});
