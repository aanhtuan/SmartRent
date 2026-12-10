import {beforeEach,describe,expect,it,vi} from 'vitest';
import {render,screen,fireEvent,waitFor} from '@testing-library/react';
import {QueryClient,QueryClientProvider} from '@tanstack/react-query';
import {MaintenanceActions} from '../../features/maintenance/MaintenanceActions';
import {maintenanceApi} from '../../shared/api/maintenanceApi';
import {Maintenance} from '../../shared/types';
import {technicianApi} from '../../shared/api/technicianApi';
vi.mock('../../shared/context/AuthContext',()=>({useAuth:()=>({user:{id:'actor'}})}));
const item:Maintenance={id:'request',room_id:'room',original_description:'Vòi rò nước',category:'PLUMBING',priority:'MEDIUM',ai_summary:null,ai_confidence:null,ai_missing_information:[],ai_classification_status:'NOT_REQUESTED',status:'AWAITING_CONFIRMATION',workflow_revision:2,completion_note:'Đã thay gioăng',cancellation_reason:null,created_at:'2026-11-17T00:00:00Z',updated_at:'2026-11-17T01:00:00Z'};
function show(m:Maintenance,owner:boolean){const q=new QueryClient({defaultOptions:{queries:{retry:false}}});return render(<QueryClientProvider client={q}><MaintenanceActions item={m} owner={owner}/></QueryClientProvider>);}
describe('Bilateral maintenance workflow',()=>{
 beforeEach(()=>{vi.restoreAllMocks();vi.spyOn(technicianApi,'assignment').mockResolvedValue(null);});
 it('directs an assigned job through report review instead of manual handover',async()=>{
  vi.mocked(technicianApi.assignment).mockResolvedValue({id:'assignment',request_id:'request',technician_id:'tech',instructions:'Kiểm tra',assigned_by:'actor',created_at:'2026-12-10T00:00:00Z',ended_at:null});
  show({...item,status:'PROCESSING'},true);
  await screen.findByText(/Đang giao thợ thực hiện/);
  expect(screen.queryByRole('button',{name:'Báo xử lý xong, chờ xác nhận'})).toBeNull();
 });
 it('owner cannot complete an awaiting request',()=>{show(item,true);expect(screen.queryByRole('button',{name:'Xác nhận đã giải quyết'})).toBeNull();expect(screen.getByText(/Đang chờ người thuê kiểm tra/)).toBeInTheDocument();});
 it('failed reopen preserves note and retry key',async()=>{const spy=vi.spyOn(maintenanceApi,'updateStatus').mockRejectedValueOnce(new Error('Mất kết nối')).mockResolvedValueOnce({...item,status:'PROCESSING'});show(item,false);fireEvent.change(screen.getByLabelText('Phản hồi sau sửa chữa'),{target:{value:'Vẫn rò khi sử dụng'}});fireEvent.click(screen.getByRole('button',{name:'Chưa đạt, yêu cầu xử lý tiếp'}));await screen.findByText('Mất kết nối');expect(screen.getByLabelText('Phản hồi sau sửa chữa')).toHaveValue('Vẫn rò khi sử dụng');fireEvent.click(screen.getByRole('button',{name:'Chưa đạt, yêu cầu xử lý tiếp'}));await waitFor(()=>expect(spy).toHaveBeenCalledTimes(2));expect(spy.mock.calls[0][1].submission_key).toEqual(spy.mock.calls[1][1].submission_key);expect(spy.mock.calls[0][1].revision).toBe(2);});
 it('tenant can confirm without overwriting the outcome note',async()=>{const spy=vi.spyOn(maintenanceApi,'updateStatus').mockResolvedValue({...item,status:'COMPLETED'});show(item,false);fireEvent.click(screen.getByRole('button',{name:'Xác nhận đã giải quyết'}));await waitFor(()=>expect(spy).toHaveBeenCalledWith('request',expect.objectContaining({status:'COMPLETED',revision:2,completion_note:undefined,submission_key:expect.any(String)})));});
 it('reopening a completed request requires a reason',()=>{show({...item,status:'COMPLETED'},false);expect(screen.getByRole('button',{name:'Mở lại yêu cầu'})).toBeDisabled();fireEvent.change(screen.getByLabelText('Lý do cần xử lý tiếp'),{target:{value:'Vấn đề tái diễn'}});expect(screen.getByRole('button',{name:'Mở lại yêu cầu'})).toBeEnabled();});
});
