import { useState } from 'react';
import { apiClient } from '../../shared/api/client';
interface Listing {
    published: boolean;
    title?: string;
    deposit_amount?: number;
    room_type?: string;
    amenities?: string;
    rules?: string;
    contact?: string;
    max_occupants?: number;
    electricity_rate?: number;
    water_rate?: number;
    revision: number;
}
export function ListingEditor({ roomId }: {
    roomId: string;
}) {
    const [listing, setListing] = useState<Listing | null>(null);
    const [error, setError] = useState('');
    const [busy, setBusy] = useState(false);
    async function open() { try {
        setListing(await apiClient<Listing>(`/api/rooms/${roomId}/listing`));
    }
    catch (e) {
        setError(e instanceof Error ? e.message : 'Không tải được');
    } }
    async function save(e: React.FormEvent<HTMLFormElement>) { e.preventDefault(); if (!listing)
        return; setBusy(true); setError(''); const f = new FormData(e.currentTarget); const body: Record<string, unknown> = { revision: listing.revision, published: f.get('published') === 'on' }; for (const k of ['title', 'room_type', 'amenities', 'rules', 'contact'])
        body[k] = f.get(k); for (const k of ['deposit_amount', 'max_occupants', 'electricity_rate', 'water_rate'])
        body[k] = Number(f.get(k)); try {
        setListing(await apiClient<Listing>(`/api/rooms/${roomId}/listing`, { method: 'PUT', body: JSON.stringify(body) }));
    }
    catch (e) {
        setError(e instanceof Error ? e.message : 'Không lưu được');
    }
    finally {
        setBusy(false);
    } }
    return <section className="border rounded p-3 mt-3"><button onClick={open}>Quản lý tin đăng công khai</button>{error && <p role="alert">{error}</p>}{listing && <form key={listing.revision} onSubmit={save} className="grid sm:grid-cols-2 gap-3 mt-3"><label><input name="published" type="checkbox" defaultChecked={listing.published}/> Công khai khi phòng đủ điều kiện</label>{Object.entries({ title: 'Tiêu đề', room_type: 'Loại phòng', amenities: 'Tiện ích', rules: 'Nội quy', contact: 'Liên hệ công khai' }).map(([key, label]) => <label key={key}>{label}<input name={key} required maxLength={key === 'title' ? 200 : key === 'room_type' ? 80 : key === 'contact' ? 300 : key === 'rules' ? 2000 : 1000} defaultValue={String(listing[key as keyof Listing] ?? '')} className="block border rounded p-2 w-full"/></label>)}{Object.entries({ deposit_amount: 'Cọc dự kiến', max_occupants: 'Số người tối đa', electricity_rate: 'Điện / kWh', water_rate: 'Nước / m³' }).map(([key, label]) => <label key={key}>{label}<input name={key} type="number" min={key === 'max_occupants' ? 1 : 0} max={key === 'max_occupants' ? 50 : 9999999999} required defaultValue={Number(listing[key as keyof Listing] ?? (key === 'max_occupants' ? 1 : 0))} className="block border rounded p-2 w-full"/></label>)}<button disabled={busy} className="border rounded p-2">Lưu tin đăng</button><button type="button" onClick={() => setListing(null)}>Đóng</button></form>}</section>;
}
