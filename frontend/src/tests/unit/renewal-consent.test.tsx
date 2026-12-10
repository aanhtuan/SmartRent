import {beforeEach,describe,expect,it,vi} from 'vitest';
import {render,screen,fireEvent,waitFor} from '@testing-library/react';
import {QueryClient,QueryClientProvider} from '@tanstack/react-query';
import {MemoryRouter} from 'react-router-dom';
import {ContractOperationsPanel} from '../../features/contracts/ContractOperationsPanel';
import {Contract,ContractStatus} from '../../shared/types';
const session=vi.hoisted(()=>({role:'TENANT'}));
vi.mock('../../shared/context/AuthContext',()=>({useAuth:()=>({user:{id:'tenant',role:session.role}})}));
const api=vi.hoisted(()=>vi.fn());
vi.mock('../../shared/api/client',()=>({apiClient:api}));
let status:ContractStatus,ready:boolean,confirmed:string|null;
const contract={id:'previous',status:'EXPIRED',start_date:'2026-11-17',end_date:'2026-11-30'} as Contract;
function operations(){return {renewal:{previous_id:'previous',successor_id:'next',successor_status:status,can_confirm_transfer:ready,revision:0,transfer_amount:3500000,successor_deposit:3500000,successor_rent:3500000,transferred_amount:3500000,top_up_amount:0,refund_amount:0,tenant_confirmed_at:confirmed,applied_at:null},checkout:null,checkout_history:[],deposit_transfers:[]};}
function show(){const q=new QueryClient({defaultOptions:{queries:{retry:false}}});render(<MemoryRouter><QueryClientProvider client={q}><ContractOperationsPanel contract={contract}/></QueryClientProvider></MemoryRouter>);return q;}
describe('Renewal deposit consent eligibility',()=>{
 beforeEach(()=>{status='DRAFT';ready=false;confirmed=null;session.role='TENANT';api.mockReset();api.mockImplementation((_path,options)=>options?Promise.resolve({}):Promise.resolve(operations()));});
 it.each(['DRAFT','PENDING_CONFIRMATION'] as ContractStatus[])('explains required signatures and blocks consent for %s',async value=>{status=value;show();const button=await screen.findByRole('button',{name:'Đồng ý phương án chuyển cọc'});expect(button).toBeDisabled();expect(screen.getByText(value==='DRAFT'?'Hợp đồng kế tiếp đang là bản nháp. Chủ trọ cần gửi hai bên xác nhận, sau đó hai bên ký để đồng ý phương án chuyển cọc.':'Cần hai bên ký hợp đồng kế tiếp trước khi đồng ý phương án chuyển cọc.')).toBeInTheDocument();expect(screen.getByRole('link',{name:'Mở hợp đồng kế tiếp để xem điều kiện và ký'})).toHaveAttribute('href','/cases/contract/next');fireEvent.click(button);expect(api.mock.calls.filter(c=>c[1])).toHaveLength(0);});
 it('updates consent eligibility when signatures have been refreshed',async()=>{const q=show();expect(await screen.findByRole('button',{name:'Đồng ý phương án chuyển cọc'})).toBeDisabled();status='CONFIRMED';ready=true;await q.invalidateQueries({queryKey:['contract-operations']});await waitFor(()=>expect(screen.getByRole('button',{name:'Đồng ý phương án chuyển cọc'})).toBeEnabled());fireEvent.click(screen.getByRole('button',{name:'Đồng ý phương án chuyển cọc'}));await waitFor(()=>expect(api.mock.calls.filter(c=>c[1])).toHaveLength(1));expect(api.mock.calls.find(c=>c[1])?.[0]).toBe('/api/contracts/previous/operations/renewal/confirm');});
 it('shows the cancelled successor blocker',async()=>{status='CANCELLED';show();expect(await screen.findByRole('button',{name:'Đồng ý phương án chuyển cọc'})).toBeDisabled();expect(screen.getByText('Hợp đồng kế tiếp đã hủy, không thể xác nhận phương án chuyển cọc.')).toBeInTheDocument();});
 it('keeps server state errors visible without reporting consent success',async()=>{status='CONFIRMED';ready=true;api.mockImplementation((_path,options)=>options?Promise.reject(new Error('Hợp đồng kế tiếp cần được hai bên ký trước khi đồng ý phương án chuyển cọc.')):Promise.resolve(operations()));show();fireEvent.click(await screen.findByRole('button',{name:'Đồng ý phương án chuyển cọc'}));expect(await screen.findByRole('alert')).toHaveTextContent('Hợp đồng kế tiếp cần được hai bên ký');expect(screen.queryByText('Đã lưu kết quả xử lý.')).toBeNull();});
 it('hides consent after it has been recorded',async()=>{status='CONFIRMED';confirmed='2026-12-10T03:00:00Z';show();await screen.findByRole('link',{name:'Mở hợp đồng kế tiếp để xem điều kiện và ký'});expect(screen.queryByRole('button',{name:'Đồng ý phương án chuyển cọc'})).toBeNull();});
 it.each(['LANDLORD','TECHNICIAN'])('does not offer tenant consent to %s',async role=>{status='CONFIRMED';ready=true;session.role=role;show();await screen.findByRole('link',{name:'Mở hợp đồng kế tiếp để xem điều kiện và ký'});expect(screen.queryByRole('button',{name:'Đồng ý phương án chuyển cọc'})).toBeNull();});
});
