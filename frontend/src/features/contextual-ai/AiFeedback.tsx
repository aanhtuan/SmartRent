import { Info } from 'lucide-react';
import { Skeleton } from '../../shared/components/ui';

export function AiFeedback({ children, error = false }: { children: React.ReactNode; error?: boolean }) {
  return <div role={error ? 'alert' : 'status'} className={`flex min-w-0 items-start gap-3 rounded-control p-4 text-sm leading-6 ${error ? 'bg-status-error-soft text-ink' : 'bg-surface-subtle text-ink-secondary'}`}>
    <Info className="mt-1 h-4 w-4 shrink-0" aria-hidden="true" /><div className="min-w-0 [overflow-wrap:anywhere]">{children}</div>
  </div>;
}

export function AiLoading() {
  return <div role="status" className="min-h-40 space-y-3 border-t border-border pt-5">
    <p className="text-sm text-ink-secondary">Đang phân tích hồ sơ…</p>
    <div aria-hidden="true" className="max-w-prose space-y-3"><Skeleton className="h-4 w-3/4" /><Skeleton className="h-4 w-full" /><Skeleton className="h-4 w-5/6" /></div>
  </div>;
}
