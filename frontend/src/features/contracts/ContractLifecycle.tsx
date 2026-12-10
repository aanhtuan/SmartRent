import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../../shared/api/client';
import { inventoryApi } from '../../shared/api/inventoryApi';
import { Contract } from '../../shared/types';
import { Button } from '../../shared/components/ui';
import { Check, KeyRound, RotateCw } from 'lucide-react';
import { businessDate } from '../../shared/utils/businessDate';
import { formatDate, formatVND } from '../../shared/utils/format';

export function ContractLifecycle({ contract: c, owner }: { contract: Contract; owner: boolean }) {
    const q = useQueryClient();
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');
    const needsDeposit = !c.legacy_activation && c.status === 'CONFIRMED' && (c.deposit_amount ?? 0) > 0;
    const agreedDeposit = c.deposit_amount ?? 0;
    const deposit = useQuery({
        queryKey: ['contract-deposit', c.id],
        queryFn: async () => {
            try { return await inventoryApi.getDeposit(c.id); }
            catch (e) {
                if ((e as { status?: number }).status === 404) return null;
                throw e;
            }
        },
        enabled: needsDeposit,
        refetchInterval: needsDeposit ? 15000 : false,
    });
    const today = businessDate();
    let blocker = '';
    if (today < c.start_date) blocker = `Chỉ xác nhận bàn giao hoặc nhận phòng từ ngày ${formatDate(c.start_date)}.`;
    else if (today > c.end_date) blocker = 'Hợp đồng đã hết hạn, không thể xác nhận bàn giao hoặc nhận phòng.';
    else if (c.deposit_amount == null) blocker = 'Hợp đồng chưa có thông tin tiền cọc. Vui lòng liên hệ chủ trọ kiểm tra.';
    else if (needsDeposit && deposit.isPending) blocker = 'Đang kiểm tra tiền cọc…';
    else if (needsDeposit && deposit.isError) blocker = 'Không tải được thông tin tiền cọc. Vui lòng kiểm tra lại.';
    else if (needsDeposit && (!deposit.data || deposit.data.status !== 'HELD' || deposit.data.amount < agreedDeposit))
        blocker = `Chủ trọ cần ghi nhận đủ ${formatVND(agreedDeposit)} tiền cọc thực nhận trước khi hai bên xác nhận bàn giao hoặc nhận phòng.`;
    const acknowledged = owner ? !!c.landlord_handover_at : !!c.tenant_handover_at;
    async function action(action: string) {
        setBusy(true); setError('');
        try {
            await apiClient(`/api/contracts/${c.id}/lifecycle`, { method: 'POST', body: JSON.stringify({ action }) });
            await Promise.all(['contracts', 'case-source', 'work-inbox', 'tenant-contracts', 'contract-operations']
                .map(key => q.invalidateQueries({ queryKey: [key] })));
        } catch (e) {
            setError(e instanceof Error ? e.message : 'Không cập nhật được');
            await q.invalidateQueries({ queryKey: ['contract-deposit', c.id] });
        } finally { setBusy(false); }
    }
    if (c.legacy_activation) return <p className="text-xs text-ink-muted">Hợp đồng lưu từ trước quy trình xác nhận mới.</p>;
    return <section className="space-y-4 border-t border-border pt-5" aria-label="Bàn giao và nhận phòng">
        <div className="space-y-1.5">
            <h2 className="text-lg">Bàn giao & nhận phòng</h2>
            <p className="text-sm leading-relaxed text-ink-secondary">Hiệu lực cần hai bên ký, đủ tiền cọc, hai bên xác nhận bàn giao và đến ngày bắt đầu.</p>
        </div>
        {error && <p role="alert" className="text-sm leading-relaxed text-status-error">{error}</p>}
        {c.status === 'CONFIRMED' && <>
            <div className="flex flex-col gap-2 text-sm text-ink-secondary sm:flex-row sm:gap-6">
                <span>Chủ trọ bàn giao: <strong className="font-medium text-ink">{c.landlord_handover_at ? 'Đã xác nhận' : 'Chưa xác nhận'}</strong></span>
                <span>Khách nhận phòng: <strong className="font-medium text-ink">{c.tenant_handover_at ? 'Đã xác nhận' : 'Chưa xác nhận'}</strong></span>
            </div>
            {blocker && <p id={`handover-blocker-${c.id}`} role="status" className="max-w-prose text-sm leading-relaxed text-ink-secondary">{blocker}</p>}
        </>}
        <div className="flex flex-col items-stretch gap-3 sm:flex-row sm:flex-wrap sm:items-center">
            {owner && c.status === 'DRAFT' && <Button isLoading={busy} onClick={() => action('REQUEST_CONFIRMATION')}>Gửi hai bên xác nhận</Button>}
            {c.status === 'CONFIRMED' && <>
                <Button leftIcon={acknowledged ? <Check className="h-4 w-4" aria-hidden="true" /> : <KeyRound className="h-4 w-4" aria-hidden="true" />} aria-describedby={blocker ? `handover-blocker-${c.id}` : undefined} disabled={busy || acknowledged || !!blocker} onClick={() => action('CONFIRM_HANDOVER')}>
                    {owner ? 'Xác nhận đã bàn giao' : 'Xác nhận đã nhận phòng'}
                </Button>
                {needsDeposit && <Button variant="ghost" leftIcon={<RotateCw className="h-4 w-4" aria-hidden="true" />} isLoading={deposit.isFetching} onClick={() => deposit.refetch()}>Kiểm tra lại tiền cọc</Button>}
                {owner && <Button variant="outline" isLoading={busy} onClick={() => action('ACTIVATE')}>Kiểm tra điều kiện & kích hoạt</Button>}
            </>}
            {owner && ['DRAFT', 'PENDING_CONFIRMATION', 'CONFIRMED'].includes(c.status) && <Button variant="ghost" className="text-status-error sm:ml-auto" disabled={busy} onClick={() => action('CANCEL')}>Hủy hợp đồng chưa bàn giao</Button>}
        </div>
    </section>;
}
