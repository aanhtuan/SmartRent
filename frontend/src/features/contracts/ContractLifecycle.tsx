import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../shared/api/client';
import { Contract } from '../../shared/types';
export function ContractLifecycle({ contract: c, owner }: {
    contract: Contract;
    owner: boolean;
}) {
    const q = useQueryClient();
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    async function action(action: string) { setBusy(true); setError(''); try {
        await apiClient(`/api/contracts/${c.id}/lifecycle`, { method: 'POST', body: JSON.stringify({ action }) });
        await q.invalidateQueries({ queryKey: ['contracts'] });await q.invalidateQueries({queryKey:['case-source']});await q.invalidateQueries({queryKey:['work-inbox']});
        await q.invalidateQueries({ queryKey: ['tenant-contracts'] });
    }
    catch (e) {
        setError(e instanceof Error ? e.message : 'Không cập nhật được');
    }
    finally {
        setBusy(false);
    } }
    if (c.legacy_activation)
        return <p className="text-xs text-ink-muted">Hợp đồng lưu từ trước quy trình xác nhận mới.</p>;
    return <div className="space-y-2 mt-3"><p className="text-xs">Hiệu lực cần hai bên ký, đủ tiền cọc, hai bên xác nhận bàn giao và đến ngày bắt đầu.</p>{error && <p role="alert">{error}</p>}<div className="flex flex-wrap gap-2">{owner && c.status === 'DRAFT' && <button className="border p-2 rounded" disabled={busy} onClick={() => action('REQUEST_CONFIRMATION')}>Gửi hai bên xác nhận</button>}{c.status === 'CONFIRMED' && <><p>Chủ trọ bàn giao: {c.landlord_handover_at ? 'Đã xác nhận' : 'Chưa xác nhận'} · Khách nhận phòng: {c.tenant_handover_at ? 'Đã xác nhận' : 'Chưa xác nhận'}</p><button className="border p-2 rounded" disabled={busy || (owner ? !!c.landlord_handover_at : !!c.tenant_handover_at)} onClick={() => action('CONFIRM_HANDOVER')}>{owner ? 'Xác nhận đã bàn giao' : 'Xác nhận đã nhận phòng'}</button>{owner && <button disabled={busy} className="border p-2 rounded" onClick={() => action('ACTIVATE')}>Kiểm tra điều kiện & kích hoạt</button>}</>}{owner && ['DRAFT', 'PENDING_CONFIRMATION', 'CONFIRMED'].includes(c.status) && <button disabled={busy} className="border p-2 rounded" onClick={() => action('CANCEL')}>Hủy hợp đồng chưa bàn giao</button>}</div></div>;
}
