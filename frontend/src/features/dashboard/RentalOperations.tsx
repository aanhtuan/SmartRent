import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { propertyApi, roomApi, tenantApi, contractApi, paymentApi, maintenanceApi } from '../../shared/api';
import { PageResponse } from '../../shared/types';
import { Card, Button, ErrorState } from '../../shared/components/ui';
import { formatVND, formatDate } from '../../shared/utils/format';

async function all<T>(fetch: (page: number) => Promise<PageResponse<T>>): Promise<T[]> {
  const result: T[] = [];
  for (let page = 1; page <= 1000000; page++) {
    const batch = await fetch(page);
    result.push(...batch.items);
    if (batch.items.length < 100) return result;
  }
  throw new Error('Danh sách vượt giới hạn phân trang.');
}

export function RentalOperations() {
  const query = useQuery({
    queryKey: ['rental-operations'],
    queryFn: async () => {
      const [properties, tenants, contracts, payments, maintenance] = await Promise.all([
        all(page => propertyApi.list({ page, page_size: 100 })),
        all(page => tenantApi.list({ page, page_size: 100 })),
        all(page => contractApi.list({ page, page_size: 100 })),
        all(page => paymentApi.list({ page, page_size: 100 })),
        all(page => maintenanceApi.list({ page, page_size: 100 })),
      ]);
      const rooms = (await Promise.all(properties.map(p => all(page => roomApi.listByProperty(p.id, { page, page_size: 100 }))))).flat();
      return { properties, tenants, contracts, payments, maintenance, rooms };
    },
  });
  if (query.isError) return <ErrorState title="Không tải được tổng quan vận hành" message="Vui lòng thử lại." onRetry={() => query.refetch()} />;
  if (!query.data) return <p role="status">Đang tải dữ liệu vận hành…</p>;
  const { properties, tenants, contracts, payments, maintenance, rooms } = query.data;
  const today = new Date().toISOString().slice(0, 10);
  const soon = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);
  const current = contracts.filter(c => c.status === 'ACTIVE' && c.start_date <= today && c.end_date >= today);
  const due = payments.filter(p => p.status !== 'PAID');
  const open = maintenance.filter(m => m.status === 'PENDING' || m.status === 'PROCESSING');
  const ending = current.filter(c => c.end_date <= soon);
  const steps = [
    ['/landlord/properties', '1. Chuẩn bị phòng', 'Giá thuê, ảnh, diện tích, nội thất và phí dịch vụ.'],
    ['/landlord/tenants', '2. Tiếp nhận khách', 'Nhận mã từ khách đã đăng ký, xác nhận hồ sơ và thông tin liên hệ.'],
    ['/landlord/contracts', '3. Lập hợp đồng', 'Chọn người đứng tên, phòng, ngày thuê, giá thuê và tiền cọc thỏa thuận.'],
    ['/invoices', '4. Thu tiền hằng tháng', 'Ghi chỉ số, lập hóa đơn, ghi nhận tiền thực thu và theo dõi công nợ.'],
    ['/landlord/maintenance', '5. Chăm sóc người thuê', 'Tiếp nhận báo hỏng, cập nhật tiến độ, thông báo kết quả.'],
    ['/landlord/contracts', '6. Trả phòng', 'Bàn giao, chốt công nợ/cọc rồi kết thúc hợp đồng; giữ toàn bộ lịch sử.'],
  ];
  return <div className="space-y-6">
    <div><h1 className="text-2xl font-bold text-ink">Vận hành thuê trọ</h1><p className="text-sm text-ink-secondary mt-2">Theo dõi vòng đời thuê từ tiếp nhận khách đến trả phòng. Dữ liệu gắn nhãn DEMO là tình huống giả lập, không phải giao dịch thực.</p></div>
    <p className="text-sm"><Link to="/invoices" className="text-primary underline">Hóa đơn từng khoản, thực thu theo ngày nhận & công nợ điện nước</Link> · <Link to="/rental-enquiries" className="text-primary underline">Tiếp nhận khách tìm thuê</Link> · <Link to="/tim-phong" className="text-primary underline">Xem tin đăng công khai</Link></p>
    <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
      {[
        ['Phòng đang thuê', rooms.filter(r => r.status === 'OCCUPIED').length],
        ['Phòng trống', rooms.filter(r => r.status === 'AVAILABLE').length],
        ['Nợ hóa đơn tổng cũ', formatVND(due.reduce((sum,p) => sum + Number(p.amount),0))],
        ['Yêu cầu đang xử lý', open.length],
      ].map(([label,value]) => <Card key={label} className="p-4"><p className="text-xs text-ink-secondary">{label}</p><p className="text-xl font-bold text-primary mt-2">{value}</p></Card>)}
    </div>
    <div className="grid md:grid-cols-3 gap-3">{steps.map(([url,label,text]) => <Link key={label} to={url}><Card hoverable className="p-4 h-full"><h2 className="font-semibold text-ink">{label}</h2><p className="text-sm text-ink-secondary mt-2">{text}</p></Card></Link>)}</div>
    <Card className="p-4 space-y-3"><h2 className="font-semibold text-ink">Hợp đồng sắp kết thúc trong 30 ngày ({ending.length})</h2>
      {ending.length ? ending.map(c => <p key={c.id} className="text-sm">{tenants.find(t=>t.id===c.tenant_profile_id)?.full_name} · {rooms.find(r=>r.id===c.room_id)?.room_code} · {formatDate(c.end_date)}</p>) : <p className="text-sm text-ink-secondary">Không có hợp đồng sắp hết hạn.</p>}
    </Card>
    <Card className="p-4 space-y-3"><h2 className="font-semibold text-ink">Theo dõi từng phòng ({rooms.length})</h2><div className="overflow-x-auto"><table className="w-full text-sm text-left"><thead><tr className="border-b border-border"><th className="p-2">Nhà / phòng</th><th className="p-2">Người đứng tên</th><th className="p-2">Thời hạn thuê</th><th className="p-2">Tiền thuê / tháng</th><th className="p-2">Còn phải thu</th><th className="p-2">Tình trạng</th></tr></thead><tbody>
      {rooms.map(r => {
        const c = current.find(c => c.room_id === r.id);
        const debt = c ? due.filter(p => p.contract_id === c.id).reduce((sum,p)=>sum+Number(p.amount),0) : 0;
        return <tr key={r.id} className="border-b border-border"><td className="p-2"><Link className="text-primary" to={`/landlord/properties/${r.property_id}`}>{properties.find(p=>p.id===r.property_id)?.name} / {r.room_code}</Link></td><td className="p-2">{c ? tenants.find(t=>t.id===c.tenant_profile_id)?.full_name || 'Chưa rõ hồ sơ' : 'Chưa có hợp đồng hiện tại'}</td><td className="p-2">{c ? `${formatDate(c.start_date)} – ${formatDate(c.end_date)}` : '—'}</td><td className="p-2">{(c?.monthly_rent ?? r.monthly_rent)!=null ? formatVND((c?.monthly_rent ?? r.monthly_rent)!) : 'Chưa nhập'}</td><td className="p-2">{formatVND(debt)}</td><td className="p-2">{r.status==='OCCUPIED'?'Đang thuê':r.status==='AVAILABLE'?'Trống':'Ngừng sử dụng'}</td></tr>;
      })}
    </tbody></table></div><p className="text-xs text-ink-secondary">Số liệu này thuộc hóa đơn tổng cũ, gồm cả hợp đồng đã kết thúc. Hóa đơn từng khoản và công nợ điện nước nằm ở liên kết phía trên.</p></Card>
    <Link to="/landlord/payments"><Button>Xem hóa đơn và công nợ</Button></Link>
  </div>;
}
