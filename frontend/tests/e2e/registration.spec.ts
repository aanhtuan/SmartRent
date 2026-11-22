import { test, expect } from './fixtures';

test('public registration has no role choice and sends no role to the server', async ({ page }) => {
  let submitted: Record<string, unknown> | undefined;
  await page.route('**/api/auth/register', async route => {
    submitted = route.request().postDataJSON();
    await route.fulfill({
      status: 409, contentType: 'application/json',
      body: JSON.stringify({ error: { code: 'CONFLICT', message: 'Email already exists.' } }),
    });
  });
  await page.goto('/register');
  await expect(page.getByRole('combobox')).toHaveCount(0);
  await expect(page.getByText(/Tài khoản chủ trọ được cấp riêng/)).toBeVisible();
  await page.getByLabel(/Địa chỉ Email/).fill('duplicate@smartrent.test');
  await page.getByLabel(/Họ và tên/).fill('Test Tenant');
  await page.getByLabel(/^Mật khẩu/).fill('browser-test-password');
  await page.getByLabel(/Xác nhận mật khẩu/).fill('browser-test-password');
  await page.getByRole('button', { name: /Đăng ký tài khoản/ }).click();
  await expect(page.getByText(/Địa chỉ email này đã được sử dụng/)).toBeVisible();
  expect(submitted).toEqual({
    email: 'duplicate@smartrent.test', password: 'browser-test-password', full_name: 'Test Tenant',
  });
  await expect(page).toHaveURL(/\/register$/);
});
