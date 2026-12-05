import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../shared/context/AuthContext';
import { apiClient } from '../../shared/api/client';
export interface Listing {
    id: string;
    title: string;
    property_name: string;
    address: string;
    monthly_rent: number;
    area_m2: number | null;
    description: string;
    image_urls: string[] | string;
    deposit_amount: number;
    room_type: string;
    amenities: string;
    rules: string;
    contact: string;
    max_occupants: number;
    electricity_rate: number;
    water_rate: number;
}
const money = (v: number) => new Intl.NumberFormat('vi-VN').format(v) + ' đ';
export function RentalCatalog() {
    const { isAuthenticated, user } = useAuth();
    const [rooms, setRooms] = useState<Listing[]>([]);
    const [selected, setSelected] = useState<Listing | null>(null);
    const [error, setError] = useState('');
    const [message, setMessage] = useState('');
    const [busy, setBusy] = useState(false);
    const [page, setPage] = useState(1);
    const [filters, setFilters] = useState({ q: '', min_price: '', max_price: '', min_area: '', amenity: '', room_type: '' });
    useEffect(() => { let active = true; setError(''); apiClient<{
        items: Listing[];
    }>('/api/public/rooms', { params: { ...filters, page, page_size: 12 } }).then(v => { if (active)
        setRooms(v.items); }).catch(e => { if (active)
        setError(e.message); }); return () => { active = false; }; }, [filters, page]);
    async function submit(e: React.FormEvent<HTMLFormElement>) {
        e.preventDefault();
        if (!selected)
            return;
        setBusy(true);
        setError('');
        const f = new FormData(e.currentTarget);
        const kind = String(f.get('kind'));
        try {
            const timing = kind === 'VIEWING'
                ? { proposed_at: new Date(String(f.get('date'))).toISOString() }
                : { desired_start: String(f.get('date')).slice(0, 10), occupants: Number(f.get('occupants')) };
            await apiClient('/api/rental-enquiries', { method: 'POST', body: JSON.stringify({ room_id: selected.id, kind, message: f.get('message'), submission_key: crypto.randomUUID(), ...timing }) });
            setMessage('Đã gửi yêu cầu. Theo dõi kết quả tại mục Yêu cầu tìm thuê.');
        }
        catch (e) {
            setError(e instanceof Error ? e.message : 'Không gửi được yêu cầu');
        }
        finally {
            setBusy(false);
        }
    }
    return <main className="min-h-screen bg-background text-ink"><header className="border-b border-border bg-surface p-5 flex flex-wrap justify-between gap-3"><Link to="/" className="text-xl font-bold text-primary">SmartRent · Tìm phòng</Link><nav className="flex gap-4">{isAuthenticated ? <><Link to={user?.role === 'LANDLORD' ? '/landlord/operations' : '/tenant/dashboard'}>Quản lý</Link><Link to="/rental-enquiries">Yêu cầu tìm thuê</Link></> : <><Link to="/login">Đăng nhập</Link><Link to="/register">Đăng ký</Link></>}</nav></header><div className="max-w-6xl mx-auto p-5 space-y-5"><h1 className="text-3xl font-bold">Tìm phòng và bắt đầu hành trình thuê</h1><p>Chỉ hiển thị phòng được chủ trọ công khai và đủ điều kiện cho thuê.</p><div className="grid sm:grid-cols-3 gap-3">{Object.entries({ q: 'Tên phòng, khu vực', min_price: 'Giá từ', max_price: 'Giá đến', min_area: 'Diện tích tối thiểu (m²)', amenity: 'Tiện ích', room_type: 'Loại phòng' }).map(([key, label]) => <label key={key} className="text-sm">{label}<input className="block w-full border rounded p-2 bg-surface" type={['min_price', 'max_price', 'min_area'].includes(key) ? 'number' : 'text'} min="0" value={filters[key as keyof typeof filters]} onChange={e => { setPage(1); setFilters({ ...filters, [key]: e.target.value }); }}/></label>)}</div>{error && <p role="alert" className="text-red-700">{error}</p>}{message && <p role="status">{message}</p>}<div className="grid md:grid-cols-3 gap-5">{rooms.map(r => { const images = typeof r.image_urls === 'string' ? JSON.parse(r.image_urls) as string[] : r.image_urls; return <article key={r.id} className="bg-surface border rounded-xl overflow-hidden">{images[0] && <img src={images[0]} alt={r.title} className="w-full h-44 object-cover"/>}<div className="p-4 space-y-2"><h2 className="font-bold">{r.title}</h2><p>{r.address}</p><p className="text-primary font-semibold">{money(r.monthly_rent)}/tháng</p><p>{r.area_m2 ? `${r.area_m2} m²` : 'Chưa cập nhật diện tích'} · Tối đa {r.max_occupants} người</p><button className="border rounded p-2" onClick={() => { setSelected(r); setMessage(''); }}>Xem chi tiết & liên hệ</button></div></article>; })}</div>{rooms.length === 0 && <p>Chưa có phòng phù hợp được công khai.</p>}<div className="flex gap-4"><button disabled={page === 1} onClick={() => setPage(page - 1)}>Trang trước</button><span>Trang {page}</span><button disabled={rooms.length < 12} onClick={() => setPage(page + 1)}>Trang sau</button></div>{selected && <section className="border rounded-xl bg-surface p-5 space-y-3"><button onClick={() => setSelected(null)}>Đóng chi tiết</button><h2 className="text-xl font-bold">{selected.title}</h2><p className="whitespace-pre-wrap">{selected.description}</p><p>Cọc: {money(selected.deposit_amount)} · Điện: {money(selected.electricity_rate)}/kWh · Nước: {money(selected.water_rate)}/m³</p><p>Tiện ích: {selected.amenities}</p><p>Nội quy: {selected.rules}</p><p>Liên hệ: {selected.contact}</p>{!isAuthenticated ? <Link to="/login">Đăng nhập để đặt lịch hoặc gửi yêu cầu thuê</Link> : user?.role === 'TENANT' && <form onSubmit={submit} className="grid sm:grid-cols-2 gap-3"><label>Loại yêu cầu<select name="kind" className="block p-2 border rounded w-full"><option value="VIEWING">Đặt lịch xem phòng</option><option value="RENTAL">Yêu cầu thuê</option></select></label><label>Thời gian đề xuất<input name="date" type="datetime-local" required className="block p-2 border rounded w-full"/></label><label>Số người dự kiến<input name="occupants" type="number" min="1" max={selected.max_occupants} defaultValue="1" className="block p-2 border rounded w-full"/></label><label>Lời nhắn<textarea name="message" maxLength={2000} required className="block p-2 border rounded w-full"/></label><button disabled={busy} className="bg-primary-action text-primary-on-action p-2 rounded">{busy ? 'Đang gửi…' : 'Gửi yêu cầu'}</button></form>}</section>}</div></main>;
}
