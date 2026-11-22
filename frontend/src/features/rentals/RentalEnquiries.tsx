import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { apiClient } from '../../shared/api/client';
import { useAuth } from '../../shared/context/AuthContext';
interface Enquiry {
    id: string;
    room_code: string;
    kind: string;
    status: string;
    message: string;
    response: string | null;
    proposed_at: string | null;
    desired_start: string | null;
    revision: number;
}
const names: Record<string, string> = { PENDING: 'Chờ xử lý', CONFIRMED: 'Đã hẹn lịch', COMPLETED: 'Đã xem phòng', NO_SHOW: 'Không đến', ACCEPTED: 'Đã chấp nhận yêu cầu', REJECTED: 'Đã từ chối', CANCELLED: 'Đã hủy', NEEDS_INFORMATION: 'Cần bổ sung' };
export function RentalEnquiries() {
    const { user } = useAuth();
    const owner = user?.role === 'LANDLORD';
    const [items, setItems] = useState<Enquiry[]>([]);
    const [page, setPage] = useState(1);
    const [error, setError] = useState('');
    const [busy, setBusy] = useState(false);
    const load = useCallback(() => apiClient<{
        items: Enquiry[];
    }>('/api/rental-enquiries', { params: { page, page_size: 20 } }).then(v => setItems(v.items)), [page]);
    useEffect(() => { load().catch(e => setError(e.message)); }, [load]);
    async function act(e: React.FormEvent<HTMLFormElement>, x: Enquiry) { e.preventDefault(); setBusy(true); setError(''); const f = new FormData(e.currentTarget); try {
        await apiClient(`/api/rental-enquiries/${x.id}`, { method: 'PATCH', body: JSON.stringify({ revision: x.revision, status: owner ? f.get('status') : 'CANCELLED', response: f.get('response') || null, proposed_at: f.get('date') ? new Date(String(f.get('date'))).toISOString() : null }) });
        await load();
    }
    catch (e) {
        setError(e instanceof Error ? e.message : 'Không cập nhật được');
    }
    finally {
        setBusy(false);
    } }
    return <div className="space-y-4"><h1 className="text-2xl font-bold">{owner ? 'Tiếp nhận khách tìm thuê' : 'Yêu cầu tìm thuê của tôi'}</h1><Link to="/tim-phong" className="text-primary">Tìm phòng công khai</Link><p>Chấp nhận yêu cầu chưa tạo hợp đồng hoặc quyền sử dụng phòng. Chủ trọ tiếp tục thống nhất điều khoản và xác nhận hợp đồng.</p>{error && <p role="alert">{error}</p>}{items.map(x => <article key={x.id} className="p-4 border rounded bg-surface space-y-2"><h2 className="font-semibold">{x.room_code} · {x.kind === 'VIEWING' ? 'Xem phòng' : 'Thuê phòng'} · {names[x.status] || x.status}</h2><p>{x.proposed_at ? new Date(x.proposed_at).toLocaleString('vi-VN') : x.desired_start}</p><p>{x.message}</p>{x.response && <p>Phản hồi: {x.response}</p>}{['PENDING', 'NEEDS_INFORMATION', ...(owner ? ['CONFIRMED'] : [])].includes(x.status) && <form onSubmit={e => act(e, x)} className="flex flex-wrap gap-2">{owner && <><select name="status" className="p-2 border rounded">{(x.kind === 'VIEWING' ? (x.status === 'CONFIRMED' ? ['COMPLETED', 'NO_SHOW', 'CANCELLED'] : ['CONFIRMED', 'CANCELLED']) : ['NEEDS_INFORMATION', 'ACCEPTED', 'REJECTED']).map(s => <option key={s} value={s}>{names[s]}</option>)}</select><input name="response" required maxLength={2000} aria-label="Phản hồi" placeholder="Phản hồi và lý do" className="p-2 border rounded"/>{x.kind === 'VIEWING' && <label>Lịch đề xuất lại <input name="date" type="datetime-local" className="p-2 border rounded"/></label>}</>}<button disabled={busy} className="p-2 border rounded">{owner ? 'Cập nhật' : 'Hủy yêu cầu'}</button></form>}</article>)}{!items.length && <p>Chưa có yêu cầu.</p>}<div className="flex gap-4"><button disabled={page === 1} onClick={() => setPage(page - 1)}>Trang trước</button><span>{page}</span><button disabled={items.length < 20} onClick={() => setPage(page + 1)}>Trang sau</button></div></div>;
}
