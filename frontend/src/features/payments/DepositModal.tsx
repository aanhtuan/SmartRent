import { useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Copy, RefreshCw, Send, Wallet } from 'lucide-react';
import { inventoryApi } from '../../shared/api/inventoryApi';
import { apiClient } from '../../shared/api/client';
import { useAuth } from '../../shared/context/AuthContext';
import { Dialog, Button, Textarea, Skeleton } from '../../shared/components/ui';
import { formatVND, formatDate } from '../../shared/utils/format';
import { LandlordBankModal } from './LandlordBankModal';

interface Props { contractId: string; contractCode?: string; isOpen: boolean; onClose: () => void; isLandlord?: boolean }
const labels: Record<string, string> = { HELD: 'Đã ghi nhận cọc · Chủ trọ đang giữ', REFUNDED: 'Đã hoàn cọc', DEDUCTED: 'Đã hoàn và khấu trừ', TRANSFERRED: 'Đã chuyển sang hợp đồng kế tiếp' };
const unavailable: Record<string, string> = {
  NO_DEPOSIT: 'Hợp đồng này không yêu cầu đóng tiền cọc.',
  UNSPECIFIED: 'Chủ trọ cần bổ sung thỏa thuận tiền cọc trong hợp đồng.',
  RENEWAL: 'Tiền cọc của hợp đồng kế tiếp được xử lý ở mục Gia hạn & trả phòng. Kiểm tra phương án chuyển cọc trước khi đóng thêm.',
  NOT_PAYABLE: 'Hợp đồng hiện chưa nhận tiền cọc mới. Kiểm tra trạng thái và thời hạn với chủ trọ.',
};

function DepositPaymentContent({ contractId, isLandlord, onConfigureBank }: { contractId: string; isLandlord: boolean; onConfigureBank: () => void }) {
  const { user } = useAuth();
  const q = useQueryClient();
  const query = useQuery({ queryKey: ['deposit-payment-instructions', user?.id, contractId], queryFn: () => inventoryApi.depositPaymentInstructions(contractId), refetchInterval: 15000 });
  const [reportOpen, setReportOpen] = useState(false), [note, setNote] = useState('');
  const [confirmed, setConfirmed] = useState(false), [busy, setBusy] = useState(false);
  const [reported, setReported] = useState(false);
  const [error, setError] = useState(''), [success, setSuccess] = useState('');
  const submissionKey = useRef(crypto.randomUUID());
  const data = query.data;

  async function refresh() {
    await Promise.all([
      q.invalidateQueries({ queryKey: ['deposit-payment-instructions'] }),
      q.invalidateQueries({ queryKey: ['contract-deposit', contractId] }),
      q.invalidateQueries({ queryKey: ['case'] }),
      q.invalidateQueries({ queryKey: ['work-inbox'] }),
    ]);
  }
  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (!data || data.status !== 'AWAITING_PAYMENT' || !confirmed || busy || query.isFetching) return;
    setBusy(true); setError(''); setSuccess('');
    try {
      if (isLandlord) {
        await inventoryApi.recordDeposit(contractId, { amount: data.amount! });
        setSuccess('Đã ghi nhận tiền cọc thực nhận. Hai bên có thể tiếp tục bàn giao khi đủ điều kiện.');
      } else {
        const thread = await apiClient<{ revision: number }>(`/api/cases/contract/${contractId}`, { params: { page: 1, page_size: 50 } });
        await inventoryApi.reportDepositPayment(contractId, { submission_key: submissionKey.current, note, revision: thread.revision });
        setSuccess('Đã báo cho chủ trọ kiểm tra. Tiền cọc chỉ được xác nhận sau khi chủ trọ ghi nhận thực nhận. Bạn có thể xem lại thông báo ở phần Trao đổi & lịch hẹn.');
        submissionKey.current = crypto.randomUUID();
        setReported(true);
      }
      setConfirmed(false); setReportOpen(false); setNote('');
      await refresh();
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Chưa gửi được. Thông tin bạn nhập vẫn được giữ; hãy thử lại.');
      await refresh();
    } finally { setBusy(false); }
  }
  async function copy(value: string, label: string) {
    try { await navigator.clipboard.writeText(value); setSuccess(`Đã sao chép ${label}.`); setError(''); }
    catch { setError('Không sao chép được. Bạn có thể chọn và sao chép thông tin đang hiển thị.'); }
  }

  if (query.isPending) return <div role="status"><Skeleton className="h-24"/><span className="sr-only">Đang tải tiền cọc…</span></div>;
  if (query.isError || !data) return <div role="alert" className="space-y-3"><p>Không tải được thông tin đóng cọc.</p><Button variant="outline" onClick={() => query.refetch()}>Thử lại</Button></div>;
  const receipt = data.receipt;
  return <div className="space-y-5">
    <div className="flex flex-wrap items-start justify-between gap-3">
      <div className="space-y-1"><p className="text-sm text-ink-secondary">Tiền cọc thỏa thuận</p><p className="text-xl font-semibold text-ink">{data.amount == null ? 'Chưa có thỏa thuận' : formatVND(data.amount)}</p></div>
      <Button variant="ghost" size="sm" disabled={busy || query.isFetching} leftIcon={<RefreshCw className="h-4 w-4" aria-hidden="true"/>} onClick={() => refresh()}>Cập nhật tiền cọc</Button>
    </div>
    {receipt ? <div className="space-y-2">
      <p className="flex items-center gap-2 font-medium"><CheckCircle2 className="h-5 w-5 shrink-0 text-status-success" aria-hidden="true"/>{labels[receipt.status] ?? receipt.status}</p>
      <p className="text-sm text-ink-secondary">Đã ghi nhận {formatVND(receipt.amount)} ngày {formatDate(receipt.held_at)}.</p>
      {receipt.status === 'HELD' ? <p className="text-sm">{data.amount != null && receipt.amount >= data.amount ? 'Đã đủ tiền cọc. Bạn không cần đóng thêm cho hợp đồng này.' : 'Liên hệ chủ trọ để đối chiếu số tiền cọc đã nhận trước khi đóng thêm.'}</p> : <p className="text-sm">Đã hoàn: {formatVND(receipt.refund_amount)} · Khấu trừ: {formatVND(receipt.deduction_amount)}{receipt.deduction_reason && ` · ${receipt.deduction_reason}`}. Xem xử lý cọc ở mục Gia hạn & trả phòng.</p>}
    </div> : data.status !== 'AWAITING_PAYMENT' ? <p className="text-sm text-ink-secondary">{unavailable[data.status]}</p> : <>
      <p className="text-sm leading-relaxed text-ink-secondary">{isLandlord ? 'Gửi thông tin nhận cọc cho người thuê. Sau khi kiểm tra đã nhận đủ tiền, xác nhận ở bên dưới.' : 'Chuyển khoản theo thông tin bên dưới hoặc nộp trực tiếp cho chủ trọ. Sau khi chuyển khoản, báo cho chủ trọ kiểm tra.'}</p>
      {data.bank_account ? <div className="grid gap-5 sm:grid-cols-[180px_minmax(0,1fr)]">
        <div>{!query.isFetching && data.qr_image_data_url ? <img src={data.qr_image_data_url} alt="Mã QR chuyển khoản tiền cọc" className="mx-auto h-auto w-full max-w-[220px] rounded-xl bg-white"/> : <p role="status" className="text-sm text-ink-secondary">{query.isFetching ? 'Đang cập nhật mã QR…' : 'Chưa tạo được QR. Nhập thông tin chuyển khoản bên cạnh.'}</p>}</div>
        <dl className="min-w-0 space-y-3 text-sm">
          <div><dt className="text-ink-secondary">Ngân hàng</dt><dd className="mt-1 font-medium">{data.bank_account.bank_name}</dd></div>
          <div><dt className="text-ink-secondary">Chủ tài khoản</dt><dd className="mt-1 break-words font-medium">{data.bank_account.account_holder_name}</dd></div>
          <div><dt className="text-ink-secondary">Số tài khoản</dt><dd className="flex flex-wrap items-center gap-2"><span className="min-w-0 break-all font-medium">{data.bank_account.account_number}</span><Button variant="ghost" size="sm" aria-label="Sao chép số tài khoản" onClick={() => copy(data.bank_account!.account_number, 'số tài khoản')}><Copy className="h-4 w-4" aria-hidden="true"/></Button></dd></div>
          <div><dt className="text-ink-secondary">Nội dung chuyển khoản</dt><dd className="flex flex-wrap items-center gap-2"><span className="min-w-0 break-all font-medium">{data.reference}</span><Button variant="ghost" size="sm" aria-label="Sao chép nội dung chuyển khoản" onClick={() => copy(data.reference, 'nội dung chuyển khoản')}><Copy className="h-4 w-4" aria-hidden="true"/></Button></dd></div>
        </dl>
      </div> : <p className="rounded-xl bg-surface-subtle p-4 text-sm leading-relaxed">Chủ trọ chưa cung cấp tài khoản nhận tiền nên chưa có mã QR. {isLandlord ? 'Cấu hình tài khoản bên dưới để người thuê chuyển khoản đúng nơi nhận.' : 'Liên hệ chủ trọ ở phần Trao đổi & lịch hẹn để thống nhất cách đóng cọc.'}</p>}
      {data.bank_account && <p className="text-sm text-ink-secondary">Kiểm tra đúng người nhận, số tiền và nội dung trong ứng dụng ngân hàng trước khi chuyển. Quét QR chưa xác nhận đã đóng cọc.</p>}

      {isLandlord || reportOpen ? <form className="space-y-4 border-t border-border pt-4" onSubmit={submit}>
        {!isLandlord && <Textarea label="Mã giao dịch hoặc ghi chú (nếu có)" value={note} maxLength={1000} onChange={e => { setNote(e.target.value); submissionKey.current = crypto.randomUUID(); }} helperText="Báo chuyển cọc sẽ được gửi vào trao đổi của hợp đồng để chủ trọ kiểm tra."/>}
        <label className="flex cursor-pointer items-start gap-3 py-2 text-sm leading-relaxed"><input type="checkbox" className="mt-1 h-4 w-4 shrink-0 accent-primary" checked={confirmed} onChange={e => setConfirmed(e.target.checked)} required/><span>{isLandlord ? `Tôi đã kiểm tra và thực nhận đủ ${formatVND(data.amount!)} tiền cọc.` : `Tôi đã chuyển ${formatVND(data.amount!)} tiền cọc và muốn báo chủ trọ kiểm tra.`}</span></label>
        <div className="flex flex-wrap gap-3"><Button type="submit" isLoading={busy} disabled={!confirmed || query.isFetching} leftIcon={<Send className="h-4 w-4" aria-hidden="true"/>}>{isLandlord ? 'Xác nhận đã nhận đủ cọc' : 'Gửi báo cho chủ trọ'}</Button>{!isLandlord && <Button variant="ghost" disabled={busy} onClick={() => setReportOpen(false)}>Để sau</Button>}</div>
      </form> : <Button leftIcon={<Send className="h-4 w-4" aria-hidden="true"/>} disabled={reported || query.isFetching} onClick={() => { setReportOpen(true); setConfirmed(false); setError(''); }}>Báo đã chuyển cọc</Button>}
    </>}
    {isLandlord && <Button variant="outline" leftIcon={<Wallet className="h-4 w-4" aria-hidden="true"/>} onClick={onConfigureBank}>{data.status === 'AWAITING_PAYMENT' ? data.bank_account ? 'Đổi tài khoản nhận cọc' : 'Cấu hình tài khoản nhận cọc' : 'Tài khoản nhận tiền'}</Button>}
    {error && <p role="alert" className="text-sm text-status-error">{error}</p>}
    {success && <p role="status" className="text-sm leading-relaxed text-status-success">{success}</p>}
  </div>;
}

export function DepositPaymentPanel({ contractId, isLandlord }: { contractId: string; isLandlord: boolean }) {
  const [bankOpen, setBankOpen] = useState(false);
  return <section aria-label="Tiền cọc" className="space-y-4 border-t border-border pt-6">
    <h2 className="text-lg">Tiền cọc</h2>
    <DepositPaymentContent key={contractId} contractId={contractId} isLandlord={isLandlord} onConfigureBank={() => setBankOpen(true)}/>
    <LandlordBankModal isOpen={bankOpen} onClose={() => setBankOpen(false)}/>
  </section>;
}

export function DepositModal({ contractId, contractCode, isOpen, onClose, isLandlord = true }: Props) {
  const [bankOpen, setBankOpen] = useState(false);
  return <>
    <Dialog isOpen={isOpen && !bankOpen} onClose={onClose} title={`Tiền cọc · ${contractCode || contractId.slice(0, 8)}`} maxWidth="xl">
      {isOpen && <DepositPaymentContent key={contractId} contractId={contractId} isLandlord={isLandlord} onConfigureBank={() => setBankOpen(true)}/>}
      <div className="mt-6 flex justify-end"><Button variant="outline" onClick={onClose}>Đóng</Button></div>
    </Dialog>
    <LandlordBankModal isOpen={isOpen && bankOpen} onClose={() => setBankOpen(false)}/>
  </>;
}
