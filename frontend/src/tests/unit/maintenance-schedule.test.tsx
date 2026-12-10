import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { MaintenanceSchedule } from '../../features/coordination/MaintenanceSchedule';
import { CaseAppointment, CaseThread } from '../../features/coordination/caseTypes';

const mocks = vi.hoisted(() => ({ api: vi.fn(), user: { id: 'owner', role: 'LANDLORD' } }));
vi.mock('../../shared/api/client', () => ({ apiClient: mocks.api }));
vi.mock('../../shared/context/AuthContext', () => ({ useAuth: () => ({ user: mocks.user }) }));
const base = '/api/cases/maintenance_request/repair';
const empty: CaseThread = { revision: 4, messages: [], appointments: [] };
const proposal: CaseAppointment = { id: 'slot', author_id: 'owner', starts_at: '2099-12-11T07:00:00Z', ends_at: '2099-12-11T08:00:00Z', note: 'Phòng 102, kiểm tra vòi nước.', state: 'PENDING' };
function show(thread: CaseThread | Error = empty) {
  mocks.api.mockImplementation(() => thread instanceof Error ? Promise.reject(thread) : Promise.resolve(thread));
  const query = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  render(<QueryClientProvider client={query}><MaintenanceSchedule id="repair"/></QueryClientProvider>);
}
async function fill(day = '2099-12-11', start = '14:00', end = '15:00') {
  await screen.findByRole('form', { name: 'Đề xuất lịch đến sửa chữa' });
  fireEvent.change(screen.getByLabelText(/Ngày đến sửa/), { target: { value: day } });
  fireEvent.change(screen.getByLabelText(/Từ giờ/), { target: { value: start } });
  fireEvent.change(screen.getByLabelText(/Đến giờ/), { target: { value: end } });
  fireEvent.change(screen.getByLabelText(/Địa điểm và nội dung sửa chữa/), { target: { value: proposal.note } });
}
function writes() { return mocks.api.mock.calls.filter(([, options]) => options?.method === 'POST'); }
beforeEach(() => { mocks.api.mockReset(); mocks.user.id = 'owner'; mocks.user.role = 'LANDLORD'; });
afterEach(() => { vi.restoreAllMocks(); });

describe('Repair visit scheduling', () => {
  it('shows an actionable empty state without writing anything', async () => {
    show(); expect(await screen.findByText('Chưa có lịch đến sửa')).toBeVisible();
    expect(screen.getByLabelText(/Ngày đến sửa/)).toBeRequired();
    expect(writes()).toHaveLength(0);
  });
  it('submits Vietnam wall-clock time as UTC, with current revision and a submission key', async () => {
    show(); await fill();
    fireEvent.submit(screen.getByRole('form'));
    await waitFor(() => expect(writes()).toHaveLength(1));
    expect(writes()[0][0]).toBe(base + '/appointments');
    expect(JSON.parse(writes()[0][1].body)).toMatchObject({ starts_at: new Date(proposal.starts_at).toISOString(), ends_at: new Date(proposal.ends_at).toISOString(), revision: 4, note: proposal.note, submission_key: expect.any(String) });
    await screen.findByText(/Đã gửi đề xuất cho người thuê/);
    expect(screen.getByLabelText(/Ngày đến sửa/)).toHaveValue('');
  });
  it.each([['2099-12-11', '15:00', '14:00', /Giờ kết thúc phải sau/], ['2020-12-11', '14:00', '15:00', /Giờ đến sửa phải ở tương lai/]])('blocks invalid interval %s %s–%s', async (day, start, end, message) => {
    show(); await fill(day, start, end); fireEvent.submit(screen.getByRole('form'));
    expect(await screen.findByRole('alert')).toHaveTextContent(message); expect(writes()).toHaveLength(0);
  });
  it('preserves input and submission key across a failed response and retry', async () => {
    show(); await fill(); let fail = true;
    mocks.api.mockImplementation((_url: string, options?: { method?: string }) => options?.method === 'POST' && fail ? Promise.reject(new Error('Mất kết nối.')) : Promise.resolve(empty));
    fireEvent.submit(screen.getByRole('form')); await screen.findByRole('alert');
    expect(screen.getByLabelText(/Từ giờ/)).toHaveValue('14:00');
    expect(screen.getByLabelText(/Địa điểm và nội dung sửa chữa/)).toHaveValue(proposal.note);
    await waitFor(() => expect(screen.getByRole('button', { name: 'Gửi đề xuất lịch' })).toBeEnabled());
    fail = false; fireEvent.submit(screen.getByRole('form')); await screen.findByText(/Đã gửi đề xuất/);
    expect(writes()).toHaveLength(2);
    expect(JSON.parse(writes()[1][1].body).submission_key).toBe(JSON.parse(writes()[0][1].body).submission_key);
  });
  it('does not let the author accept their own proposal', async () => {
    show({ ...empty, appointments: [proposal] });
    expect(await screen.findByText('Chờ người thuê đồng ý')).toBeVisible();
    expect(screen.queryByRole('button', { name: 'Đồng ý lịch này' })).not.toBeInTheDocument();
    expect(screen.getByText(/Gửi lịch mới sẽ thay thế/)).toBeVisible();
  });
  it('can replay an unchanged failed proposal after its start time passes', async () => {
    const clock = vi.spyOn(Date, 'now').mockReturnValue(+new Date('2099-12-11T06:00:00Z'));
    show(); await fill(); let fail = true;
    mocks.api.mockImplementation((_url: string, options?: { method?: string }) => options?.method === 'POST' && fail ? Promise.reject(new Error('Mất phản hồi.')) : Promise.resolve(empty));
    fireEvent.submit(screen.getByRole('form')); await screen.findByRole('alert');
    await waitFor(() => expect(screen.getByRole('button', { name: 'Gửi đề xuất lịch' })).toBeEnabled());
    clock.mockReturnValue(+new Date('2099-12-12T07:01:00Z')); fail = false;
    fireEvent.submit(screen.getByRole('form')); await screen.findByText(/Đã gửi đề xuất/);
    expect(writes()).toHaveLength(2);
    expect(JSON.parse(writes()[1][1].body).submission_key).toBe(JSON.parse(writes()[0][1].body).submission_key);
  });
  it.each([['Đồng ý lịch này', 'ACCEPTED'], ['Không phù hợp', 'DECLINED']])('allows the other party to respond with %s', async (button, state) => {
    mocks.user.id = 'tenant'; mocks.user.role = 'TENANT'; show({ ...empty, appointments: [proposal] });
    fireEvent.click(await screen.findByRole('button', { name: button }));
    await waitFor(() => expect(writes()).toHaveLength(1));
    expect(writes()[0][0]).toBe(base + '/appointments/slot/response');
    expect(JSON.parse(writes()[0][1].body)).toEqual({ state, revision: 4 });
  });
  it('recovers from a forbidden read without showing a writable form', async () => {
    show(new Error('Không có quyền.'));
    expect(await screen.findByRole('alert')).toHaveTextContent('Không tải được lịch sửa chữa');
    expect(screen.queryByRole('form')).not.toBeInTheDocument();
    mocks.api.mockResolvedValue(empty); fireEvent.click(screen.getByRole('button', { name: 'Tải lại lịch' }));
    expect(await screen.findByRole('form')).toBeVisible();
  });
  it('does not fetch or show scheduling controls for a technician', () => {
    mocks.user.role = 'TECHNICIAN'; show();
    expect(mocks.api).not.toHaveBeenCalled(); expect(screen.queryByRole('form')).not.toBeInTheDocument();
  });
});
