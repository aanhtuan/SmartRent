import { useMutation } from '@tanstack/react-query';
import { tenantApi } from '../../shared/api';
import { Button, Card } from '../../shared/components/ui';
import { formatDate } from '../../shared/utils/format';
export function TenantIntakePanel() {
  const code=useMutation({mutationFn: tenantApi.intakeCode});
  return <Card className="p-4 space-y-3">
    <h2 className="font-semibold text-ink">Bắt đầu thuê phòng</h2>
    <p className="text-sm text-ink-secondary">Tạo mã tiếp nhận và cung cấp riêng cho chủ trọ bạn đã thỏa thuận thuê. Chủ trọ dùng mã để lập hồ sơ; chỉ hợp đồng có hiệu lực mới cấp quyền truy cập phòng.</p>
    <Button onClick={()=>code.mutate()} isLoading={code.isPending}>Tạo mã tiếp nhận</Button>
    {code.data && <div className="space-y-2"><p className="font-mono break-all select-all" aria-label="Mã tiếp nhận">{code.data.code}</p><p className="text-xs">Mã dùng một lần, hết hạn sau 15 phút. Tạo mã mới sẽ hủy mã trước.</p><p className="text-xs">Ngày cấp: {formatDate(code.data.expires_at)}</p></div>}
    {code.isError && <p role="alert" className="text-sm text-status-error">Không thể tạo mã. Tài khoản có thể đã được chủ trọ tiếp nhận; không thể tự chuyển sang chủ trọ khác.</p>}
  </Card>;
}
