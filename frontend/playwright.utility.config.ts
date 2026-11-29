import {defineConfig,devices} from '@playwright/test';
import fs from 'node:fs';
const file='../.local/utility-insights-runtime.json';
if(!fs.existsSync(file))throw new Error('Start UtilityInsightsRuntimeHarness first; retained runtime is never used.');
const runtime=JSON.parse(fs.readFileSync(file,'utf8'));
if(!/^http:\/\/127\.0\.0\.1:[0-9]+$/.test(runtime.base_url))throw new Error('Expected isolated loopback runtime.');
export default defineConfig({testDir:'./tests/e2e',testMatch:'utility-insights-live.spec.ts',workers:1,retries:0,timeout:90000,
 reporter:'list',use:{baseURL:'http://127.0.0.1:5174',actionTimeout:15000,trace:'off',screenshot:'only-on-failure'},
 projects:[{name:'chromium',use:{...devices['Desktop Chrome']}}],
 webServer:{command:'npm run dev -- --host 127.0.0.1 --port 5174 --strictPort',url:'http://127.0.0.1:5174',reuseExistingServer:false,env:{VITE_API_BASE_URL:runtime.base_url}}});
