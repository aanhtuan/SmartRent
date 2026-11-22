import { describe, it, expect, vi, beforeEach, afterEach } from 'vitest';
import { renderHook, waitFor } from '@testing-library/react';
import { useNotificationsStream } from '../../shared/hooks/useNotificationsStream';
import { setAccessToken } from '../../shared/api/client';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import React from 'react';

const wrapper = ({ children }: { children: React.ReactNode }) => React.createElement(QueryClientProvider, { client: new QueryClient() }, children);

describe('Bearer authenticated notification stream', () => {
  beforeEach(() => { setAccessToken('test-stream-token'); });
  afterEach(() => { setAccessToken(null); vi.unstubAllGlobals(); });

  it('authenticates with a header, handles split events and aborts on unmount', async () => {
    const payload={type:'PAYMENT_UPDATED',sourceType:'payment',sourceId:'fixture',message:'Đã thu tiền'};
    const bytes=new TextEncoder().encode(`event:notification\ndata:${JSON.stringify(payload)}\n\n`);
    const stream=new ReadableStream<Uint8Array>({ start(controller) { controller.enqueue(bytes.slice(0,20)); controller.enqueue(bytes.slice(20)); } });
    const fetchMock=vi.fn().mockResolvedValue(new Response(stream,{headers:{'Content-Type':'text/event-stream'}}));
    vi.stubGlobal('fetch',fetchMock);
    const received=vi.fn();
    const {unmount}=renderHook(()=>useNotificationsStream(received),{wrapper});
    await waitFor(()=>expect(received).toHaveBeenCalledWith(payload));
    expect(fetchMock).toHaveBeenCalledWith('/api/notifications/stream',expect.objectContaining({headers:{Accept:'text/event-stream',Authorization:'Bearer test-stream-token'},credentials:'omit'}));
    const signal=fetchMock.mock.calls[0][1].signal as AbortSignal;
    unmount(); expect(signal.aborted).toBe(true);
  });

  it('does not connect without an authenticated session', () => {
    setAccessToken(null); const fetchMock=vi.fn(); vi.stubGlobal('fetch',fetchMock);
    renderHook(()=>useNotificationsStream(),{wrapper}); expect(fetchMock).not.toHaveBeenCalled();
  });

  it('stops on authentication rejection', async () => {
    const fetchMock=vi.fn().mockResolvedValue(new Response('',{status:401}));vi.stubGlobal('fetch',fetchMock);
    const received=vi.fn();const {unmount}=renderHook(()=>useNotificationsStream(received),{wrapper});
    await waitFor(()=>expect(fetchMock).toHaveBeenCalledTimes(1));expect(received).not.toHaveBeenCalled();unmount();
  });
});
