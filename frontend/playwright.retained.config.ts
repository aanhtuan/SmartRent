import {defineConfig,devices} from '@playwright/test';
export default defineConfig({testDir:'./tests/e2e',testMatch:'retained-operations.spec.ts',workers:1,retries:0,timeout:180000,expect:{timeout:20000},reporter:'list',use:{actionTimeout:20000,baseURL:'http://127.0.0.1:5173',trace:'off',screenshot:'only-on-failure'},projects:[{name:'chromium',use:{...devices['Desktop Chrome']}}]});
