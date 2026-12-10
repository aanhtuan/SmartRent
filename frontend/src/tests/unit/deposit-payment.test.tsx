import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { DepositPaymentPanel } from '../../features/payments/DepositModal';
import type { DepositPaymentInstructions } from '../../shared/api/inventoryApi';
const mocks = vi.hoisted(() => ({ instructions: vi.fn(), report: vi.fn(), receipt: vi.fn(), api: vi.fn() }));
vi.mock('../../shared/api/inventoryApi', () => ({ inventoryApi: { depositPaymentInstructions: mocks.instructions, reportDepositPayment: mocks.report, recordDeposit: mocks.receipt } }));
vi.mock('../../shared/api/client', () => ({ apiClient: mocks.api }));
vi.mock('../../shared/context/AuthContext', () => ({ useAuth: () => ({ user: { id: 'tenant' } }) }));
vi.mock('../../features/payments/LandlordBankModal', () => ({ LandlordBankModal: ({ isOpen }: { isOpen: boolean }) => isOpen ? <p>Cấu hình ngân hàng</p> : null }));
const unpaid: DepositPaymentInstructions = { amount: 3200000, reference: 'SDCONTRACT', status: 'AWAITING_PAYMENT', bank_account: { bank_name: 'Synthetic Bank', account_number: '123456789', account_holder_name: 'SYNTHETIC OWNER' }, qr_image_data_url: 'data:image/png;base64,AAAA', receipt: null };
function show(owner = false) {
  const q = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
  render(<QueryClientProvider client={q}><DepositPaymentPanel contractId="contract" isLandlord={owner}/></QueryClientProvider>);
  return q;
}
beforeEach(() => { vi.resetAllMocks(); mocks.instructions.mockResolvedValue(unpaid); mocks.report.mockResolvedValue({}); mocks.receipt.mockResolvedValue({}); mocks.api.mockResolvedValue({ revision: 7 }); });
describe('Deposit instructions and confirmation', () => {
  it('shows receiving details and QR; tenant cannot confirm money received', async () => {
    show(); expect(await screen.findByRole('img', { name: 'Mã QR chuyển khoản tiền cọc' })).toBeInTheDocument();
    expect(screen.getByText('123456789')).toBeInTheDocument(); expect(screen.getByText('SDCONTRACT')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Báo đã chuyển cọc' })).toBeEnabled();
    expect(screen.queryByRole('button', { name: 'Xác nhận đã nhận đủ cọc' })).not.toBeInTheDocument();
  });
  it('requires tenant confirmation then sends only a report with current revision', async () => {
    show(); fireEvent.click(await screen.findByRole('button', { name: 'Báo đã chuyển cọc' }));
    const send = screen.getByRole('button', { name: 'Gửi báo cho chủ trọ' }); expect(send).toBeDisabled();
    fireEvent.change(screen.getByLabelText('Mã giao dịch hoặc ghi chú (nếu có)'), { target: { value: 'Synthetic transfer' } });
    fireEvent.click(screen.getByRole('checkbox')); fireEvent.click(send); await screen.findByText(/Đã báo cho chủ trọ kiểm tra/);
    expect(mocks.report).toHaveBeenCalledWith('contract', { submission_key: expect.any(String), note: 'Synthetic transfer', revision: 7 });
    expect(mocks.receipt).not.toHaveBeenCalled(); expect(screen.getByRole('button', { name: 'Báo đã chuyển cọc' })).toBeDisabled();
  });
  it('preserves note and submission key across failed-report retries', async () => {
    mocks.report.mockRejectedValueOnce(new Error('Mất kết nối')); show();
    fireEvent.click(await screen.findByRole('button', { name: 'Báo đã chuyển cọc' }));
    fireEvent.change(screen.getByLabelText('Mã giao dịch hoặc ghi chú (nếu có)'), { target: { value: 'Keep this reference' } });
    fireEvent.click(screen.getByRole('checkbox')); fireEvent.click(screen.getByRole('button', { name: 'Gửi báo cho chủ trọ' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Mất kết nối');
    expect(screen.getByLabelText('Mã giao dịch hoặc ghi chú (nếu có)')).toHaveValue('Keep this reference');
    await waitFor(() => expect(screen.getByRole('button', { name: 'Gửi báo cho chủ trọ' })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: 'Gửi báo cho chủ trọ' }));
    await waitFor(() => expect(mocks.report).toHaveBeenCalledTimes(2));
    expect(mocks.report.mock.calls[0][1].submission_key).toBe(mocks.report.mock.calls[1][1].submission_key);
  });
  it('does not solicit another deposit after money is recorded', async () => {
    mocks.instructions.mockResolvedValue({ ...unpaid, status: 'RECORDED', bank_account: null, qr_image_data_url: null, receipt: { id: 'deposit', amount: 3200000, status: 'HELD', held_at: '2026-12-10T04:25:00Z', refund_amount: 0, deduction_amount: 0 } });
    show(); expect(await screen.findByText(/Bạn không cần đóng thêm/)).toBeInTheDocument();
    expect(screen.queryByRole('img')).not.toBeInTheDocument(); expect(screen.queryByRole('button', { name: 'Báo đã chuyển cọc' })).not.toBeInTheDocument();
  });
  it('explains missing bank configuration without inventing receiving details', async () => {
    mocks.instructions.mockResolvedValue({ ...unpaid, bank_account: null, qr_image_data_url: null }); show();
    expect(await screen.findByText(/Chủ trọ chưa cung cấp tài khoản/)).toBeInTheDocument();
    expect(screen.queryByRole('img')).not.toBeInTheDocument(); expect(screen.queryByText('123456789')).not.toBeInTheDocument();
  });
  it('lets owner configure bank and explicitly confirm actual receipt', async () => {
    mocks.instructions.mockResolvedValue({ ...unpaid, bank_account: null, qr_image_data_url: null }); show(true);
    fireEvent.click(await screen.findByRole('button', { name: 'Cấu hình tài khoản nhận cọc' })); expect(screen.getByText('Cấu hình ngân hàng')).toBeInTheDocument();
    const confirm = screen.getByRole('button', { name: 'Xác nhận đã nhận đủ cọc' }); expect(confirm).toBeDisabled();
    fireEvent.click(screen.getByRole('checkbox')); fireEvent.click(confirm);
    await waitFor(() => expect(mocks.receipt).toHaveBeenCalledWith('contract', { amount: 3200000 })); expect(mocks.report).not.toHaveBeenCalled();
  });
  it.each(['NO_DEPOSIT', 'UNSPECIFIED', 'RENEWAL', 'NOT_PAYABLE'])('offers no payment action in %s state', async status => {
    mocks.instructions.mockResolvedValue({ ...unpaid, status, bank_account: null, qr_image_data_url: null }); show();
    await screen.findByText('Tiền cọc thỏa thuận'); expect(screen.queryByRole('img')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Báo đã chuyển cọc' })).not.toBeInTheDocument();
  });
  it('recovers a failed load and hides stale QR during refresh', async () => {
    mocks.instructions.mockRejectedValueOnce(new Error('offline')); show();
    expect(await screen.findByRole('alert')).toHaveTextContent('Không tải được thông tin đóng cọc');
    fireEvent.click(screen.getByRole('button', { name: 'Thử lại' })); await screen.findByRole('img');
    mocks.instructions.mockReturnValueOnce(new Promise(() => {})); fireEvent.click(screen.getByRole('button', { name: 'Cập nhật tiền cọc' }));
    await screen.findByText('Đang cập nhật mã QR…'); expect(screen.queryByRole('img')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Báo đã chuyển cọc' })).toBeDisabled();
  });
  it('copying details does not disable payment reporting', async () => {
    Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText: vi.fn().mockResolvedValue(undefined) } });
    show(); fireEvent.click(await screen.findByRole('button', { name: 'Sao chép số tài khoản' })); await screen.findByText('Đã sao chép số tài khoản.');
    expect(screen.getByRole('button', { name: 'Báo đã chuyển cọc' })).toBeEnabled();
  });
});
