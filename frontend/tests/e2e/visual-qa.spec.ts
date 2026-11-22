import { test, expect } from './fixtures';

for (const width of [1440, 768, 390]) {
  test(`internal empty workflows and navigation render at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 900 });
    const errors: string[] = [];
    page.on('pageerror', e => errors.push(e.message));
    await page.route('**/api/**', async route => {
      const path = new URL(route.request().url()).pathname;
      const reply = (data: unknown) => route.fulfill({ contentType: 'application/json', body: JSON.stringify(data) });
      if (path === '/api/auth/login') return reply({ access_token: 'synthetic-visual-token', user: { id: 'owner', email: 'owner@example.test', role: 'LANDLORD' } });
      if (path === '/api/notifications/stream') return route.fulfill({ contentType: 'text/event-stream', body: ': fixture\n\n' });
      if (path === '/api/invoices/report') return reply({ received: 0, debt_by_category: [] });
      if (['/api/properties', '/api/tenant-profiles', '/api/contracts', '/api/invoices', '/api/maintenance-requests', '/api/notifications'].includes(path)) return reply({ items: [], page: 1, page_size: 100 });
      throw new Error(`Unexpected fixture request: ${path}`);
    });
    await page.goto('/login');
    await expect(page.getByRole('button', { name: /mẫu/ })).toHaveCount(0);
    await page.screenshot({ path: `../.local/design-after/empty-login-${width}.png`, fullPage: true });
    await page.getByLabel(/^Email/).fill('owner@example.test');
    await page.getByLabel(/^Mật khẩu/).fill('synthetic-only');
    await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
    await expect(page.getByRole('heading', { name: 'Bắt đầu thiết lập khu trọ' })).toBeVisible();
    const paths = [
      ['Tổng quan', 'Tổng quan quản lý phòng trọ', 'dashboard'],
      ['Phòng trọ', 'Quản lý phòng trọ', 'rooms'],
      ['Nhà trọ', 'Quản lý nhà trọ', 'properties'],
      ['Khách thuê', 'Quản lý khách thuê', 'tenants'],
      ['Hợp đồng', 'Quản lý hợp đồng thuê', 'contracts'],
      ['Điện nước', 'Điện nước', 'utilities'],
      ['Hóa đơn & Công nợ', 'Hóa đơn & Công nợ', 'invoices'],
      ['Yêu cầu sửa chữa', 'Quản lý sửa chữa & Bảo trì', 'maintenance'],
      ['Thông báo', 'Thông báo', 'notifications'],
    ];
    for (const [label, heading, name] of paths) {
      if (width < 1024) await page.getByRole('button', { name: 'Mở menu', exact: true }).click();
      await page.locator('aside').getByRole('link', { name: label, exact: true }).click();
      await expect(page.getByRole('heading', { name: heading, exact: true })).toBeVisible();
      if (width < 1024) await expect(page.locator('aside')).not.toBeInViewport();
      expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
      await page.screenshot({ path: `../.local/design-after/empty-${name}-${width}.png`, fullPage: true });
    }
    expect(errors).toEqual([]);
  });
}
