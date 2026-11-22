import { test, expect } from '@playwright/test';

test('internal entry has no public registration, catalogue or sample accounts', async ({ page }) => {
  await page.goto('/');
  await expect(page).toHaveURL(/\/login$/);
  await expect(page.getByText('Hệ thống quản lý phòng trọ nội bộ')).toBeVisible();
  await expect(page.getByRole('link', { name: /Đăng ký/ })).toHaveCount(0);
  await expect(page.getByRole('button', { name: /mẫu/ })).toHaveCount(0);
  for (const path of ['/tim-phong', '/register', '/assistant', '/rental-enquiries']) {
    await page.goto(path);
    await expect(page.getByRole('heading', { name: 'Không tìm thấy trang' })).toBeVisible();
  }
});

test('retained owner sees empty internal workflows against the real backend', async ({ page }) => {
  const password = process.env.INTERNAL_OWNER_PASSWORD;
  if (!password) throw new Error('Set INTERNAL_OWNER_PASSWORD through the private local runner');
  const failures: string[] = [];
  page.on('pageerror', error => failures.push(error.message));
  await page.goto('/login');
  await page.getByLabel(/^Email/).fill('landlord.one@smartrent.test');
  await page.getByLabel(/^Mật khẩu/).fill(password);
  await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
  await expect(page.getByRole('heading', { name: 'Tổng quan quản lý phòng trọ' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Bắt đầu thiết lập khu trọ' })).toBeVisible();
  const nav = page.locator('aside');
  await expect(nav.getByText(/Trợ lý AI|Tìm phòng|Khách tìm thuê|trước đây/)).toHaveCount(0);
  for (const [label, text] of [
    ['Nhà trọ', 'Chưa có nhà trọ'],
    ['Khách thuê', 'Chưa có khách thuê nào'],
    ['Hóa đơn & Công nợ', 'Chưa có hóa đơn'],
    ['Yêu cầu sửa chữa', 'Không có yêu cầu sửa chữa nào'],
    ['Điện nước', 'Chưa có phòng cần ghi chỉ số'],
  ]) {
    await nav.getByRole('link', { name: label, exact: true }).click();
    await expect(page.getByText(text, { exact: false }).first()).toBeVisible();
  }
  expect(failures).toEqual([]);
});
