import {beforeEach,describe,expect,it,vi} from 'vitest';
import {render,screen,fireEvent,waitFor,within} from '@testing-library/react';
import {QueryClient,QueryClientProvider} from '@tanstack/react-query';
import {MemoryRouter} from 'react-router-dom';
import {ContractOperationsPanel} from '../../features/contracts/ContractOperationsPanel';
import {Contract} from '../../shared/types';
const state=vi.hoisted(()=>({role:'LANDLORD',checkout:'DISPUTED'}));
vi.mock('../../shared/context/AuthContext',()=>({useAuth:()=>({user:{id:'user',role:state.role}})}));
const api=vi.hoisted(()=>vi.fn());
vi.mock('../../shared/api/client',()=>({apiClient:api}));
const contract={id:'contract',status:'EXPIRED',end_date:'2026-11-30',start_date:'2026-11-01',monthly_rent:3500000,deposit_amount:3500000} as Contract;
function show(){return render(<MemoryRouter><QueryClientProvider client={new QueryClient({defaultOptions:{queries:{retry:false}}})}><ContractOperationsPanel contract={contract}/></QueryClientProvider></MemoryRouter>);}
describe('Checkout withdrawal',()=>{
 beforeEach(()=>{state.role='LANDLORD';state.checkout='DISPUTED';api.mockReset();api.mockImplementation((_path,options)=>{if(options)return Promise.resolve({});return Promise.resolve({renewal:null,checkout:{revision:4,state:state.checkout,checkout_date:'2026-11-30',refund_amount:3400000,deduction_amount:100000,note:'Original inspection',tenant_response:'Disputed deduction'},checkout_history:[],deposit_transfers:[]});});});
 it('requires confirmation and cancellation sends nothing',async()=>{show();fireEvent.click(await screen.findByRole('button',{name:'Rút biên bản trả phòng'}));expect(screen.getByRole('dialog')).toHaveTextContent('Nội dung và phản hồi cũ vẫn được giữ');fireEvent.click(screen.getByRole('button',{name:'Giữ biên bản'}));expect(screen.queryByRole('dialog')).toBeNull();expect(api.mock.calls.filter(c=>c[1])).toHaveLength(0);});
 it('keeps the dialog on failure and retries the same command key',async()=>{let attempt=0;api.mockImplementation((_path,options)=>{if(options){attempt++;if(attempt===1)return Promise.reject(new Error('Mất kết nối'));state.checkout='SUPERSEDED';return Promise.resolve({});}return Promise.resolve({renewal:null,checkout:{revision:4,state:state.checkout,checkout_date:'2026-11-30',refund_amount:3400000,deduction_amount:100000,note:'Original inspection',tenant_response:'Disputed deduction'},checkout_history:[],deposit_transfers:[]});});show();fireEvent.click(await screen.findByRole('button',{name:'Rút biên bản trả phòng'}));fireEvent.click(screen.getByRole('button',{name:'Xác nhận rút biên bản'}));await within(screen.getByRole('dialog')).findByText('Mất kết nối');fireEvent.click(screen.getByRole('button',{name:'Xác nhận rút biên bản'}));await waitFor(()=>expect(screen.queryByRole('dialog')).toBeNull());const calls=api.mock.calls.filter(c=>c[1]);expect(calls).toHaveLength(2);expect(calls[0][0]).toBe('/api/contracts/contract/operations/checkout/withdraw');expect(JSON.parse(calls[0][1].body)).toEqual(JSON.parse(calls[1][1].body));expect(screen.getByText('Original inspection')).toBeInTheDocument();expect(screen.getByText('Lập hợp đồng kế tiếp')).toBeInTheDocument();});
 it.each(['TENANT','TECHNICIAN'])('hides owner withdrawal from %s',async role=>{state.role=role;show();await screen.findByText('Original inspection');expect(screen.queryByRole('button',{name:'Rút biên bản trả phòng'})).toBeNull();});
 it.each(['AGREED','COMPLETED','SUPERSEDED'])('hides withdrawal for %s',async value=>{state.checkout=value;show();await screen.findByText('Original inspection');expect(screen.queryByRole('button',{name:'Rút biên bản trả phòng'})).toBeNull();});
});
