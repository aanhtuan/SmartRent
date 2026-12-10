import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { technicianApi } from '../../shared/api/technicianApi';
import { useAuth } from '../../shared/context/AuthContext';
import { Button, Card, Dialog, EmptyState, ErrorState, Input, Pagination } from '../../shared/components/ui';
import { PageHeader } from '../../shared/components/ui/PageHeader';

export function TechniciansPage() {
  const { user } = useAuth(); const cache = useQueryClient();
  const [page, setPage] = useState(1), [open, setOpen] = useState(false);
  const [name, setName] = useState(''), [email, setEmail] = useState(''), [phone, setPhone] = useState(''), [password, setPassword] = useState('');
  const [notice, setNotice] = useState('');
  const query = useQuery({ queryKey: ['technicians', user?.id, page], queryFn: () => technicianApi.list(page) });
  const create = useMutation({
    mutationFn: () => technicianApi.provision({ email: email.trim(), password, full_name: name.trim(), phone_number: phone.trim() || undefined }),
    onSuccess: async () => {
      setOpen(false); setPassword(''); setName(''); setEmail(''); setPhone('');
      setNotice('Đã cấp tài khoản thợ. Chuyển thông tin đăng nhập trực tiếp cho người sử dụng.');
      await cache.invalidateQueries({ queryKey: ['technicians'] });
    },
  });
  const disable = useMutation({ mutationFn: ({ id, revision }: { id: string; revision: number }) => technicianApi.disable(id, revision),
    onSuccess: async () => { await Promise.all(['technicians', 'repair-assignment', 'maintenance'].map(key => cache.invalidateQueries({ queryKey: [key] }))); } });
  const [locking, setLocking] = useState<{ id: string; revision: number; name: string } | null>(null);
  const list = query.data?.items ?? [];
  return <div className="space-y-6">
    <PageHeader title="Thợ sửa chữa" description="Cấp tài khoản cộng tác và phân công từ từng yêu cầu sửa chữa." actions={<Button onClick={() => { create.reset(); setOpen(true); }}>Cấp tài khoản thợ</Button>} />
    {notice && <p role="status" className="text-sm text-status-success">{notice}</p>}
    {query.isPending ? <p role="status">Đang tải danh sách thợ…</p> : query.error ? <ErrorState title="Không tải được danh sách thợ" message="Vui lòng thử lại." onRetry={() => query.refetch()} /> : !list.length ? <EmptyState title="Chưa có tài khoản thợ" description="Cấp tài khoản cho người thường xuyên nhận việc sửa chữa." /> : <div className="grid gap-4 md:grid-cols-2">{list.map(t => <Card key={t.id} className="space-y-3 p-5">
      <h2 className="text-base font-semibold break-words">{t.full_name}</h2><p className="text-sm text-ink-secondary">{t.phone_number || 'Chưa ghi số điện thoại'} · {t.is_active ? 'Đang hoạt động' : 'Đã khóa'}</p>
      {t.is_active && <Button variant="outline" onClick={() => { disable.reset(); setLocking({ id: t.id, revision: t.revision, name: t.full_name }); }}>Khóa tài khoản</Button>}
    </Card>)}</div>}
    <Pagination currentPage={page} pageSize={20} totalItems={list.length} onPageChange={setPage} />
    <Dialog isOpen={open} onClose={() => { if (!create.isPending) { setOpen(false); setPassword(''); } }} title="Cấp tài khoản thợ" maxWidth="md">
      <form className="space-y-4" onSubmit={e => { e.preventDefault(); create.mutate(); }}>
        <Input label="Họ tên thợ" required maxLength={200} value={name} onChange={e => setName(e.target.value)} />
        <Input label="Email đăng nhập" type="email" required maxLength={320} value={email} onChange={e => setEmail(e.target.value)} autoComplete="off" />
        <Input label="Số điện thoại" maxLength={30} value={phone} onChange={e => setPhone(e.target.value)} />
        <Input label="Mật khẩu ban đầu" type="password" required minLength={12} maxLength={1024} autoComplete="new-password" value={password} onChange={e => setPassword(e.target.value)} helperText="Ít nhất 12 ký tự. Thợ có thể đổi mật khẩu trong hồ sơ." />
        {create.error && <p role="alert" className="text-sm text-status-error">{create.error.message}</p>}
        <Button type="submit" isLoading={create.isPending}>Tạo tài khoản</Button>
      </form>
    </Dialog>
    <Dialog isOpen={!!locking} onClose={() => { if (!disable.isPending) setLocking(null); }} title="Khóa tài khoản thợ" maxWidth="sm">
      <div className="space-y-4"><p className="text-sm">Khóa {locking?.name} sẽ kết thúc các phân công hiện tại. Các yêu cầu vẫn nằm trong danh sách của chủ trọ để giao lại.</p>
        {disable.error && <p role="alert" className="text-sm text-status-error">{disable.error.message}</p>}
        <Button variant="danger" isLoading={disable.isPending} onClick={() => { if (locking) disable.mutate(locking, { onSuccess: () => setLocking(null) }); }}>Xác nhận khóa</Button>
      </div>
    </Dialog>
  </div>;
}
