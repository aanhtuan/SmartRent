import { defineConfig, devices } from '@playwright/test';
import fs from 'node:fs';
import path from 'node:path';

const runtimeFile = path.resolve('../.local/operations-runtime.json');
process.env.SMARTRENT_E2E_RUNTIME = runtimeFile;
const runtime = fs.existsSync(runtimeFile) ? JSON.parse(fs.readFileSync(runtimeFile, 'utf8')) : null;
if (runtime && !/^http:\/\/127\.0\.0\.1:\d+$/.test(runtime.base_url)) throw new Error('Expected a loopback synthetic runtime.');

export default defineConfig({
  testDir: './tests/e2e', testMatch: ['internal-operations-live.spec.ts', 'utility-insights-live.spec.ts', 'technicians-live.spec.ts', 'repair-payments-live.spec.ts'],
  outputDir: 'test-results-synthetic',
  workers: 1, fullyParallel: false, retries: 0, timeout: 180000, expect: { timeout: 20000 }, reporter: 'list',
  use: { baseURL: 'http://127.0.0.1:5174', actionTimeout: 20000, screenshot: 'only-on-failure', trace: 'off' },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'], timezoneId: 'Asia/Ho_Chi_Minh' } }],
  webServer: runtime ? { command: 'npm run dev -- --host 127.0.0.1 --port 5174 --strictPort', url: 'http://127.0.0.1:5174', reuseExistingServer: false, env: { VITE_API_BASE_URL: runtime.base_url } } : undefined,
});
