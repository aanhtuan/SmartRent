import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiClient } from '../../shared/api/client';
import { WorkInboxAiPanel } from '../../features/contextual-ai/WorkInboxAiPanel';

vi.mock('../../shared/context/AuthContext', () => ({useAuth: () => ({user: {id: 'owner', role: 'LANDLORD'}})}));
vi.mock('../../shared/api/client', () => ({apiClient: vi.fn()}));
const preview = {state: 'AVAILABLE', summary: '## Cần đối chiếu\n\n- **Hóa đơn** còn chờ xử lý.', missing_information: ['Kiểm tra chứng từ.'], next_steps: ['Mở hóa đơn gốc.'], items: [{key: 'i1', title: 'Hóa đơn cần kiểm tra', source_type: 'invoice', source_id: 'i1', due_date: '2026-12-05', url: '/cases/invoice/i1'}], counts: {invoice: 25}, total: 25, analyzed: 20, source_version: 'v1', context_is_partial: true, expires_at: new Date(Date.now() + 600000).toISOString()};
function show() {
  const client = new QueryClient({defaultOptions: {queries: {retry: false}}});
  return render(<QueryClientProvider client={client}><MemoryRouter><WorkInboxAiPanel sourceVersion="v1" /></MemoryRouter></QueryClientProvider>);
}
beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(apiClient).mockImplementation(async path => path === '/api/runtime-capabilities' ? {ai_enabled: true} : path === '/api/work-inbox' ? {source_version: 'v1', items: [], total: 25} : preview);
});
describe('Readable inbox AI result', () => {
  it('runs on click and separates AI text, whole-source counts and verified references', async () => {
    show();
    await waitFor(() => expect(screen.getByRole('button', {name: 'Tóm tắt công việc'})).toBeEnabled());
    expect(vi.mocked(apiClient).mock.calls.some(([path]) => path.endsWith('/ai-preview'))).toBe(false);
    fireEvent.click(screen.getByRole('button', {name: 'Tóm tắt công việc'}));
    await screen.findByRole('heading', {name: 'Cần đối chiếu'});
    expect(screen.getByText('20/25 việc')).toBeVisible();
    expect(screen.getByText(/Đây là một phần danh sách/)).toBeVisible();
    expect(screen.getByRole('heading', {name: 'Bước nên kiểm tra'})).toBeVisible();
    fireEvent.click(screen.getByText('Hồ sơ được tham chiếu (1)'));
    expect(screen.getByRole('link', {name: 'Hóa đơn cần kiểm tra'})).toHaveAttribute('href', '/cases/invoice/i1');
    expect(vi.mocked(apiClient).mock.calls.filter(([, options]) => options?.method === 'POST')).toHaveLength(1);
  });
  it('keeps the manual list available when AI fails', async () => {
    vi.mocked(apiClient).mockImplementation(async path => path === '/api/runtime-capabilities' ? {ai_enabled: true} : path === '/api/work-inbox' ? {source_version: 'v1'} : {...preview, state: 'UNAVAILABLE'});
    show();
    await waitFor(() => expect(screen.getByRole('button', {name: 'Tóm tắt công việc'})).toBeEnabled());
    fireEvent.click(screen.getByRole('button', {name: 'Tóm tắt công việc'}));
    await screen.findByText(/Dịch vụ AI đang tạm thời không khả dụng/);
    expect(screen.queryByRole('heading', {name: 'Cần đối chiếu'})).toBeNull();
    expect(screen.getByRole('link', {name: 'Xem danh sách công việc và chuyển trang'})).toHaveAttribute('href', '#work-inbox-list');
  });
});
