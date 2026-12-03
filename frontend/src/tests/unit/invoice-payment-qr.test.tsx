import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { InvoicePaymentQr } from '../../features/payments/InvoicePaymentQr';
import { invoiceApi } from '../../shared/api/invoiceApi';
import { Invoice } from '../../shared/types/invoice';

vi.mock('../../shared/context/AuthContext', () => ({ useAuth: () => ({user: {id: 'user'}}) }));
vi.mock('../../shared/components/ui/MediaImage', () => ({ MediaImage: () => <img alt="Mã QR nhận tiền của chủ trọ"/> }));
const invoice = {id:'53a8594c-acee-4b83-b96d-e8c746ff293f',outstanding:2182000,revision:1,issue_state:'ISSUED'} as Invoice;
const qr = {status:'MANUAL' as const,transfer_qr:null,qr:{id:'media',file_name:'Mã QR nhận tiền của chủ trọ',created_at:'2026-11-17T00:00:00Z'}};
function show(owner: boolean) {
  const client = new QueryClient({defaultOptions:{queries:{retry:false}}});
  return render(<QueryClientProvider client={client}><InvoicePaymentQr invoice={invoice} owner={owner}/></QueryClientProvider>);
}
describe('Invoice receiving QR', () => {
  beforeEach(() => vi.restoreAllMocks());
  afterEach(cleanup);
  it('explains missing configuration without giving tenants upload controls', async () => {
    vi.spyOn(invoiceApi,'paymentQr').mockResolvedValue({qr:null,status:'NONE',transfer_qr:null});
    show(false);
    expect(await screen.findByText(/Chủ trọ chưa cung cấp mã QR/)).toBeInTheDocument();
    expect(screen.queryByRole('button',{name:'Lưu mã QR nhận tiền'})).not.toBeInTheDocument();
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
  });
  it('shows current outstanding and a stable invoice reference; copying does not submit payment', async () => {
    vi.spyOn(invoiceApi,'paymentQr').mockResolvedValue(qr);
    const submit=vi.spyOn(invoiceApi,'proof');
    const writeText=vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator,'clipboard',{configurable:true,value:{writeText}});
    show(false);
    await screen.findByRole('img',{name:'Mã QR nhận tiền của chủ trọ'});
    expect(screen.getByText(/2\.182\.000/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button',{name:'Sao chép nội dung chuyển khoản'}));
    await waitFor(() => expect(writeText).toHaveBeenCalledWith('SR53A8594CACEE4B83B96DE8C746FF293F'));
    expect(submit).not.toHaveBeenCalled();
  });
  it('keeps the selected file after upload failure and lets the owner retry', async () => {
    vi.spyOn(invoiceApi,'paymentQr').mockResolvedValue({qr:null,status:'NONE',transfer_qr:null});
    const upload=vi.spyOn(invoiceApi,'uploadPaymentQr').mockRejectedValueOnce(new Error('Mất kết nối')).mockResolvedValueOnce(qr);
    show(true);
    const input=await screen.findByLabelText('Ảnh mã QR nhận tiền');
    const image=new File(['qr'],'qr.png',{type:'image/png'});
    fireEvent.change(input,{target:{files:[image]}});
    fireEvent.click(screen.getByRole('button',{name:'Lưu mã QR nhận tiền'}));
    await screen.findByText('Mất kết nối');
    fireEvent.click(screen.getByRole('button',{name:'Lưu mã QR nhận tiền'}));
    await screen.findByText('Đã lưu mã QR nhận tiền cho hóa đơn này.');
    expect(upload.mock.calls).toEqual([[invoice.id,image],[invoice.id,image]]);
  });
  it('distinguishes fetch failure from missing configuration and supports retry', async () => {
    const get=vi.spyOn(invoiceApi,'paymentQr').mockRejectedValueOnce(new Error('Offline')).mockResolvedValueOnce(qr);
    show(false);
    await screen.findByRole('alert');
    expect(screen.queryByText(/Chủ trọ chưa cung cấp/)).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button',{name:'Thử lại'}));
    await screen.findByRole('img');
    expect(get).toHaveBeenCalledTimes(2);
  });
  it('shows automatic QR only for the exact current ledger snapshot', async () => {
    vi.spyOn(invoiceApi,'paymentQr').mockResolvedValue({...qr,status:'READY',transfer_qr:{
      image_data_url:'data:image/png;base64,cXI=',amount:2182000,reference:'SR53A8594CACEE4B83B96DE8C746FF293F',invoice_revision:1}});
    show(false);
    expect(await screen.findByRole('img',{name:/có sẵn số tiền/})).toBeInTheDocument();
    expect(screen.getByText(/sẽ được điền sẵn/)).toBeInTheDocument();
  });
  it('hides QR when backend ledger has changed and requests a refreshed invoice', async () => {
    vi.spyOn(invoiceApi,'paymentQr').mockResolvedValue({...qr,status:'READY',transfer_qr:{
      image_data_url:'data:image/png;base64,cXI=',amount:1000000,reference:'ref',invoice_revision:2}});
    show(false);
    await screen.findByText(/Hóa đơn đã thay đổi/);
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
  });
  it('does not show a receiving QR for a settled, draft or void invoice', async () => {
    vi.spyOn(invoiceApi,'paymentQr').mockResolvedValue({...qr,status:'NOT_PAYABLE'});
    show(true);
    await screen.findByText(/Mã thanh toán chỉ hiển thị/);
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
  });
  it('discards a delayed old QR when the invoice revision changes', async () => {
    let resolveOld!: (value: Awaited<ReturnType<typeof invoiceApi.paymentQr>>) => void;
    const get = vi.spyOn(invoiceApi,'paymentQr').mockImplementationOnce(() => new Promise(resolve => {resolveOld=resolve;}))
      .mockResolvedValue({...qr,status:'NOT_PAYABLE'});
    const client = new QueryClient({defaultOptions:{queries:{retry:false}}});
    const view = render(<QueryClientProvider client={client}><InvoicePaymentQr invoice={invoice} owner={true}/></QueryClientProvider>);
    await waitFor(() => expect(get).toHaveBeenCalledTimes(1));
    view.rerender(<QueryClientProvider client={client}><InvoicePaymentQr invoice={{...invoice,revision:2,outstanding:0}} owner={true}/></QueryClientProvider>);
    await screen.findByText(/Mã thanh toán chỉ hiển thị/);
    resolveOld({...qr,status:'READY',transfer_qr:{image_data_url:'old',amount:2182000,reference:'ref',invoice_revision:1}});
    await waitFor(() => expect(screen.queryByRole('img')).not.toBeInTheDocument());
    expect(get).toHaveBeenCalledTimes(2);
  });
});
