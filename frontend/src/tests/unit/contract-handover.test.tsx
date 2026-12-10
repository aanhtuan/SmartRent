import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { ContractLifecycle } from '../../features/contracts/ContractLifecycle';
import { Contract, Deposit } from '../../shared/types';
const mocks = vi.hoisted(() => ({ getDeposit: vi.fn(), api: vi.fn() }));
vi.mock('../../shared/api/inventoryApi', () => ({ inventoryApi: { getDeposit: mocks.getDeposit } }));
vi.mock('../../shared/api/client', () => ({ apiClient: mocks.api }));
vi.mock('../../shared/utils/businessDate', () => ({ businessDate: () => '2026-12-10' }));
const base = { id: 'contract', status: 'CONFIRMED', start_date: '2026-12-10', end_date: '2027-12-10', deposit_amount: 3200000 } as Contract;
const held = { amount: 3200000, status: 'HELD' } as Deposit;
function show(contract: Contract = base, owner = false) {
    const q = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } });
    render(<QueryClientProvider client={q}><ContractLifecycle contract={contract} owner={owner}/></QueryClientProvider>);
    return q;
}
beforeEach(() => { mocks.getDeposit.mockReset(); mocks.api.mockReset(); mocks.getDeposit.mockResolvedValue(held); mocks.api.mockResolvedValue({}); });
describe('Handover eligibility and recovery', () => {
    it('explains missing deposit and never submits the disabled tenant action', async () => {
        mocks.getDeposit.mockRejectedValue({ status: 404 }); show();
        expect(await screen.findByText(/Chủ trọ cần ghi nhận đủ/)).toHaveTextContent(/3\.200\.000/);
        const button = screen.getByRole('button', { name: 'Xác nhận đã nhận phòng' });
        expect(button).toBeDisabled(); expect(button).toHaveAccessibleDescription(/tiền cọc thực nhận/);
        fireEvent.click(button); expect(mocks.api).not.toHaveBeenCalled();
    });
    it.each([{ ...held, amount: 1000 }, { ...held, status: 'REFUNDED' }, { ...held, status: 'TRANSFERRED' }])('blocks an insufficient or no longer held deposit %j', async deposit => {
        mocks.getDeposit.mockResolvedValue(deposit); show(base, true);
        await screen.findByText(/Chủ trọ cần ghi nhận đủ/);
        expect(screen.getByRole('button', { name: 'Xác nhận đã bàn giao' })).toBeDisabled();
    });
    it('keeps handover disabled while deposit is loading', () => {
        mocks.getDeposit.mockReturnValue(new Promise(() => {})); show();
        expect(screen.getByText('Đang kiểm tra tiền cọc…')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Xác nhận đã nhận phòng' })).toBeDisabled();
    });
    it('recovers after owner records the real deposit and tenant refreshes', async () => {
        mocks.getDeposit.mockRejectedValueOnce({ status: 404 }); show();
        await screen.findByText(/Chủ trọ cần ghi nhận đủ/);
        fireEvent.click(screen.getByRole('button', { name: 'Kiểm tra lại tiền cọc' }));
        await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận đã nhận phòng' })).toBeEnabled());
        fireEvent.click(screen.getByRole('button', { name: 'Xác nhận đã nhận phòng' }));
        await waitFor(() => expect(mocks.api).toHaveBeenCalledWith('/api/contracts/contract/lifecycle', expect.objectContaining({ body: JSON.stringify({ action: 'CONFIRM_HANDOVER' }) })));
    });
    it('shows a recoverable deposit load error', async () => {
        mocks.getDeposit.mockRejectedValue(new Error('offline')); show();
        await screen.findByText(/Không tải được thông tin tiền cọc/);
        expect(screen.getByRole('button', { name: 'Xác nhận đã nhận phòng' })).toBeDisabled();
        mocks.getDeposit.mockResolvedValue(held); fireEvent.click(screen.getByRole('button', { name: 'Kiểm tra lại tiền cọc' }));
        await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận đã nhận phòng' })).toBeEnabled());
    });
    it('allows zero agreed deposit without requesting a receipt', () => {
        show({ ...base, deposit_amount: 0 });
        expect(screen.getByRole('button', { name: 'Xác nhận đã nhận phòng' })).toBeEnabled();
        expect(mocks.getDeposit).not.toHaveBeenCalled();
    });
    it.each([{ start_date: '2026-12-11', message: /Chỉ xác nhận/ }, { end_date: '2026-12-09', message: /Hợp đồng đã hết hạn/ }])('respects contract dates %j', async change => {
        show({ ...base, ...change }); expect(screen.getByText(change.message)).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Xác nhận đã nhận phòng' })).toBeDisabled();
    });
    it('does not repeat an acknowledged handover', async () => {
        show({ ...base, tenant_handover_at: '2026-12-10T03:00:00Z' });
        await waitFor(() => expect(mocks.getDeposit).toHaveBeenCalled());
        expect(screen.getByRole('button', { name: 'Xác nhận đã nhận phòng' })).toBeDisabled();
    });
    it('retains the server explanation if eligibility changes during submission', async () => {
        mocks.api.mockRejectedValue(new Error('Chủ trọ cần ghi nhận đủ tiền cọc thực nhận.')); show();
        await waitFor(() => expect(screen.getByRole('button', { name: 'Xác nhận đã nhận phòng' })).toBeEnabled());
        fireEvent.click(screen.getByRole('button', { name: 'Xác nhận đã nhận phòng' }));
        expect(await screen.findByRole('alert')).toHaveTextContent('Chủ trọ cần ghi nhận đủ tiền cọc thực nhận.');
    });
});
