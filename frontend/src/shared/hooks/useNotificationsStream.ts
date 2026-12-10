import { useEffect, useRef } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { getAccessToken, invalidateSession } from '../api/client';

export interface StreamNotification {
  type: string;
  sourceType: string;
  sourceId: string;
  message: string;
}

export function useNotificationsStream(onNotificationReceived?: (notification: StreamNotification) => void, userId?: string) {
  const queryClient = useQueryClient();
  const callback = useRef(onNotificationReceived);
  callback.current = onNotificationReceived;

  useEffect(() => {
    const token = getAccessToken();
    if (!token) return;
    const abort = new AbortController();
    let timer: ReturnType<typeof setTimeout> | undefined;
    let retry = 1000;
    const base = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '');
    const receive = (frame: string) => {
      const lines = frame.split('\n');
      if (!lines.some(line => line.trim() === 'event:notification' || line.trim() === 'event: notification')) return;
      try {
        const payload = JSON.parse(lines.filter(line => line.startsWith('data:')).map(line => line.slice(5).trimStart()).join('\n'));
        if (!payload || typeof payload.type !== 'string' || typeof payload.message !== 'string') return;
        queryClient.invalidateQueries({ queryKey: ['notifications'] });
        const keys=['technician-jobs','repair-assignment','work-reports','repair-payments','work-inbox','case','case-source','contract-operations',...(payload.sourceType==='invoice'?['invoice','invoices','invoice-report','utility-insights']:payload.sourceType==='contract'?['contracts','tenant-contracts']:payload.sourceType==='maintenance_request'?['maintenance','maintenance-history']:[])];
        for(const key of keys)void queryClient.invalidateQueries({queryKey:[key]});
        callback.current?.(payload as StreamNotification);
      } catch { /* Ignore malformed events without changing application state. */ }
    };
    const connect = async () => {
      try {
        // EventSource cannot set Authorization; never put bearer tokens into URLs.
        const response = await fetch(`${base}/api/notifications/stream`, {
          headers: { Accept: 'text/event-stream', Authorization: `Bearer ${token}` },
          credentials: 'omit', cache: 'no-store', signal: abort.signal,
        });
        if (response.status === 401) { if (getAccessToken() === token) invalidateSession(); return; }
        if (response.status === 403) return;
        if (!response.ok || !response.body) throw new Error('Stream unavailable');
        retry = 1000;
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = '';
        while (!abort.signal.aborted) {
          const { value, done } = await reader.read();
          if (done) break;
          buffer += decoder.decode(value, { stream: true });
          buffer = buffer.replace(/\r\n/g, '\n');
          let boundary: number;
          while ((boundary = buffer.indexOf('\n\n')) >= 0) {
            receive(buffer.slice(0, boundary)); buffer = buffer.slice(boundary + 2);
          }
          if (buffer.length > 65536) throw new Error('Stream event exceeds limit');
        }
      } catch { /* Reconnect on transient network errors; cleanup aborts outstanding reads. */ }
      if (!abort.signal.aborted && getAccessToken() === token) {
        timer = setTimeout(() => { void connect(); }, retry);
        retry = Math.min(retry * 2, 30000);
      }
    };
    void connect();
    return () => { abort.abort(); if (timer) clearTimeout(timer); };
  }, [queryClient, userId]);
}
