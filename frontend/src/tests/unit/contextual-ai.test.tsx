import { act, fireEvent, render, renderHook, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ContextAiPanel, ContextPreview } from '../../features/contextual-ai/ContextAiPanel';
import { useTransientAi } from '../../features/contextual-ai/useTransientAi';
import { apiClient } from '../../shared/api/client';
vi.mock('../../shared/context/AuthContext', () => ({ useAuth: () => ({ user: { id: 'tenant-a', role: 'TENANT' } }) }));
vi.mock('../../shared/api/client', () => ({ apiClient: vi.fn() }));
const response = (): ContextPreview => ({ state: 'AVAILABLE', facts: 'Phải thu: 3100000 đồng', summary: 'Kiểm tra khoản phí trên hóa đơn.', suggestion: 'Xin làm rõ khoản phí bổ sung.', missing_information: [], next_steps: [], fact_items: [], citations: [], source_version: 'v1', context_is_partial: true, expires_at: new Date(Date.now()+600000).toISOString(), model: 'gemma-4-26b-a4b-it' });
function wrapper({children}: {children: React.ReactNode}) {
 const client=new QueryClient({defaultOptions:{queries:{retry:false},mutations:{retry:false}}});
 return <QueryClientProvider client={client}><MemoryRouter>{children}</MemoryRouter></QueryClientProvider>;
}
afterEach(()=>vi.useRealTimers());
beforeEach(()=>{vi.clearAllMocks();vi.mocked(apiClient).mockImplementation(async path=>path==='/api/runtime-capabilities'?{ai_enabled:true}:path.endsWith('/ai-source')?{source_version:'v1'}:response());});
describe('Contextual AI',()=>{
 it.each([
  ['UNAVAILABLE','Dịch vụ AI đang tạm thời không khả dụng.'],
  ['INVALID','Phản hồi AI chưa đáp ứng yêu cầu kiểm tra'],
  ['RATE_LIMITED','Đã đạt giới hạn yêu cầu AI.'],
 ])('distinguishes %s while preserving input and never displaying failed drafts',async(state,message)=>{
  vi.mocked(apiClient).mockImplementation(async path=>path==='/api/runtime-capabilities'?{ai_enabled:true}:path.endsWith('/ai-source')?{source_version:'v1'}:{...response(),state});
  render(<ContextAiPanel type="contract" id="a" sourceVersion="v1" onDraft={vi.fn()}/>,{wrapper});
  await screen.findByRole('button',{name:'Giải thích điều khoản'});
  await waitFor(()=>expect(screen.getByRole('button',{name:'Giải thích điều khoản'})).toBeEnabled());
  fireEvent.change(screen.getByLabelText('Câu hỏi cho trợ lý'),{target:{value:'Giải thích điều khoản cọc giúp tôi.'}});
  fireEvent.click(screen.getByRole('button',{name:'Xem gợi ý AI'}));
  await screen.findByText(new RegExp(message));
  expect(screen.getByLabelText('Câu hỏi cho trợ lý')).toHaveValue('Giải thích điều khoản cọc giúp tôi.');
  expect(screen.queryByRole('button',{name:'Đưa vào ô soạn'})).toBeNull();
  expect(screen.queryByText('Kiểm tra khoản phí trên hóa đơn.')).toBeNull();
  expect(apiClient).toHaveBeenCalledTimes(3);
 });
 it('runs only on click and copying a draft never sends a message',async()=>{
  const draft=vi.fn();render(<ContextAiPanel type="invoice" id="a" sourceVersion="v1" onDraft={draft}/>,{wrapper});
  await screen.findByRole('button',{name:'Giải thích hóa đơn'});
  expect(vi.mocked(apiClient).mock.calls.filter(([p])=>p.endsWith('/ai-preview'))).toHaveLength(0);
  await waitFor(()=>expect(screen.getByRole('button',{name:'Soạn phản hồi'})).toBeEnabled());
  fireEvent.click(screen.getByRole('button',{name:'Soạn phản hồi'}));
  await screen.findByText('Xin làm rõ khoản phí bổ sung.');expect(draft).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button',{name:'Đưa vào ô soạn'}));expect(draft).toHaveBeenCalledWith('Xin làm rõ khoản phí bổ sung.');
  expect(vi.mocked(apiClient).mock.calls.some(([p])=>p.endsWith('/messages'))).toBe(false);
 });
 it('clears advice when input changes and preserves custom input after failure',async()=>{
  render(<ContextAiPanel type="invoice" id="a" sourceVersion="v1"/>,{wrapper});
  await screen.findByRole('button',{name:'Giải thích hóa đơn'});
  await waitFor(()=>expect(screen.getByRole('button',{name:'Giải thích hóa đơn'})).toBeEnabled());
  fireEvent.click(screen.getByRole('button',{name:'Giải thích hóa đơn'}));await screen.findByText('Kiểm tra khoản phí trên hóa đơn.');
  fireEvent.change(screen.getByLabelText('Câu hỏi cho trợ lý'),{target:{value:'Vì sao có phí khác?'}});
  expect(screen.queryByText('Kiểm tra khoản phí trên hóa đơn.')).toBeNull();
  vi.mocked(apiClient).mockRejectedValueOnce(new Error('AI chưa khả dụng'));
  fireEvent.click(screen.getByRole('button',{name:'Xem gợi ý AI'}));await screen.findByRole('alert');
  expect(screen.getByLabelText('Câu hỏi cho trợ lý')).toHaveValue('Vì sao có phí khác?');
 });
 it('discards late responses from another source/account',async()=>{
  let complete!:(r:ContextPreview)=>void;const pending=new Promise<ContextPreview>(resolve=>{complete=resolve;});
  const hook=renderHook(({scope})=>useTransientAi<ContextPreview>(scope),{initialProps:{scope:'tenant-a:invoice-a'}});
  let running!:Promise<void>;act(()=>{running=hook.result.current.run(()=>pending);});
  hook.rerender({scope:'tenant-b:invoice-b'});
  await act(async()=>{complete(response());await running;});
  expect(hook.result.current.data).toBeUndefined();expect(hook.result.current.busy).toBe(false);
 });
 it('invalidates advice when the backend digest of a related source changes',async()=>{
  const client=new QueryClient({defaultOptions:{queries:{retry:false}}});
  render(<QueryClientProvider client={client}><MemoryRouter><ContextAiPanel type="invoice" id="a" sourceVersion="same-invoice"/></MemoryRouter></QueryClientProvider>);
  await screen.findByRole('button',{name:'Giải thích hóa đơn'});
  await waitFor(()=>expect(screen.getByRole('button',{name:'Giải thích hóa đơn'})).toBeEnabled());
  fireEvent.click(screen.getByRole('button',{name:'Giải thích hóa đơn'}));
  await screen.findByText('Kiểm tra khoản phí trên hóa đơn.');
  act(()=>client.setQueryData(['context-ai-source','tenant-a','invoice','a'],{source_version:'previous-invoice-was-updated'}));
  await waitFor(()=>expect(screen.queryByText('Kiểm tra khoản phí trên hóa đơn.')).toBeNull());
 });
 it('expires results after ten minutes',async()=>{
  vi.useFakeTimers();const hook=renderHook(()=>useTransientAi<ContextPreview>('scope'));
  await act(async()=>{await hook.result.current.run(async()=>response());});expect(hook.result.current.data).toBeDefined();
  act(()=>vi.advanceTimersByTime(600001));expect(hook.result.current.data).toBeUndefined();
 });
 it('does not restore an old result when returning to an earlier scope',async()=>{
  const hook=renderHook(({scope})=>useTransientAi<ContextPreview>(scope),{initialProps:{scope:'invoice-a'}});
  await act(async()=>{await hook.result.current.run(async()=>response());});
  expect(hook.result.current.data).toBeDefined();
  hook.rerender({scope:'invoice-b'});
  hook.rerender({scope:'invoice-a'});
  expect(hook.result.current.data).toBeUndefined();
 });
 it('starts a rate-limit cooldown without retries',async()=>{
  const request=vi.fn(async()=>({...response(),state:'RATE_LIMITED'}));const hook=renderHook(()=>useTransientAi<ContextPreview>('scope'));
  await act(async()=>{await hook.result.current.run(request);});expect(hook.result.current.coolingDown).toBe(true);expect(request).toHaveBeenCalledTimes(1);
 });
});
