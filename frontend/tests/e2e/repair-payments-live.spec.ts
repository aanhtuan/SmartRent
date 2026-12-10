import { test, expect, APIRequestContext, Page } from '@playwright/test';
import fs from 'node:fs';
import crypto from 'node:crypto';
import path from 'node:path';
import { assertSyntheticRuntime } from './synthetic-runtime';

const file = process.env.SMARTRENT_E2E_RUNTIME || '../.local/operations-runtime.json';
test.skip(!fs.existsSync(file), 'Requires disposable synthetic runtime; retained data is never used.');
const config = fs.existsSync(file) ? JSON.parse(fs.readFileSync(file, 'utf8')) : { accounts: {}, base_url: '' };
test.beforeAll(async ({ request }) => { if (fs.existsSync(file)) await assertSyntheticRuntime(request, config); });
async function api(request: APIRequestContext, token: string, method: string, url: string, data?: unknown, status = 200) {
  const response = await request.fetch(config.base_url + url, { method, data, headers: { Authorization: `Bearer ${token}` } });
  expect(response.status(), `${method} ${url}`).toBe(status); return response.json();
}
async function token(request: APIRequestContext, account: { email: string; password: string }) {
  const response = await request.post(config.base_url + '/api/auth/login', { data: account }); expect(response.status()).toBe(200);
  return (await response.json()).access_token as string;
}
async function login(page: Page, account: { email: string; password: string }, technician = false, target?: string) {
  await page.goto(target ?? '/login'); await page.getByLabel(/^Email/).fill(account.email); await page.getByLabel(/^Mật khẩu/).fill(account.password);
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
  await expect(page.getByRole('heading', { name: technician ? 'Việc của tôi' : target ? 'Hồ sơ sửa chữa & phản ánh' : 'Việc cần làm', exact: true })).toBeVisible();
}

test('repair fee: technician QR and amount, tenant feedback, landlord transfer receipt, technician history', async ({ browser, request }, info) => {
  const owner = config.accounts.LANDLORD_ONE, ownerToken = await token(request, owner);
  const suffix = crypto.randomUUID().slice(0, 8);
  const tenant = { email: `settlement.tenant.${suffix}@smartrent.test`, password: crypto.randomUUID() };
  const technician = { email: `settlement.tech.${suffix}@smartrent.test`, password: crypto.randomUUID() };
  const profile = await api(request, ownerToken, 'POST', '/api/tenant-profiles/provision', { ...tenant, full_name: 'Người thuê kiểm thử thanh toán' }, 201);
  const tech = await api(request, ownerToken, 'POST', '/api/technicians/provision', { ...technician, full_name: 'Thợ kiểm thử thanh toán' }, 201);
  const tenantToken = await token(request, tenant);
  const property = await api(request, ownerToken, 'POST', '/api/properties', { name: `Nhà kiểm thử ${suffix}`, address: 'Địa chỉ synthetic' }, 201);
  const room = await api(request, ownerToken, 'POST', `/api/properties/${property.id}/rooms`, { room_code: `QR-${suffix}` }, 201);
  const today = new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' });
  const contract = await api(request, ownerToken, 'POST', '/api/contracts', { room_id: room.id, tenant_profile_id: profile.id, start_date: today, end_date: `${Number(today.slice(0, 4)) + 1}-12-31`, monthly_rent: 2000000, deposit_amount: 0 }, 201);
  await api(request, ownerToken, 'POST', `/api/contracts/${contract.id}/lifecycle`, { action: 'REQUEST_CONFIRMATION' });
  await api(request, ownerToken, 'POST', `/api/contracts/${contract.id}/sign`, { signature: 'Synthetic landlord' });
  await api(request, tenantToken, 'POST', `/api/contracts/${contract.id}/sign`, { signature: 'Synthetic tenant' });
  await api(request, ownerToken, 'POST', `/api/contracts/${contract.id}/lifecycle`, { action: 'CONFIRM_HANDOVER' });
  await api(request, tenantToken, 'POST', `/api/contracts/${contract.id}/lifecycle`, { action: 'CONFIRM_HANDOVER' });
  await api(request, ownerToken, 'POST', `/api/contracts/${contract.id}/lifecycle`, { action: 'ACTIVATE' });
  const repair = await api(request, tenantToken, 'POST', '/api/maintenance-requests', { room_id: room.id, original_description: 'Vòi nước bị rò — kiểm thử luồng thanh toán', submission_key: crypto.randomUUID() }, 201);
  const contexts = await Promise.all([1440, 390, 390].map(width => browser.newContext({ viewport: { width, height: 1000 } })));
  const [op, wp, tp] = await Promise.all(contexts.map(context => context.newPage()));
  const errors: string[] = []; for (const page of [op, wp, tp]) page.on('pageerror', e => errors.push(e.message));
  try {
    await login(op, owner, false, `/cases/maintenance_request/${repair.id}`);
    await op.getByRole('button', { name: 'Tiếp nhận', exact: true }).click();
    await op.locator('summary').filter({ hasText: 'Phân công thợ & báo cáo' }).click();
    await op.getByLabel('Thợ thực hiện').selectOption(tech.id);
    await op.getByLabel('Hướng dẫn và lịch thực hiện').fill('Thay van, thử lại và báo tổng chi phí.');
    await op.getByRole('button', { name: 'Giao việc', exact: true }).click(); await expect(op.getByText(/Đang giao: Thợ kiểm thử thanh toán/)).toBeVisible();
    await login(wp, technician, true); await wp.getByRole('button', { name: 'Mở công việc', exact: true }).click();
    await wp.getByLabel('Loại báo cáo').selectOption('RESULT');
    await wp.getByLabel('Công việc đã thực hiện').fill('Đã thay van và kiểm tra áp lực nước.');
    expect(await wp.getByRole('button', { name: 'Gửi báo cáo', exact: true }).isDisabled()).toBe(true);
    await wp.getByLabel('Chi phí sửa chữa (đ)').fill('250000');
    await expect(wp.getByRole('button', { name: 'Gửi báo cáo', exact: true })).toBeDisabled();
    await wp.getByLabel('Ảnh QR nhận tiền').setInputFiles(path.resolve('tests/fixtures/synthetic-repair-qr.png'));
    await expect(wp.getByRole('img', { name: 'QR nhận tiền đã đính kèm' })).toBeVisible();
    await wp.screenshot({ path: info.outputPath('technician-fee-and-qr-phone.png'), fullPage: true });
    await wp.getByRole('img', { name: 'QR nhận tiền đã đính kèm' }).scrollIntoViewIfNeeded();
    await wp.screenshot({ path: info.outputPath('technician-qr-entry-phone.png') });
    await wp.getByRole('button', { name: 'Gửi báo cáo', exact: true }).click(); await expect(wp.getByText('Đã gửi báo cáo cho chủ trọ.')).toBeVisible();
    await login(op, owner, false, `/cases/maintenance_request/${repair.id}`);
    await op.locator('summary').filter({ hasText: 'Phân công thợ & báo cáo' }).click();
    await expect(op.getByText('Đã thay van và kiểm tra áp lực nước.', { exact: true }).first()).toBeVisible();
    await expect(op.getByRole('button', { name: 'Xác nhận đã thanh toán' })).toHaveCount(0);
    await op.getByLabel('Nhận xét duyệt kết quả').fill('Đã xem báo cáo, mời người thuê thử vòi nước.');
    await op.getByRole('button', { name: 'Duyệt, gửi người thuê xác nhận' }).click();
    await expect(op.getByText('Chờ nghiệm thu', { exact: true })).toBeVisible();
    await login(tp, tenant, false, `/cases/maintenance_request/${repair.id}`);
    await tp.locator('summary').filter({ hasText: 'Nhật ký sửa chữa' }).click();
    await expect(tp.getByText('Đã thay van và kiểm tra áp lực nước.', { exact: true })).toBeVisible();
    await tp.getByLabel('Phản hồi sau sửa chữa').fill('Đã dùng thử, nước không còn rò và van hoạt động tốt.');
    await tp.getByRole('button', { name: 'Xác nhận đã giải quyết' }).click();
    await tp.locator('summary').filter({ hasText: 'Yêu cầu sửa lại' }).click();
    await expect(tp.getByRole('button', { name: 'Mở lại yêu cầu' })).toBeVisible();
    await login(op, owner, false, `/cases/maintenance_request/${repair.id}`);
    await op.locator('summary').filter({ hasText: 'Phân công thợ & báo cáo' }).click();
    const payment = op.getByRole('region', { name: 'Thanh toán phí sửa chữa' });
    await expect(payment.getByText('Chờ thanh toán', { exact: true })).toBeVisible();
    await expect(payment.getByText('Đã dùng thử, nước không còn rò và van hoạt động tốt.', { exact: true })).toBeVisible();
    await expect(payment.getByRole('img', { name: 'Mã QR nhận phí sửa chữa của thợ' })).toBeVisible();
    await payment.screenshot({ path: info.outputPath('landlord-tenant-feedback-and-payment-desktop.png') });
    await op.setViewportSize({ width: 390, height: 844 });
    await op.keyboard.press('Escape');
    await expect(op.locator('aside[aria-label="Điều hướng SmartRent"]')).not.toBeInViewport();
    await payment.getByRole('heading', { name: 'Thanh toán phí sửa chữa' }).scrollIntoViewIfNeeded();
    await op.screenshot({ path: info.outputPath('landlord-tenant-feedback-and-payment-phone.png'), animations: 'disabled' });
    expect(await op.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
    const confirm = payment.getByRole('button', { name: 'Xác nhận đã thanh toán' }); await expect(confirm).toBeDisabled();
    await payment.getByLabel('Mã giao dịch chuyển khoản').fill('SYNTHETIC-BANK-TX-250000');
    await payment.getByRole('checkbox').check();
    await confirm.scrollIntoViewIfNeeded();
    await op.screenshot({ path: info.outputPath('landlord-payment-confirmation-phone.png'), animations: 'disabled' });
    const response = op.waitForResponse(r => r.url().includes('/repair-payments/') && r.url().endsWith('/confirm'));
    await confirm.click(); expect((await response).status()).toBe(200);
    await expect(payment.getByText('Đã thanh toán', { exact: true })).toBeVisible();
    await login(op, owner, false, `/cases/maintenance_request/${repair.id}`);
    await op.locator('summary').filter({ hasText: 'Phân công thợ & báo cáo' }).click();
    await expect(op.getByText('SYNTHETIC-BANK-TX-250000', { exact: true })).toBeVisible();
    await wp.getByRole('button', { name: 'Chi phí & thanh toán', exact: true }).click();
    await expect(wp.getByText('Đã thanh toán', { exact: true })).toBeVisible();
    await expect(wp.getByText('SYNTHETIC-BANK-TX-250000', { exact: true })).toBeVisible();
    await wp.screenshot({ path: info.outputPath('technician-paid-history-phone.png'), fullPage: true });
    await wp.reload(); await login(wp, technician, true); await wp.getByRole('button', { name: 'Chi phí & thanh toán', exact: true }).click(); await expect(wp.getByText('SYNTHETIC-BANK-TX-250000', { exact: true })).toBeVisible();
    expect(await wp.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
    expect(errors).toEqual([]);
  } finally { await Promise.all(contexts.map(context => context.close())); }
});
