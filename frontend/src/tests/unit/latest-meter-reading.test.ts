import { afterEach, describe, expect, it, vi } from 'vitest';
import { utilityApi } from '../../shared/api/utilityApi';

afterEach(() => vi.unstubAllGlobals());

describe('latest meter reading response', () => {
  it('represents an empty successful response as no prior reading', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, {status: 200})));
    await expect(utilityApi.getLatestReading('room')).resolves.toBeNull();
  });
  it('preserves an existing reading', async () => {
    const reading = {id: 'reading', new_electricity_kwh: 120, new_water_m3: 30};
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(Response.json(reading)));
    await expect(utilityApi.getLatestReading('room')).resolves.toEqual(reading);
  });
  it.each([403, 404, 500])('does not hide HTTP %s as an empty reading', async status => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(Response.json({error: {code: 'READ_FAILED', message: 'Cannot read'}}, {status})));
    await expect(utilityApi.getLatestReading('room')).rejects.toMatchObject({status, code: 'READ_FAILED'});
  });
});
