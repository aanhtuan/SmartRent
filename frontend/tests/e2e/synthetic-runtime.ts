import { APIRequestContext, expect } from '@playwright/test';

/** This must run before any writes. A stale local file cannot authorize retained data. */
export async function assertSyntheticRuntime(request: APIRequestContext, runtime: { base_url: string; accounts: Record<string, {email: string; password: string}> }) {
  if (!/^http:\/\/127\.0\.0\.1:\d+$/.test(runtime.base_url)) throw new Error('Only loopback synthetic runtimes are allowed.');
  const login = await request.post(`${runtime.base_url}/api/auth/login`, { data: runtime.accounts.LANDLORD_ONE });
  expect(login.status()).toBe(200);
  const token = (await login.json()).access_token;
  const response = await request.get(`${runtime.base_url}/api/runtime-capabilities`, { headers: { Authorization: `Bearer ${token}` } });
  expect(response.status()).toBe(200);
  const capabilities = await response.json();
  expect(capabilities.data_mode, 'Browser tests must never write to retained data').toBe('synthetic');
  if (process.env.SMARTRENT_RUNTIME_SOURCE_FINGERPRINT) {
    expect(capabilities.source_fingerprint, 'The running backend must match the source just built').toBe(process.env.SMARTRENT_RUNTIME_SOURCE_FINGERPRINT);
    expect(capabilities.runtime_revision).toBe(process.env.SMARTRENT_RUNTIME_REVISION);
  }
  return token as string;
}
