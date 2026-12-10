import { renderHook } from '@testing-library/react';
import { describe, it, expect } from 'vitest';
import { useRepairCommand } from '@/shared/hooks/useRepairCommand';
import { collectPages } from '@/shared/hooks/useLandlordWorkspace';
import { ApiError } from '@/shared/types/common';
import { roleHome } from '@/shared/utils/roleHome';

describe('repair command recovery', () => {
  it('retains the key AND original revision across lost responses and SSE refetches', () => {
    const { result, rerender } = renderHook(() => useRepairCommand());
    const first = result.current.command(['repair', 'result'], 2);
    result.current.rejected(new TypeError('Network disconnected'));
    rerender();
    expect(result.current.command(['repair', 'result'], 3)).toEqual(first);
    expect(result.current.command(['repair', 'supplement'], 3).submission_key).not.toBe(first.submission_key);
  });
  it('can retry at a fresh revision after a definitive 409 without losing input', () => {
    const { result } = renderHook(() => useRepairCommand());
    const first = result.current.command('same text', 2);
    result.current.rejected(new ApiError(409, 'CONFLICT', 'Changed'));
    const second = result.current.command('same text', 4);
    expect(second.revision).toBe(4);
    expect(second.submission_key).not.toBe(first.submission_key);
  });
});

describe('complete scoped selectors', () => {
  it('includes the 101st and 205th record and requests bounded pages', async () => {
    const source = Array.from({ length: 205 }, (_, i) => i + 1); const pages: number[] = [];
    const all = await collectPages(async page => { pages.push(page); return { items: source.slice((page - 1) * 100, page * 100), page, page_size: 100 }; });
    expect(pages).toEqual([1, 2, 3]); expect(all).toEqual(source);
  });
  it('also collects 20-item technician pages', async () => {
    const all = await collectPages(async page => ({ items: page === 1 ? Array(20).fill('first') : ['last'], page, page_size: 20 }), 20);
    expect(all).toHaveLength(21); expect(all[20]).toBe('last');
  });
  it('has a distinct safe home for each role', () => {
    expect(roleHome).toEqual({ LANDLORD: '/landlord/dashboard', TENANT: '/tenant/dashboard', TECHNICIAN: '/technician/jobs' });
  });
});
