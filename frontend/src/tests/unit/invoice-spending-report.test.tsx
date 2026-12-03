import { describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { InvoiceSpendingReport, BillingPeriodNavigation } from '../../features/utility-insights/InvoiceSpendingReport';
import type { UtilityMonth } from '../../features/utility-insights/utilityInsightsApi';
import { formatVND } from '../../shared/utils/format';

const metric = {
  quantity: 10, unit_rate: 10000, amount: 100000, measured_from: null, measured_through: null,
  measurement_days: null, daily_average: null, baseline_daily_average: null,
  change_percent: null, rate_change_percent: null, status: 'INSUFFICIENT_HISTORY',
};
const month: UtilityMonth = {
  invoice_id: 'may', billing_period: '2026-05-01', electricity: metric, water: metric,
  rent_amount: 700000, fixed_fees_amount: 100000, total_amount: 1000000, adjusted: false,
};
const moneyText = (amount: number) => formatVND(amount).replace(/\s/g, ' ');

describe('Invoice spending report', () => {
  it('shows all invoice categories and compares against the immediately preceding month', () => {
    const previous = { ...month, invoice_id: 'april', billing_period: '2026-04-01', total_amount: 800000 };
    render(<InvoiceSpendingReport month={month} months={[month, previous]} onSelect={vi.fn()} />);
    const categories = within(screen.getByRole('list', { name: 'Các khoản trong hóa đơn' }));
    for (const label of ['Tiền phòng', 'Tiền điện', 'Tiền nước', 'Phí khác']) {
      expect(categories.getByText(label)).toBeVisible();
    }
    expect(categories.getByText('70%')).toBeVisible();
    expect(screen.getByText('Tăng 25%')).toBeVisible();
    expect(screen.getByText(/chưa phải số tiền đã thanh toán/)).toBeVisible();
  });

  it('does not compare a missing previous month with an older invoice or invent zero-cost months', () => {
    const older = { ...month, invoice_id: 'march', billing_period: '2026-03-01' };
    render(<InvoiceSpendingReport month={month} months={[month, older]} onSelect={vi.fn()} />);
    expect(screen.getByText('Chưa có hóa đơn tháng liền trước')).toBeVisible();
    expect(screen.getByRole('button', { name: '04/2026: chưa có hóa đơn' })).toBeDisabled();
    expect(screen.getByText('Tổng 2/6 tháng có hóa đơn')).toBeVisible();
    expect(screen.getByText(moneyText(2000000))).toBeVisible();
    expect(screen.queryByText('Tăng 0%')).not.toBeInTheDocument();
  });

  it('does not calculate a percentage from a zero previous total', () => {
    const previous = { ...month, invoice_id: 'april', billing_period: '2026-04-01', total_amount: 0 };
    render(<InvoiceSpendingReport month={month} months={[month, previous]} onSelect={vi.fn()} />);
    expect(screen.getByText('Hóa đơn tháng trước bằng 0')).toBeVisible();
    expect(screen.queryByText(/Infinity|NaN/)).not.toBeInTheDocument();
  });

  it('keeps negative adjustments in the amounts and six-month total without drawing false shares', () => {
    const adjusted = { ...month, fixed_fees_amount: -100000, total_amount: 800000, adjusted: true };
    render(<InvoiceSpendingReport month={adjusted} months={[adjusted]} onSelect={vi.fn()} />);
    const categories = within(screen.getByRole('list', { name: 'Các khoản trong hóa đơn' }));
    expect(categories.getByText(moneyText(-100000))).toBeVisible();
    expect(categories.queryByText(/%/)).not.toBeInTheDocument();
    expect(screen.getByText(/Có khoản điều chỉnh giảm hoặc chênh lệch tổng/)).toBeVisible();
    expect(screen.getByRole('img', { name: 'Chưa thể tính tỷ trọng chi phí' })).toBeVisible();
  });

  it('only sums the latest six calendar months and selects an issued month from the chart', () => {
    const select = vi.fn();
    const older = { ...month, invoice_id: 'october', billing_period: '2025-10-01', total_amount: 9000000 };
    const previous = { ...month, invoice_id: 'april', billing_period: '2026-04-01', total_amount: 800000 };
    render(<InvoiceSpendingReport month={month} months={[month, previous, older]} onSelect={select} />);
    expect(screen.getByText(moneyText(1800000))).toBeVisible();
    fireEvent.click(screen.getByRole('button', { name: `Xem hóa đơn tháng 04/2026: ${formatVND(800000)}` }));
    expect(select).toHaveBeenCalledWith('2026-04-01');
    expect(screen.getByRole('button', { name: `Xem hóa đơn tháng 05/2026: ${formatVND(1000000)}` })).toHaveAttribute('aria-pressed', 'true');
  });

  it('navigates across a year boundary and disables unavailable periods', () => {
    const select = vi.fn();
    const current = { ...month, billing_period: '2026-01-01' };
    const previous = { ...month, invoice_id: 'december', billing_period: '2025-12-01' };
    render(<BillingPeriodNavigation months={[current, previous]} selected={current.billing_period} onSelect={select} />);
    fireEvent.click(screen.getByRole('button', { name: 'Xem kỳ 12/2025' }));
    expect(select).toHaveBeenCalledWith('2025-12-01');
    expect(screen.getByRole('button', { name: 'Xem kỳ 02/2026' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Xem kỳ 01/2026' })).toHaveAttribute('aria-pressed', 'true');
  });
});
