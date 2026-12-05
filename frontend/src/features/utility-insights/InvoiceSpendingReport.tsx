import { ArrowDown, ArrowUp, ChevronLeft, ChevronRight, Droplets, House, ReceiptText, Wallet, Zap } from 'lucide-react';
import { formatVND } from '../../shared/utils/format';
import type { UtilityMonth } from './utilityInsightsApi';

function shiftPeriod(period: string, offset: number) {
  const [year, month] = period.split('-').map(Number);
  return new Date(Date.UTC(year, month - 1 + offset, 1)).toISOString().slice(0, 10);
}

function periodLabel(period: string) {
  return `${period.slice(5, 7)}/${period.slice(0, 4)}`;
}

const percent = (value: number) => value.toLocaleString('vi-VN', { maximumFractionDigits: 1 });
const compactMoney = (value: number) => new Intl.NumberFormat('vi-VN', {
  notation: 'compact', maximumFractionDigits: 1,
}).format(value);

export function BillingPeriodNavigation({ months, selected, onSelect }: {
  months: UtilityMonth[]; selected: string; onSelect: (period: string) => void;
}) {
  const periods = months.map(month => month.billing_period).sort();
  const index = periods.indexOf(selected);
  const previous = index > 0 ? periods[index - 1] : undefined;
  const next = index >= 0 ? periods[index + 1] : undefined;
  const visible = [previous ?? shiftPeriod(selected, -1), selected, next ?? shiftPeriod(selected, 1)];

  return <nav aria-label="Chuyển tháng báo cáo" className="flex items-center border-b border-border bg-surface px-1 sm:px-4">
    <button type="button" aria-label="Kỳ hóa đơn trước" disabled={!previous} onClick={() => previous && onSelect(previous)}
      className="flex size-11 shrink-0 items-center justify-center rounded-control text-ink-secondary hover:bg-surface-subtle disabled:opacity-30">
      <ChevronLeft size={20} aria-hidden="true" />
    </button>
    <div className="grid min-w-0 flex-1 grid-cols-3">
      {visible.map(period => <button key={period} type="button" aria-label={`Xem kỳ ${periodLabel(period)}`}
        aria-pressed={period === selected} disabled={!periods.includes(period)} onClick={() => onSelect(period)}
        className={`min-h-16 border-b-2 px-1 text-sm font-semibold tabular-nums transition-colors sm:text-lg ${period === selected
          ? 'border-primary text-primary' : 'border-transparent text-ink-secondary hover:bg-surface-subtle disabled:text-ink-muted disabled:opacity-50'}`}>
        {periodLabel(period)}
      </button>)}
    </div>
    <button type="button" aria-label="Kỳ hóa đơn sau" disabled={!next} onClick={() => next && onSelect(next)}
      className="flex size-11 shrink-0 items-center justify-center rounded-control text-ink-secondary hover:bg-surface-subtle disabled:opacity-30">
      <ChevronRight size={20} aria-hidden="true" />
    </button>
  </nav>;
}

function MonthlySpending({ month, months }: { month: UtilityMonth; months: UtilityMonth[] }) {
  const total = Number(month.total_amount);
  const previous = months.find(item => item.billing_period === shiftPeriod(month.billing_period, -1));
  const previousTotal = previous ? Number(previous.total_amount) : null;
  const change = previousTotal !== null && previousTotal > 0 && total >= 0 ? (total - previousTotal) / previousTotal * 100 : null;
  const categories = [
    { label: 'Tiền phòng', amount: Number(month.rent_amount), color: '#A50064', icon: House },
    { label: 'Tiền điện', amount: Number(month.electricity.amount), color: '#E24F2D', icon: Zap },
    { label: 'Tiền nước', amount: Number(month.water.amount), color: '#1C66BB', icon: Droplets },
    { label: 'Phí khác', amount: Number(month.fixed_fees_amount), color: '#7759D2', icon: Wallet },
  ];
  const sum = categories.reduce((amount, category) => amount + category.amount, 0);
  const canShowShares = total > 0 && categories.every(category => category.amount >= 0) && Math.abs(sum - total) < 1;
  const radius = 76;
  const circumference = 2 * Math.PI * radius;
  let cumulativeShare = 0;

  return <section aria-label="Thống kê chi phí hóa đơn" className="min-w-0">
    <h2 className="mb-4 text-lg font-semibold">Thống kê chi phí</h2>
    <div className="rounded-panel border border-border bg-surface p-5 sm:p-6">
      <div className="flex flex-wrap items-start justify-between gap-4 border-b border-border pb-5">
        <div className="flex items-center gap-3">
          <ReceiptText className="shrink-0 text-primary" size={26} aria-hidden="true" />
          <div><p className="text-2xl font-semibold tabular-nums sm:text-3xl">{formatVND(total)}</p>
            <p className="mt-1 text-sm text-ink-secondary">Tổng hóa đơn tháng {periodLabel(month.billing_period)}</p></div>
        </div>
        <div className="text-sm sm:text-right" aria-label="So sánh chi phí tháng trước">
          {change !== null ? <>
            <p className={`flex items-center gap-1 font-semibold tabular-nums sm:justify-end ${change > 0 ? 'text-status-warning' : change < 0 ? 'text-status-success' : 'text-ink-secondary'}`}>
              {change > 0 ? <ArrowUp size={18} aria-hidden="true" /> : change < 0 ? <ArrowDown size={18} aria-hidden="true" /> : null}
              {change === 0 ? 'Không thay đổi' : `${change > 0 ? 'Tăng' : 'Giảm'} ${percent(Math.abs(change))}%`}
            </p><p className="mt-1 text-ink-secondary">So với tháng {periodLabel(previous!.billing_period)}</p>
          </> : <><p className="font-medium">Chưa đủ dữ liệu so sánh</p><p className="mt-1 text-ink-secondary">{previousTotal === 0 ? 'Hóa đơn tháng trước bằng 0' : previousTotal !== null ? 'Có điều chỉnh giảm cần đối chiếu' : 'Chưa có hóa đơn tháng liền trước'}</p></>}
        </div>
      </div>

      <figure className="mx-auto my-6 w-56 sm:w-60" aria-label="Phân bổ chi phí hóa đơn">
        <svg viewBox="0 0 224 224" role="img" aria-label={canShowShares ? 'Tỷ trọng tiền phòng, điện, nước và phí khác' : 'Chưa thể tính tỷ trọng chi phí'}>
          <circle cx="112" cy="112" r={radius} fill="none" className="stroke-border" strokeWidth="28" />
          {canShowShares && categories.filter(category => category.amount > 0).map(category => {
            const share = category.amount / total;
            const offset = -cumulativeShare * circumference;
            cumulativeShare += share;
            return <circle key={category.label} cx="112" cy="112" r={radius} fill="none" stroke={category.color} strokeWidth="28"
              strokeDasharray={`${share * circumference} ${circumference}`} strokeDashoffset={offset} transform="rotate(-90 112 112)">
              <title>{category.label}: {formatVND(category.amount)} · {percent(share * 100)}%</title>
            </circle>;
          })}
          <text x="112" y="106" textAnchor="middle" className="fill-ink-secondary" fontSize="12">{canShowShares ? 'Tổng tỷ trọng' : 'Tổng hóa đơn'}</text>
          <text x="112" y="131" textAnchor="middle" className="fill-ink" fontSize="23" fontWeight="600">{canShowShares ? '100%' : total === 0 ? '0 ₫' : 'Đã điều chỉnh'}</text>
        </svg>
        <figcaption className="sr-only">Số tiền từng khoản được liệt kê bên dưới.</figcaption>
      </figure>

      <ul aria-label="Các khoản trong hóa đơn" className="space-y-5">
        {categories.map(({ label, amount, color, icon: Icon }) => <li key={label} className="flex items-center gap-3">
          <Icon size={21} style={{ color }} className="shrink-0" aria-hidden="true" />
          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-baseline justify-between gap-x-3 gap-y-1 text-sm">
              <span className="font-medium">{label}</span><span className="font-semibold tabular-nums">{formatVND(amount)}</span>
            </div>
            {canShowShares && <div className="mt-2 flex items-center gap-3">
              <span className="h-1.5 flex-1 overflow-hidden rounded-full bg-surface-subtle" aria-hidden="true"><span className="block h-full rounded-full" style={{ backgroundColor: color, width: `${amount / total * 100}%` }} /></span>
              <span className="w-12 text-right text-xs tabular-nums text-ink-secondary">{percent(amount / total * 100)}%</span>
            </div>}
          </div>
        </li>)}
      </ul>
      {!canShowShares && <p className="mt-5 text-sm text-ink-secondary">{total === 0 && sum === 0 ? 'Hóa đơn bằng 0; không tính tỷ trọng.' : 'Có khoản điều chỉnh giảm hoặc chênh lệch tổng; đối chiếu số tiền từng khoản trên hóa đơn.'}</p>}
      <p className="mt-5 border-t border-border pt-4 text-xs leading-relaxed text-ink-secondary">Số tiền trên hóa đơn đã phát hành, gồm điều chỉnh nếu có. Đây là chi phí được tính, chưa phải số tiền đã thanh toán.</p>
    </div>
  </section>;
}

function SixMonthSpending({ months, selected, onSelect }: {
  months: UtilityMonth[]; selected: string; onSelect: (period: string) => void;
}) {
  const latest = months.reduce((period, month) => month.billing_period > period ? month.billing_period : period, selected);
  const window = Array.from({ length: 6 }, (_, index) => {
    const period = shiftPeriod(latest, index - 5);
    return { period, month: months.find(month => month.billing_period === period) };
  });
  const available = window.flatMap(item => item.month ? [item.month] : []);
  const values = available.map(month => Number(month.total_amount));
  const extent = Math.max(1, ...values.map(Math.abs));
  const ceiling = Math.ceil(extent / 4 / 10 ** Math.floor(Math.log10(extent / 4))) * 10 ** Math.floor(Math.log10(extent / 4)) * 4;
  const positive = available.filter(month => Number(month.total_amount) >= 0);
  const total = values.reduce((sum, value) => sum + value, 0);

  return <section aria-label="Chi phí 6 tháng gần đây" className="min-w-0">
    <h2 className="mb-4 text-lg font-semibold">6 tháng gần đây</h2>
    <div className="rounded-panel border border-border bg-surface p-5 sm:p-6">
      <p className="mb-7 text-sm text-ink-secondary">{periodLabel(window[0].period)} – {periodLabel(latest)} · Chọn cột để xem tháng</p>
      <div className="relative pl-10">
        <div aria-hidden="true" className="absolute inset-x-0 top-0 h-56">
          {[4, 3, 2, 1, 0].map(step => <div key={step} className="absolute left-0 right-0 flex items-center" style={{ top: `${(4 - step) * 25}%` }}>
            <span className="w-10 shrink-0 pr-2 text-right text-[10px] tabular-nums text-ink-secondary sm:text-xs">{compactMoney(ceiling * step / 4)}</span><span className="flex-1 border-t border-border" />
          </div>)}
        </div>
        <ol aria-label="Tổng hóa đơn theo tháng" className="relative grid grid-cols-6 gap-1.5 sm:gap-3">
          {window.map(({ period, month }) => {
            const amount = month ? Number(month.total_amount) : null;
            const active = period === selected;
            return <li key={period} className="min-w-0">
              <button type="button" aria-label={amount === null ? `${periodLabel(period)}: chưa có hóa đơn` : `Xem hóa đơn tháng ${periodLabel(period)}: ${formatVND(amount)}`}
                aria-pressed={active} disabled={!month} onClick={() => onSelect(period)} className="group flex min-h-64 w-full flex-col justify-end rounded-control focus-visible:outline-offset-4 disabled:cursor-default">
                <span className="relative flex h-56 w-full items-end justify-center" aria-hidden="true">
                  {amount !== null && amount >= 0 ? <span className={`relative w-full max-w-14 rounded-t-control transition-colors ${active ? 'bg-primary' : 'bg-ink-muted group-hover:bg-primary-light'}`}
                    style={{ height: `${amount / ceiling * 100}%`, minHeight: amount === 0 ? '2px' : '4px' }}>
                    <span className={`absolute -top-6 left-1/2 -translate-x-1/2 whitespace-nowrap text-[10px] font-semibold tabular-nums sm:text-xs ${active ? 'text-primary-dark' : 'text-ink-secondary'}`}>{compactMoney(amount)}</span>
                  </span> : <span className="pb-2 text-sm text-ink-muted">—</span>}
                </span>
                <span className={`mt-3 whitespace-nowrap text-[10px] tabular-nums sm:text-xs ${active ? 'font-semibold text-primary-dark' : 'text-ink-secondary'}`}>{periodLabel(period)}</span>
              </button>
            </li>;
          })}
        </ol>
      </div>
      <div className="mt-6 flex flex-wrap items-baseline justify-between gap-2 border-t border-border pt-5">
        <span className="text-sm text-ink-secondary">Tổng {available.length}/6 tháng có hóa đơn</span><strong className="text-xl tabular-nums">{formatVND(total)}</strong>
      </div>
      {available.length < 6 && <p className="mt-3 text-xs leading-relaxed text-ink-secondary">Tháng chưa có hóa đơn được đánh dấu “—”, không tính là chi phí bằng 0.</p>}
      {positive.length < available.length && <p className="mt-3 text-xs text-ink-secondary">Khoản âm do điều chỉnh vẫn tính vào tổng. Xem số tiền chính xác trong danh sách bên dưới.</p>}
      <details className="mt-4 text-sm"><summary className="text-link">Xem số tiền từng tháng</summary>
        <dl className="mt-3 space-y-2">{window.map(({ period, month }) => <div key={period} className="flex justify-between gap-3"><dt>{periodLabel(period)}</dt><dd className="tabular-nums">{month ? formatVND(Number(month.total_amount)) : 'Chưa có hóa đơn'}</dd></div>)}</dl>
      </details>
    </div>
  </section>;
}

export function InvoiceSpendingReport({ month, months, onSelect }: {
  month: UtilityMonth; months: UtilityMonth[]; onSelect: (period: string) => void;
}) {
  return <div className="grid min-w-0 items-start gap-6 xl:grid-cols-2">
    <MonthlySpending month={month} months={months} />
    <SixMonthSpending months={months} selected={month.billing_period} onSelect={onSelect} />
  </div>;
}
