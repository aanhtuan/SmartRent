import { useId, useRef, useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { CalendarDays, ChevronDown, Clock3 } from 'lucide-react';
import { apiClient } from '../../shared/api/client';
import { useAuth } from '../../shared/context/AuthContext';
import { Button, Input, Textarea } from '../../shared/components/ui';
import { businessDate } from '../../shared/utils/businessDate';
import { CaseAppointment, CaseThread } from './caseTypes';

const dateFormat = new Intl.DateTimeFormat('vi-VN', {
  timeZone: 'Asia/Ho_Chi_Minh', weekday: 'long', day: '2-digit', month: '2-digit', year: 'numeric',
});
const timeFormat = new Intl.DateTimeFormat('vi-VN', {
  timeZone: 'Asia/Ho_Chi_Minh', hour: '2-digit', minute: '2-digit', hour12: false,
});
const labels: Record<CaseAppointment['state'], string> = {
  PENDING: 'Chờ phản hồi', ACCEPTED: 'Đã thống nhất', DECLINED: 'Đã từ chối', REPLACED: 'Đã có đề xuất thay thế',
};

function slotText(start: string, end: string) {
  const first = new Date(start), last = new Date(end);
  const sameDay = businessDate(first) === businessDate(last);
  return `${dateFormat.format(first)} · ${timeFormat.format(first)} – ${sameDay ? '' : `${dateFormat.format(last)} · `}${timeFormat.format(last)}`;
}

export function MaintenanceSchedule({ id, collapsible = false }: { id: string; collapsible?: boolean }) {
  const { user } = useAuth();
  const cache = useQueryClient(), heading = useId();
  const [day, setDay] = useState(''), [start, setStart] = useState(''), [end, setEnd] = useState('');
  const [note, setNote] = useState(''), [busy, setBusy] = useState(false);
  const [error, setError] = useState(''), [success, setSuccess] = useState('');
  const inFlight = useRef(false);
  const command = useRef({ input: '', key: crypto.randomUUID() });
  const allowed = user?.role === 'LANDLORD' || user?.role === 'TENANT';
  const base = `/api/cases/maintenance_request/${id}`;
  const queryKey = ['case', user?.id, 'maintenance_request', id, 1];
  const thread = useQuery({
    queryKey, queryFn: () => apiClient<CaseThread>(base, { params: { page: 1, page_size: 50 } }),
    enabled: allowed, refetchInterval: 15000,
  });
  if (!allowed) return null;

  const appointments = thread.data?.appointments ?? [];
  const current = appointments.find(a => a.state === 'PENDING' || a.state === 'ACCEPTED');
  const history = appointments.filter(a => a.id !== current?.id);
  const owner = user.role === 'LANDLORD';
  const recipient = owner ? 'người thuê' : 'chủ trọ';
  // These are Vietnam wall-clock fields, even when the browser is in another timezone.
  const startsAt = day && start ? new Date(`${day}T${start}:00+07:00`) : null;
  const endsAt = day && end ? new Date(`${day}T${end}:00+07:00`) : null;
  const validDates = startsAt && endsAt && Number.isFinite(+startsAt) && Number.isFinite(+endsAt);
  const preview = validDates && +endsAt > +startsAt ? slotText(startsAt.toISOString(), endsAt.toISOString()) : '';

  async function run(work: () => Promise<CaseThread>, message: string, after?: () => void) {
    if (inFlight.current) return;
    inFlight.current = true; setBusy(true); setError(''); setSuccess('');
    try {
      const saved = await work();
      cache.setQueryData(queryKey, saved);
      after?.(); setSuccess(message);
      await Promise.all(['case', 'work-inbox'].map(key => cache.invalidateQueries({ queryKey: [key] })));
    } catch (failure) {
      setError(`${failure instanceof Error ? failure.message : 'Không gửi được lịch.'} Nội dung đã được giữ lại. Kiểm tra lịch mới nhất rồi thử lại.`);
      await thread.refetch();
    } finally { inFlight.current = false; setBusy(false); }
  }

  function propose(event: React.FormEvent) {
    event.preventDefault();
    if (!validDates) { setError('Chọn ngày và đủ giờ bắt đầu, kết thúc.'); return; }
    if (+endsAt <= +startsAt) { setError('Giờ kết thúc phải sau giờ bắt đầu trong ngày đã chọn.'); return; }
    if (!note.trim()) { setError('Nhập địa điểm và nội dung cần sửa để bên kia chuẩn bị.'); return; }
    const payload = { starts_at: startsAt.toISOString(), ends_at: endsAt.toISOString(), note: note.trim() };
    const input = JSON.stringify(payload);
    // A lost response may be retried after the slot starts; the server replays the original key.
    if (+startsAt <= Date.now() && command.current.input !== input) { setError('Giờ đến sửa phải ở tương lai. Vui lòng chọn lại ngày hoặc giờ.'); return; }
    if (command.current.input !== input) command.current = { input, key: crypto.randomUUID() };
    void run(() => apiClient<CaseThread>(`${base}/appointments`, {
      method: 'POST', body: JSON.stringify({ ...payload, submission_key: command.current.key, revision: thread.data?.revision }),
    }), `Đã gửi đề xuất cho ${recipient}. Lịch được chốt khi ${recipient} đồng ý.`, () => {
      setDay(''); setStart(''); setEnd(''); setNote(''); command.current = { input: '', key: crypto.randomUUID() };
    });
  }

  function appointment(item: CaseAppointment, compact = false) {
    const mine = item.author_id === user?.id;
    return <div key={item.id} className={compact ? 'space-y-2 py-4' : 'space-y-3'}>
      <p className={`text-sm font-medium ${item.state === 'ACCEPTED' ? 'text-status-success' : 'text-ink'}`}>
        {item.state === 'PENDING' ? (mine ? `Chờ ${recipient} đồng ý` : 'Đang chờ bạn phản hồi') : labels[item.state]}
      </p>
      <p className="text-sm font-semibold leading-relaxed">{slotText(item.starts_at, item.ends_at)}</p>
      <p className="whitespace-pre-wrap break-words text-sm leading-relaxed text-ink-secondary">{item.note}</p>
      <p className="text-xs text-ink-secondary">{mine ? 'Bạn đề xuất' : `${owner ? 'Người thuê' : 'Chủ trọ'} đề xuất`}</p>
      {item.state === 'PENDING' && !mine && <div className="flex flex-wrap gap-2">
        {(['ACCEPTED', 'DECLINED'] as const).map(state => <Button key={state} type="button" size="sm"
          variant={state === 'ACCEPTED' ? 'primary' : 'outline'} isLoading={busy}
          onClick={() => void run(() => apiClient<CaseThread>(`${base}/appointments/${item.id}/response`, {
            method: 'POST', body: JSON.stringify({ state, revision: thread.data?.revision }),
          }), state === 'ACCEPTED' ? 'Đã thống nhất lịch đến sửa.' : 'Đã từ chối lịch. Bạn có thể đề xuất giờ khác.')}>
          {state === 'ACCEPTED' ? 'Đồng ý lịch này' : 'Không phù hợp'}
        </Button>)}
      </div>}
    </div>;
  }

  const content = <>
    {thread.isPending ? <p role="status" className="text-sm">Đang tải lịch sửa chữa…</p> : thread.isError ?
      <div role="alert" className="space-y-3 text-sm"><p>Không tải được lịch sửa chữa. Vui lòng tải lại trước khi đề xuất.</p><Button variant="outline" onClick={() => void thread.refetch()}>Tải lại lịch</Button></div> : <>
      <div className="grid gap-6 lg:grid-cols-[minmax(0,0.85fr)_minmax(0,1.15fr)]">
        <div className="min-w-0 space-y-4">
          {current ? appointment(current) : <div className="space-y-2">
            <p className="font-medium">Chưa có lịch đến sửa</p>
            <p className="text-sm leading-relaxed text-ink-secondary">Chọn khung giờ phù hợp và gửi cho {recipient}. Hai bên cần đồng ý để chốt lịch.</p>
          </div>}
          {!!history.length && <details className="border-t border-border pt-2"><summary className="cursor-pointer py-3 text-sm font-medium text-primary">Lịch đã đề xuất ({history.length})</summary><div className="divide-y divide-border">{history.map(item => appointment(item, true))}</div></details>}
        </div>
        <form aria-label="Đề xuất lịch đến sửa chữa" className="min-w-0 space-y-4" onSubmit={propose}>
          <h3 className="font-semibold">{appointments.length ? 'Đề xuất thời gian khác' : 'Đề xuất lịch đến sửa'}</h3>
          <fieldset disabled={busy} className="min-w-0 space-y-4">
            <Input label="Ngày đến sửa" type="date" required min={command.current.input ? undefined : businessDate()} value={day} onChange={event => setDay(event.target.value)}/>
            <div className="grid min-w-0 grid-cols-2 gap-3">
              <Input label="Từ giờ" type="time" required value={start} onChange={event => setStart(event.target.value)}/>
              <Input label="Đến giờ" type="time" required value={end} onChange={event => setEnd(event.target.value)}/>
            </div>
            <Textarea label="Địa điểm và nội dung sửa chữa" required rows={3} maxLength={1000} value={note}
              placeholder="Ví dụ: Phòng 102, kiểm tra vòi nước bếp. Gọi trước khi đến."
              onChange={event => setNote(event.target.value)}/>
          </fieldset>
          {preview && <p className="flex items-start gap-2 text-sm leading-relaxed"><Clock3 className="mt-0.5 h-4 w-4 shrink-0 text-primary" aria-hidden="true"/><span>{preview}</span></p>}
          <p className="text-xs leading-relaxed text-ink-secondary">{current?.state === 'PENDING' ? 'Gửi lịch mới sẽ thay thế đề xuất đang chờ, lịch sử vẫn được giữ. ' : ''}Lịch này gửi cho {recipient}; hướng dẫn cho thợ được ghi ở phần phân công.</p>
          <Button type="submit" isLoading={busy} className="w-full sm:w-auto">Gửi đề xuất lịch</Button>
        </form>
      </div>
      {error && <p role="alert" className="text-sm text-status-error">{error}</p>}
      {success && <p role="status" className="text-sm text-status-success">{success}</p>}
    </>}
  </>;
  return <section aria-labelledby={heading} className={collapsible ? 'border-t border-border' : 'space-y-5 border-y border-border py-6'}>
    {collapsible ? <details className="group/schedule">
      <summary className="flex min-h-16 cursor-pointer list-none items-center justify-between gap-4 py-4 [&::-webkit-details-marker]:hidden">
        <span className="min-w-0 space-y-1">
          <span id={heading} className="block text-sm font-semibold text-ink">Lịch đến sửa chữa</span>
          <span className="block text-sm font-normal leading-relaxed text-ink-secondary">{thread.isPending ? 'Đang tải lịch…' : thread.isError ? 'Chưa tải được lịch. Mở để thử lại.' : current ? `${current.state === 'PENDING' ? (current.author_id === user.id ? `Chờ ${recipient} đồng ý` : 'Đang chờ bạn phản hồi') : labels[current.state]} · ${slotText(current.starts_at, current.ends_at)}` : 'Chưa có lịch đến sửa'}</span>
        </span>
        <ChevronDown className="h-4 w-4 shrink-0 text-ink-secondary transition-transform group-open/schedule:rotate-180" aria-hidden="true"/>
      </summary>
      <div className="space-y-5 pb-6"><p className="text-sm text-ink-secondary">Giờ Việt Nam (UTC+7). Hai bên cần đồng ý để chốt lịch.</p>{content}</div>
    </details> : <>
      <div className="flex items-start gap-3"><CalendarDays className="mt-0.5 h-5 w-5 shrink-0 text-primary" aria-hidden="true"/>
        <div><h2 id={heading} className="text-lg">Lịch đến sửa chữa</h2><p className="mt-1 text-sm text-ink-secondary">Thống nhất thời gian giữa chủ trọ và người thuê trước khi đến sửa. Giờ Việt Nam (UTC+7).</p></div>
      </div>{content}
    </>}
  </section>;
}
