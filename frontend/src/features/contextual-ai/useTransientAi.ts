import { useEffect, useRef, useState } from 'react';

export interface ExpiringPreview { state: string; expires_at: string }

/** Results belong to one authenticated input snapshot and are never cached or persisted. */
export function useTransientAi<T extends ExpiringPreview>(scope: string) {
  const current = useRef(scope);
  current.current = scope;
  const sequence = useRef(0);
  const controller = useRef<AbortController>();
  const [result, setResult] = useState<{ scope: string; data?: T; error?: string; busy?: boolean }>();
  const [cooldownUntil, setCooldownUntil] = useState(0);
  useEffect(() => {
    const generation = sequence;
    const pending = controller;
    setResult(undefined);
    return () => { generation.current++; pending.current?.abort(); };
  }, [scope]);
  const data = result?.scope === scope ? result.data : undefined;
  useEffect(() => {
    if (!data) return;
    const delay = Date.parse(data.expires_at) - Date.now();
    const timer = setTimeout(() => setResult(undefined), Math.max(0, Math.min(delay, 600000)));
    return () => clearTimeout(timer);
  }, [data]);
  useEffect(() => {
    if (!cooldownUntil) return;
    const timer = setTimeout(() => setCooldownUntil(0), Math.max(0, cooldownUntil - Date.now()));
    return () => clearTimeout(timer);
  }, [cooldownUntil]);
  async function run(request: (signal: AbortSignal) => Promise<T>) {
    controller.current?.abort();
    const abort = new AbortController(); controller.current = abort;
    const requestId = ++sequence.current, requestScope = scope;
    setResult({ scope, busy: true });
    try {
      const response = await request(abort.signal);
      if (abort.signal.aborted || requestId !== sequence.current || current.current !== requestScope) return;
      if (response.state === 'RATE_LIMITED') setCooldownUntil(Date.now() + 60000);
      setResult({ scope: requestScope, data: response });
    } catch (error) {
      if (abort.signal.aborted || requestId !== sequence.current || current.current !== requestScope) return;
      if ((error as { status?: number }).status === 429) setCooldownUntil(Date.now() + 60000);
      setResult({ scope: requestScope, error: error instanceof Error ? error.message : 'AI chưa khả dụng. Bạn vẫn có thể xử lý thủ công.' });
    }
  }
  return { data, run, busy: result?.scope === scope && !!result.busy, error: result?.scope === scope ? result.error : undefined,
    coolingDown: cooldownUntil > Date.now() };
}
