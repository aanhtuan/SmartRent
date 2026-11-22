import { useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Copy } from 'lucide-react';
import { useAuth } from '../../shared/context/AuthContext';
import { invoiceApi } from '../../shared/api/invoiceApi';
import { Invoice } from '../../shared/types/invoice';
import { Button, Input } from '../../shared/components/ui';
import { MediaImage } from '../../shared/components/ui/MediaImage';
import { formatVND } from '../../shared/utils/format';

export function InvoicePaymentQr({ invoice, owner }: { invoice: Invoice; owner: boolean }) {
  const { user } = useAuth();
  const cache = useQueryClient();
  const fileInput = useRef<HTMLInputElement>(null);
  const [file, setFile] = useState<File | null>(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const key = ['invoice-payment-qr', user?.id, invoice.id];
  const query = useQuery({ queryKey: key, queryFn: () => invoiceApi.paymentQr(invoice.id) });
  const reference = `SR${invoice.id.replaceAll('-', '').toUpperCase()}`;

  async function copy(value: string, label: string) {
    setError('');
    try {
      await navigator.clipboard.writeText(value);
      setMessage(`Đã sao chép ${label}.`);
    } catch {
      setError('Không sao chép được. Bạn có thể chọn và sao chép nội dung trực tiếp.');
    }
  }

  async function save(event: React.FormEvent) {
    event.preventDefault();
    if (!file) return;
    setBusy(true); setError(''); setMessage('');
    try {
      const result = await invoiceApi.uploadPaymentQr(invoice.id, file);
      cache.setQueryData(key, result);
      setFile(null);
      if (fileInput.current) fileInput.current.value = '';
      setMessage('Đã lưu mã QR nhận tiền cho hóa đơn này.');
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : 'Không lưu được mã QR. Hãy thử lại.');
    } finally { setBusy(false); }
  }

  return <section aria-label="Thông tin chuyển khoản" className="space-y-4 border-t border-border pt-5">
    <h3 className="font-semibold">Thông tin chuyển khoản</h3>
    {query.isPending ? <p role="status" className="text-sm text-ink-secondary">Đang tải mã QR nhận tiền…</p>
      : query.isError ? <p role="alert" className="text-sm text-status-error">Không tải được mã QR. <button type="button" className="underline" onClick={() => query.refetch()}>Thử lại</button></p>
      : query.data?.qr ? <div className="grid gap-5 sm:grid-cols-[200px_minmax(0,1fr)]">
        <MediaImage file={query.data.qr} className="mx-auto h-auto w-full max-w-[240px] bg-white"/>
        <div className="min-w-0 space-y-4 text-sm">
          <p>Quét mã QR do chủ trọ cung cấp bằng ứng dụng ngân hàng hoặc ví hỗ trợ. Kiểm tra tên người nhận trước khi chuyển.</p>
          <dl className="space-y-3">
            <div><dt className="text-ink-secondary">Số tiền còn phải thanh toán</dt><dd className="mt-1 flex flex-wrap items-center gap-2"><strong className="tabular-nums">{formatVND(invoice.outstanding)}</strong><Button type="button" size="sm" variant="ghost" aria-label="Sao chép số tiền" onClick={() => copy(String(invoice.outstanding), 'số tiền')}><Copy className="h-4 w-4"/></Button></dd></div>
            <div><dt className="text-ink-secondary">Nội dung chuyển khoản</dt><dd className="mt-1 break-all"><span className="select-all">{reference}</span><Button type="button" size="sm" variant="ghost" aria-label="Sao chép nội dung chuyển khoản" onClick={() => copy(reference, 'nội dung chuyển khoản')}><Copy className="h-4 w-4"/></Button></dd></div>
          </dl>
          <p className="text-ink-secondary">Nhập số tiền thực chuyển và nội dung trên trong ứng dụng thanh toán. Sau đó gửi mã giao dịch ở phần bên dưới để chủ trọ đối soát.</p>
        </div>
      </div> : <p className="text-sm text-ink-secondary">Chủ trọ chưa cung cấp mã QR nhận tiền cho hóa đơn này. Trao đổi với chủ trọ trong hồ sơ hóa đơn để nhận hướng dẫn thanh toán.</p>}
    <p className="text-sm text-ink-secondary">Quét mã hoặc gửi thông tin chuyển khoản chưa làm giảm công nợ. Chủ trọ xác nhận sau khi kiểm tra tiền thực nhận.</p>
    {owner && <form onSubmit={save} className="space-y-3">
      <Input ref={fileInput} label={query.data?.qr ? 'Thay mã QR nhận tiền' : 'Ảnh mã QR nhận tiền'} type="file" accept="image/png,image/jpeg" helperText="PNG hoặc JPG, tối đa 2 MB. Mã QR dùng riêng cho hóa đơn này." disabled={busy} onChange={event => {
        const selected = event.target.files?.[0] ?? null;
        setError(''); setMessage('');
        if (selected && (!['image/png', 'image/jpeg'].includes(selected.type) || selected.size > 2 * 1024 * 1024)) {
          setFile(null); setError('Chọn ảnh PNG hoặc JPG, tối đa 2 MB.'); return;
        }
        setFile(selected);
      }}/>
      <Button type="submit" variant="outline" disabled={!file} isLoading={busy}>Lưu mã QR nhận tiền</Button>
    </form>}
    {message && <p role="status" className="text-sm text-status-success">{message}</p>}
    {error && <p role="alert" className="text-sm text-status-error">{error}</p>}
  </section>;
}
