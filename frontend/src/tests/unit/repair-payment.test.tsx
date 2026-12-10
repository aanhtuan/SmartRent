import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { RepairPaymentPanel } from '../../features/payments/RepairPaymentPanel';
import { repairPaymentApi, RepairPayment } from '../../shared/api/repairPaymentApi';

vi.mock('../../shared/context/AuthContext', () => ({ useAuth: () => ({ user: { id: 'owner', role: 'LANDLORD' } }) }));
vi.mock('../../shared/components/ui/MediaImage', () => ({ MediaImage: () => <span role="img" aria-label="QR nhận phí sửa chữa" /> }));
vi.mock('../../shared/api/repairPaymentApi', () => ({ repairPaymentApi: { list: vi.fn(), confirm: vi.fn(), technician: vi.fn() } }));
const ready: RepairPayment = {
  report_id: 'report', request_id: 'request', amount: 250000, payment_qr_media_id: 'qr',
  work_description: 'Đã thay van và kiểm tra', created_at: '2026-12-10T08:00:00Z', status: 'READY_TO_PAY', revision: 5,
  tenant_feedback: { status: 'COMPLETED', note: 'Đã thử, không còn rò', created_at: '2026-12-10T08:30:00Z' }, receipt: null,
};
function show(technician = false) {
  const q = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 }, mutations: { retry: false } } });
  render(<QueryClientProvider client={q}><RepairPaymentPanel requestId="request" technician={technician} /></QueryClientProvider>);
  return q;
}
beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(repairPaymentApi.list).mockResolvedValue({ items: [ready], page: 1, page_size: 20 });
  vi.mocked(repairPaymentApi.technician).mockResolvedValue({ items: [ready], page: 1, page_size: 20 });
});
describe('Repair settlement after tenant acceptance', () => {
  it.each(['AWAITING_REVIEW', 'AWAITING_TENANT', 'SUPERSEDED', 'REJECTED', 'NO_CHARGE'] as const)('has no payment confirmation or QR while %s', async status => {
    vi.mocked(repairPaymentApi.list).mockResolvedValue({ items: [{ ...ready, status }], page: 1, page_size: 20 });
    show(); await screen.findByText(ready.work_description);
    expect(screen.queryByRole('button', { name: 'Xác nhận đã thanh toán' })).not.toBeInTheDocument();
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
  });
  it('shows tenant feedback and requires reference plus an explicit payment confirmation', async () => {
    vi.mocked(repairPaymentApi.confirm).mockResolvedValue({ ...ready, status: 'PAID' });
    show(); expect(await screen.findByText('Đã thử, không còn rò')).toBeInTheDocument();
    const button = screen.getByRole('button', { name: 'Xác nhận đã thanh toán' }); expect(button).toBeDisabled();
    fireEvent.change(screen.getByLabelText(/Mã giao dịch chuyển khoản/), { target: { value: 'SYNTHETIC-TX' } });
    expect(button).toBeDisabled(); fireEvent.click(screen.getByRole('checkbox')); fireEvent.click(button);
    await waitFor(() => expect(repairPaymentApi.confirm).toHaveBeenCalledWith('request', 'report', {
      transfer_reference: 'SYNTHETIC-TX', note: '', confirmed: true, revision: 5, submission_key: expect.any(String),
    }));
  });
  it('preserves the original key, revision and entered reference after a lost response', async () => {
    vi.mocked(repairPaymentApi.confirm).mockRejectedValueOnce(new Error('Mất kết nối')).mockResolvedValueOnce({ ...ready, status: 'PAID' });
    const q = show(); await screen.findByRole('button', { name: 'Xác nhận đã thanh toán' });
    fireEvent.change(screen.getByLabelText(/Mã giao dịch chuyển khoản/), { target: { value: 'KEEP-TX' } });
    fireEvent.click(screen.getByRole('checkbox')); fireEvent.click(screen.getByRole('button', { name: 'Xác nhận đã thanh toán' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Mất kết nối');
    q.setQueryData(['repair-payments', 'owner', 'request', 1], { items: [{ ...ready, revision: 6 }], page: 1, page_size: 20 });
    expect(screen.getByLabelText(/Mã giao dịch chuyển khoản/)).toHaveValue('KEEP-TX');
    await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận đã thanh toán' })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: 'Xác nhận đã thanh toán' }));
    await waitFor(() => expect(repairPaymentApi.confirm).toHaveBeenCalledTimes(2));
    expect(vi.mocked(repairPaymentApi.confirm).mock.calls[1]).toEqual(vi.mocked(repairPaymentApi.confirm).mock.calls[0]);
  });
  it('keeps completed payment receipts available to a technician without a payment action', async () => {
    vi.mocked(repairPaymentApi.technician).mockResolvedValue({ items: [{ ...ready, status: 'PAID', tenant_feedback: null, payment_qr_media_id: null,
      receipt: { amount: 250000, transfer_reference: 'PAID-TX', note: null, paid_at: '2026-12-10T08:45:00Z' } }], page: 1, page_size: 20 });
    show(true); await screen.findByText('PAID-TX');
    expect(screen.queryByRole('button', { name: 'Xác nhận đã thanh toán' })).not.toBeInTheDocument();
    expect(screen.queryByRole('img')).not.toBeInTheDocument(); expect(repairPaymentApi.list).not.toHaveBeenCalled();
  });
  it('offers a recoverable error without a stale actionable QR', async () => {
    vi.mocked(repairPaymentApi.list).mockRejectedValueOnce(new Error('offline')); show();
    expect(await screen.findByRole('alert')).toHaveTextContent('Không tải được thanh toán');
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' })); await screen.findByRole('img');
  });
});
