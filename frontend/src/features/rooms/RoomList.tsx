import { useState } from 'react';
import { Link, useSearchParams, useNavigate } from 'react-router-dom';
import { Building2, DoorOpen, ArrowUpRight, Plus, Search } from 'lucide-react';
import { useLandlordWorkspace } from '../../shared/hooks/useLandlordWorkspace';
import { Badge, Button, EmptyState, ErrorState, Input, Select, Skeleton } from '../../shared/components/ui';
import { PageHeader } from '../../shared/components/ui/PageHeader';
import { formatVND, roomStatusMap } from '../../shared/utils/format';
export function RoomList() {
  const data=useLandlordWorkspace();const navigate=useNavigate();
  const [property,setProperty]=useState('');
  const [search,setSearch]=useState('');
  const [params,setParams]=useSearchParams(); const status=params.get('status')??'';
  const rooms=data.rooms.filter(r=>(!property||r.property_id===property) && (!status||r.status===status) && r.room_code.toLocaleLowerCase('vi').includes(search.trim().toLocaleLowerCase('vi')));
  const today=new Date().toISOString().slice(0,10);
  const stats=[['Tất cả', '',data.rooms.length],['Đang thuê','OCCUPIED',data.rooms.filter(r=>r.status==='OCCUPIED').length],['Phòng trống','AVAILABLE',data.rooms.filter(r=>r.status==='AVAILABLE').length],['Bảo trì','MAINTENANCE',data.rooms.filter(r=>r.status==='MAINTENANCE').length],['Ngừng sử dụng','INACTIVE',data.rooms.filter(r=>r.status==='INACTIVE').length]] as const;
  return <div className="space-y-6">
    <PageHeader title="Quản lý phòng trọ" description="Xem tình trạng từng phòng và mở nhanh công việc cần làm." actions={<Link to={property?`/landlord/properties/${property}`:'/landlord/properties'}><Button leftIcon={<Plus className="h-4 w-4"/>}>Quản lý khu & thêm phòng</Button></Link>}/>
    {data.error?<ErrorState title="Không tải được phòng trọ" message="Kiểm tra kết nối rồi thử lại." onRetry={()=>data.refetch()}/>:<>
    <div className="flex flex-col gap-4 rounded-card border border-border bg-surface p-4 sm:flex-row sm:items-end"><div className="sm:w-72"><Select label="Khu trọ" value={property} onChange={e=>setProperty(e.target.value)} options={[{value:'',label:'Tất cả khu trọ'},...data.properties.map(p=>({value:p.id,label:p.name}))]}/></div><div className="flex-1"><Input label="Tìm phòng" placeholder="Nhập mã phòng…" value={search} onChange={e=>setSearch(e.target.value)} leftIcon={<Search className="h-4 w-4"/>}/></div></div>
    <div className="flex flex-wrap gap-2" aria-label="Lọc trạng thái phòng">{stats.map(([label,value,count])=><button key={label} type="button" onClick={()=>setParams(value?{status:value}:{})} aria-pressed={status===value} className={`min-h-11 rounded-control px-4 py-2 text-sm transition-colors ${status===value?'bg-primary-action text-primary-on-action':'bg-surface text-ink-secondary border border-border hover:border-primary'}`}>{label}<span className="ml-2 tabular-nums">{count}</span></button>)}</div>
    {data.isLoading?<div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">{[1,2,3].map(i=><Skeleton key={i} className="h-56"/>)}</div>:!data.properties.length?<EmptyState icon={<Building2 className="h-7 w-7"/>} title="Chưa có nhà trọ nào" description="Tạo khu trọ đầu tiên, sau đó thêm phòng và đơn giá dịch vụ." actionLabel="Tạo nhà trọ mới" onAction={()=>navigate('/landlord/properties')}/>:!rooms.length?<EmptyState icon={<DoorOpen className="h-7 w-7"/>} title={data.rooms.length?'Không tìm thấy phòng phù hợp':'Chưa có phòng trọ'} description={data.rooms.length?'Thử mã phòng khác hoặc bỏ bộ lọc.':'Mở khu trọ để thêm phòng và thiết lập giá thuê.'}/>:<div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">{rooms.map(room=>{
      const contract=data.contracts.find(c=>c.room_id===room.id&&c.status==='ACTIVE'&&c.start_date<=today&&c.end_date>=today);
      const tenant=data.tenants.find(t=>t.id===contract?.tenant_profile_id);
      const state=roomStatusMap[room.status];
      return <article key={room.id} className="rounded-card border border-border bg-surface overflow-hidden"><div className="p-5"><div className="flex items-start justify-between gap-3"><div><h2 className="text-xl font-semibold">{room.room_code}</h2><p className="mt-1 text-sm text-ink-secondary break-words">{data.properties.find(p=>p.id===room.property_id)?.name}</p></div><Badge variant={state.variant} dot>{state.label}</Badge></div><dl className="mt-6 space-y-3 text-sm"><div className="flex justify-between gap-4"><dt className="text-ink-secondary">Giá thuê / tháng</dt><dd className="font-semibold tabular-nums">{room.monthly_rent!=null?formatVND(room.monthly_rent):'Chưa thiết lập'}</dd></div><div className="flex justify-between gap-4"><dt className="text-ink-secondary">Người đại diện</dt><dd className="font-medium text-right break-words">{tenant?.full_name??(room.status==='OCCUPIED'?'Xem hợp đồng':'Chưa có người thuê')}</dd></div><div className="flex justify-between gap-4"><dt className="text-ink-secondary">Số người đang ở</dt><dd className="font-medium">{room.occupant_count??0}{room.max_occupants!=null?` / ${room.max_occupants} người`:' người'}</dd></div></dl></div><div className="flex flex-wrap gap-x-5 gap-y-3 border-t border-border bg-surface-subtle/50 px-5 py-3"><Link className="text-link inline-flex min-h-9 items-center gap-1 text-sm" to={`/landlord/properties/${room.property_id}`}>Chi tiết phòng<ArrowUpRight className="h-4 w-4"/></Link><Link className="text-link inline-flex min-h-9 items-center text-sm" to={contract?`/landlord/utilities?room=${room.id}`:`/landlord/contracts?room=${room.id}`}>{contract?'Ghi điện nước':'Lập hợp đồng'}</Link></div></article>;
    })}</div>}
    <Link id="create-property-link" to="/landlord/properties" className="text-link inline-flex min-h-11 items-center text-sm">Mở danh sách khu trọ</Link>
    </>}
  </div>;
}
