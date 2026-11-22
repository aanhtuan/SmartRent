import { WorkInbox } from '../coordination/WorkInbox';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { propertyApi, roomApi, tenantApi, contractApi, maintenanceApi } from '../../shared/api';
import { apiClient } from '../../shared/api/client';
import { PageResponse } from '../../shared/types';
import { PageHeader } from '../../shared/components/ui/PageHeader';
import { Button } from '../../shared/components/ui';
import { ArrowRight, Plus, DoorOpen, Check } from 'lucide-react';
import { ErrorState } from '../../shared/components/ui';
import { formatVND, formatDate } from '../../shared/utils/format';

type Invoice = { contract_id: string; issue_state: string; outstanding: number; items: { category: string; outstanding: number }[] };
type Report = { received: number; debt_by_category: { category: string; outstanding: number }[] };
async function collect<T>(fetch: (page: number) => Promise<PageResponse<T>>) {
  const result: T[] = [];
  for (let page = 1; page <= 1000; page++) {
    const batch = await fetch(page);
    result.push(...batch.items);
    if (batch.items.length < 100) return result;
  }
  throw new Error('Dữ liệu vượt giới hạn tải tổng quan.');
}
export function LandlordDashboard() {
  const month = new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' }).slice(0, 7) + '-01';
  const query = useQuery({ queryKey: ['internal-dashboard', month], queryFn: async () => {
    const [properties, tenants, contracts, maintenance, invoices, report] = await Promise.all([
      collect(page => propertyApi.list({ page, page_size: 100 })),
      collect(page => tenantApi.list({ page, page_size: 100 })),
      collect(page => contractApi.list({ page, page_size: 100 })),
      collect(page => maintenanceApi.list({ page, page_size: 100 })),
      collect(page => apiClient<PageResponse<Invoice>>('/api/invoices', { params: { page, page_size: 100 } })),
      apiClient<Report>('/api/invoices/report', { params: { month } }),
    ]);
    const rooms = (await Promise.all(properties.map(p => collect(page => roomApi.listByProperty(p.id, { page, page_size: 100 }))))).flat();
    return { properties, rooms, tenants, contracts, maintenance, invoices, report };
  }});
  if (query.isError) return <ErrorState title="Không tải được tổng quan" message="Vui lòng thử lại." onRetry={() => query.refetch()} />;
  if (!query.data) return <p role="status">Đang tải tổng quan…</p>;
  const { properties, rooms, tenants, contracts, maintenance, invoices, report } = query.data;
  const today = new Date().toISOString().slice(0, 10);
  const soon = new Date(Date.now() + 30 * 86400000).toISOString().slice(0, 10);
  const expiring = contracts.filter(c => c.status === 'ACTIVE' && c.end_date >= today && c.end_date <= soon);
  const unpaidRooms = (category: string) => new Set(invoices.filter(i => i.issue_state === 'ISSUED' && i.items.some(x => x.category === category && Number(x.outstanding) > 0)).map(i => contracts.find(c => c.id === i.contract_id)?.room_id).filter(Boolean)).size;
  const outstanding = report.debt_by_category.reduce((n, x) => n + Number(x.outstanding), 0);
  const open = maintenance.filter(m => ['PENDING','PROCESSING','AWAITING_CONFIRMATION'].includes(m.status));
  const workflow = [
    ['Thiết lập khu trọ', 'Thêm khu, phòng và đơn giá dịch vụ.', '/landlord/properties', properties.length > 0],
    ['Tiếp nhận người thuê', 'Tạo hồ sơ và cấp tài khoản truy cập.', '/landlord/tenants', tenants.length > 0],
    ['Lập hợp đồng', 'Chốt giá thuê, tiền cọc và bàn giao.', '/landlord/contracts', contracts.length > 0],
  ] as const;
  return <div className="space-y-7">
    <PageHeader title="Tổng quan quản lý phòng trọ" description="Tình trạng phòng, tiền thu và các công việc cần xử lý." actions={<Link to="/landlord/rooms"><Button variant="outline" leftIcon={<DoorOpen className="h-4 w-4"/>}>Xem sơ đồ phòng</Button></Link>}/>
    <WorkInbox/>
    {!properties.length && <section className="rounded-card border border-border bg-surface p-6"><h2 className="text-lg font-semibold">Bắt đầu thiết lập khu trọ</h2><p className="mt-2 max-w-2xl text-sm text-ink-secondary">Chưa có dữ liệu nghiệp vụ. Thiết lập khu trọ và phòng trước, sau đó tiếp nhận người thuê để bắt đầu quản lý.</p><div className="mt-6 grid gap-5 sm:grid-cols-3">{workflow.map(([label,description,url,complete],i)=><div key={label}><span className="flex h-7 w-7 items-center justify-center rounded-full bg-primary-soft text-sm font-semibold text-primary">{complete?<Check className="h-4 w-4"/>:i+1}</span><h3 className="mt-3 font-medium">{label}</h3><p className="mt-1 text-sm text-ink-secondary">{description}</p><Link className="text-link mt-3 inline-flex min-h-10 items-center gap-2 text-sm" to={url}>{i===0?'Thêm khu trọ':'Mở quản lý'}<ArrowRight className="h-4 w-4"/></Link></div>)}</div></section>}
    <section aria-label="Tình hình thu tiền và phòng trọ" className="grid gap-px overflow-hidden rounded-card border border-border bg-border sm:grid-cols-2 xl:grid-cols-4">{[
      ['Đã thu trong tháng',formatVND(Number(report.received)),'Theo ngày nhận tiền thực tế','/invoices'],
      ['Tổng công nợ',formatVND(outstanding),'Hóa đơn đã phát hành, mọi kỳ','/invoices?state=OUTSTANDING'],
      ['Phòng đang thuê',rooms.filter(r=>r.status==='OCCUPIED').length,`${rooms.length} phòng trong ${properties.length} khu trọ`,'/landlord/rooms?status=OCCUPIED'],
      ['Phòng trống',rooms.filter(r=>r.status==='AVAILABLE').length,'Sẵn sàng tiếp nhận người thuê','/landlord/rooms?status=AVAILABLE'],
    ].map(([label,value,description,url])=><Link key={label} to={String(url)} className="bg-surface p-5 hover:bg-surface-subtle transition-colors"><p className="text-sm text-ink-secondary">{label}</p><p className="mt-3 text-2xl font-semibold tabular-nums">{value}</p><p className="mt-2 text-xs text-ink-secondary">{description}</p></Link>)}</section>
    <div className="grid items-start gap-6 xl:grid-cols-[1.3fr_1fr]">
      <section className="rounded-card border border-border bg-surface"><div className="flex items-center justify-between gap-3 border-b border-border p-5"><h2 className="text-lg font-semibold">Việc cần theo dõi</h2><span className="text-sm text-ink-secondary">{tenants.length} người thuê</span></div><div className="divide-y divide-border">{[
        ['Yêu cầu sửa chữa đang mở',open.length,'/landlord/maintenance'],
        ['Hợp đồng hết hạn trong 30 ngày',expiring.length,'/landlord/contracts'],
        ['Phòng còn nợ tiền phòng',unpaidRooms('RENT'),'/invoices?state=OUTSTANDING&fee=RENT'],
        ['Phòng còn nợ tiền điện',unpaidRooms('ELECTRICITY'),'/invoices?state=OUTSTANDING&fee=ELECTRICITY'],
        ['Phòng còn nợ tiền nước',unpaidRooms('WATER'),'/invoices?state=OUTSTANDING&fee=WATER'],
      ].map(([label,count,url])=><Link key={label} to={String(url)} className="flex min-h-16 items-center justify-between gap-4 px-5 py-4 hover:bg-surface-subtle"><span className="text-sm">{label}</span><span className="flex items-center gap-4"><strong className="tabular-nums">{count}</strong><ArrowRight className="h-4 w-4 text-ink-muted"/></span></Link>)}</div></section>
      <div className="space-y-6"><section className="rounded-card border border-border bg-surface p-5"><h2 className="text-lg font-semibold">Công việc hàng tháng</h2><p className="mt-2 text-sm text-ink-secondary leading-relaxed">Ghi chỉ số điện nước, kiểm tra hóa đơn nháp rồi phát hành. Tiền thu được xác nhận và phân bổ theo từng khoản.</p><div className="mt-5 flex flex-wrap gap-3"><Link to="/landlord/utilities"><Button>Ghi điện nước</Button></Link><Link to="/invoices"><Button variant="outline">Xem hóa đơn</Button></Link></div></section><section className="rounded-card border border-border bg-surface p-5"><h2 className="text-lg font-semibold">Hợp đồng sắp hết hạn</h2>{expiring.length?<ul className="mt-3 divide-y divide-border">{expiring.map(c=><li key={c.id} className="flex justify-between gap-3 py-3 text-sm"><span>{rooms.find(r=>r.id===c.room_id)?.room_code} · {tenants.find(t=>t.id===c.tenant_profile_id)?.full_name}</span><span className="text-ink-secondary whitespace-nowrap">{formatDate(c.end_date)}</span></li>)}</ul>:<p className="mt-3 text-sm text-ink-secondary">Chưa có hợp đồng sắp hết hạn.</p>}<Link to="/landlord/contracts" className="text-link mt-3 inline-flex min-h-10 items-center gap-2 text-sm"><Plus className="h-4 w-4"/>Quản lý hợp đồng</Link></section></div>
    </div>
  </div>;
}
