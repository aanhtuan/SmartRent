import { test, expect } from './fixtures';

// UI integration uses synthetic responses; backend authorization is verified by
// BackendJourneyTests against an isolated PostgreSQL Testcontainer.
const requestId = '53a8594c-acee-4b83-b96d-e8c746ff293f';
const description = 'Vòi nước phòng kiểm thử bị rò';
const request = {
  id: requestId, room_id: 'room-fixture', original_description: description,
  category: 'PLUMBING', priority: 'MEDIUM', status: 'PROCESSING',
  ai_summary: null, ai_confidence: null, ai_missing_information: [],
  ai_classification_status: 'NOT_REQUESTED', cancellation_reason: null,
  created_at: '2026-12-08T01:00:00Z', updated_at: '2026-12-08T02:00:00Z',
  workflow_revision: 1,
};
const entry = {
  id: 'work-log-fixture', performed_by: 'Thợ sửa kiểm thử',
  work_description: 'Thay gioăng và kiểm tra lại vòi nước.',
  created_at: '2026-12-08T03:00:00Z',
};

for (const role of ['LANDLORD', 'TENANT'] as const) {
  for (const width of [1440, 390]) {
    test(`${role}: repair work logs at ${width}px preserve the status workflow`, async ({ page }, info) => {
      await page.setViewportSize({ width, height: 1000 });
      let failedReadsRemaining = 2, failWrite = true;
      const entries = role === 'TENANT' ? [entry] : [];
      const writes: string[] = [];
      await page.route('**/api/**', async route => {
        const path = new URL(route.request().url()).pathname;
        const method = route.request().method();
        if (path === '/api/auth/login') return route.fulfill({ json: {
          access_token: 'fixture', user: { id: 'viewer', email: 'viewer@smartrent.test', role },
        } });
        if (method !== 'GET') writes.push(path);
        if (path === `/api/maintenance-requests/${requestId}/work-logs`) {
          if (method === 'POST') {
            expect(role).toBe('LANDLORD');
            expect(route.request().postDataJSON()).toEqual({
              performed_by: entry.performed_by, work_description: entry.work_description,
            });
            if (failWrite) {
              failWrite = false;
              return route.fulfill({ status: 503, json: { error: { code: 'UNAVAILABLE', message: 'Fixture failure' } } });
            }
            entries.push(entry);
            return route.fulfill({ status: 201, json: entry });
          }
          if (failedReadsRemaining > 0) {
            failedReadsRemaining--;
            return route.fulfill({ status: 503, json: { error: { code: 'UNAVAILABLE', message: 'Fixture failure' } } });
          }
          return route.fulfill({ json: { items: entries, page: 1, page_size: 20 } });
        }
        if (path === '/api/maintenance-requests') return route.fulfill({ json: { items: [request], page: 1, page_size: 10 } });
        if (path === `/api/maintenance-requests/${requestId}`) return route.fulfill({ json: request });
        if (path === `/api/maintenance-requests/${requestId}/assignment`) return route.fulfill({ contentType: 'application/json', body: 'null' });
        if (path === `/api/cases/maintenance_request/${requestId}`) return route.fulfill({ json: { revision: 1, messages: [], appointments: [] } });
        if (path === `/api/maintenance-requests/${requestId}/history`) return route.fulfill({ json: [{ id: 'history-fixture', status: 'PROCESSING', reason: null, created_at: request.updated_at }] });
        if (path === '/api/runtime-capabilities') return route.fulfill({ json: { ai_enabled: false, data_mode: 'synthetic' } });
        if (path === '/api/notifications/stream') return route.fulfill({ contentType: 'text/event-stream', body: ': fixture\n\n' });
        if (path === '/api/work-inbox') return route.fulfill({ json: { items: [], total: 0, page: 1, page_size: 20 } });
        if (path === '/api/invoices/report') return route.fulfill({ json: { received: 0, debt_by_category: [] } });
        if (path === '/api/media') return route.fulfill({ json: [] });
        if (['/api/notifications', '/api/properties', '/api/contracts', '/api/invoices', '/api/tenant-profiles'].includes(path)) return route.fulfill({ json: { items: [], page: 1, page_size: 100 } });
        return route.fallback();
      });
      await page.goto('/login');
      await page.getByLabel(/^Email/).fill('viewer@smartrent.test');
      await page.getByLabel(/^Mật khẩu/).fill('fixture-password');
      await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
      await expect(page.getByRole('heading', { name: 'Việc cần làm', exact: true })).toBeVisible();
      const path = `/${role === 'LANDLORD' ? 'landlord' : 'tenant'}/maintenance`;
      if (width === 390) await page.getByRole('button', { name: 'Mở menu', exact: true }).click();
      const menu = page.getByRole('navigation', { name: 'Menu chính' });
      const repairTab = role === 'TENANT'
        ? menu.getByRole('link', { name: 'Hồ sơ sửa chữa', exact: true })
        : menu.locator(`a[href="${path}"]`);
      await repairTab.click();
      await expect(repairTab).toHaveAttribute('aria-current', 'page');
      if (role === 'TENANT') {
        await expect(page.getByRole('heading', { name: 'Hồ sơ sửa chữa', exact: true })).toBeVisible();
        await expect(page.getByRole('button', { name: 'Báo sự cố mới', exact: true })).toBeVisible();
        await page.getByRole('button', { name: 'Xem nhanh', exact: true }).click();
      }
      if (role === 'LANDLORD') await page.getByRole('button', { name: 'Nhật ký sửa chữa', exact: true }).click();
      const dialog = page.getByRole('dialog');
      const logs = dialog.getByRole('region', { name: 'Nhật ký sửa chữa' });
      await expect(logs.getByText('Không thể tải lịch sử sửa chữa.')).toBeVisible({ timeout: 15000 });
      await logs.getByRole('button', { name: 'Thử tải lại' }).click();
      if (role === 'LANDLORD') {
        await expect(logs.getByText('Chưa có nhật ký sửa chữa.')).toBeVisible();
        await logs.getByLabel('Người trực tiếp sửa').fill(entry.performed_by);
        await logs.getByLabel('Công việc đã thực hiện').fill(entry.work_description);
        await logs.getByRole('button', { name: 'Lưu nhật ký' }).click();
        await expect(logs.getByRole('alert')).toHaveText('Không thể lưu nhật ký sửa chữa. Vui lòng thử lại.');
        await expect(logs.getByLabel('Công việc đã thực hiện')).toHaveValue(entry.work_description);
        await logs.getByRole('button', { name: 'Lưu nhật ký' }).click();
        await expect(logs.getByLabel('Công việc đã thực hiện')).toHaveValue('');
        expect(writes).toEqual(Array(2).fill(`/api/maintenance-requests/${requestId}/work-logs`));
      } else {
        await expect(logs.getByRole('textbox')).toHaveCount(0);
        await expect(logs.getByRole('button', { name: 'Lưu nhật ký' })).toHaveCount(0);
        expect(writes).toEqual([]);
      }
      await expect(logs.getByText(entry.work_description)).toBeVisible();
      await expect(logs.getByText(entry.performed_by)).toBeVisible();
      expect(await dialog.evaluate(node => node.scrollWidth <= node.clientWidth)).toBe(true);
      if (role === 'TENANT') {
        const bounds = await dialog.boundingBox();
        expect(bounds).not.toBeNull();
        expect(bounds!.width).toBeLessThanOrEqual(width - 24);
        expect(bounds!.height).toBeLessThanOrEqual(968);
        if (width === 1440) expect(bounds!.width).toBeGreaterThanOrEqual(1000);
      }
      await dialog.screenshot({ path: info.outputPath(`${role}-${width}-work-logs.png`) });
      if (role === 'TENANT') {
        await page.screenshot({ path: info.outputPath(`TENANT-${width}-quick-view-screen.png`) });
        // A shorter laptop/phone screen scrolls the dialog without overflowing it.
        await page.setViewportSize({ width, height: width === 1440 ? 768 : 844 });
        const shortBounds = await dialog.boundingBox();
        expect(shortBounds!.y).toBeGreaterThanOrEqual(12);
        expect(shortBounds!.y + shortBounds!.height).toBeLessThanOrEqual((width === 1440 ? 768 : 844) - 12);
        await dialog.getByRole('button', { name: 'Đóng', exact: true }).last().scrollIntoViewIfNeeded();
        await expect(dialog.getByRole('button', { name: 'Đóng', exact: true }).last()).toBeInViewport();
        await page.setViewportSize({ width, height: 1000 });
      }
      await page.keyboard.press('Escape');
      // Reading/appending a work log must retain the existing status history UI.
      if (role === 'LANDLORD') await expect(page.getByText('Lịch sử xử lý', { exact: true })).toBeVisible();
      await expect(page.getByText('Đang xử lý', { exact: true }).first()).toBeVisible();
      if (role === 'TENANT') {
        await page.screenshot({ path: info.outputPath(`TENANT-${width}-repair-records.png`), fullPage: true });
        const openRecord = page.getByRole('link', { name: 'Mở hồ sơ →', exact: true });
        await openRecord.focus();
        await page.keyboard.press('Enter');
        await expect(page).toHaveURL(`/cases/maintenance_request/${requestId}`);
        await expect(page.getByRole('heading', { name: 'Hồ sơ sửa chữa & phản ánh', exact: true })).toBeVisible();
        const schedule = page.getByRole('region', { name: 'Lịch đến sửa chữa', exact: true });
        await expect(schedule).toBeVisible();
        await expect(schedule.getByRole('form')).toHaveCount(0);
        await page.locator('main').evaluate(element => element.scrollTo(0, 0));
        await page.screenshot({ path: info.outputPath(`TENANT-${width}-repair-case.png`), fullPage: true });
        await page.locator('summary').filter({ hasText: 'Trao đổi & hình ảnh' }).click();
        await expect(page.getByRole('region', { name: 'Trao đổi về sự cố', exact: true })).toBeVisible();
        await page.locator('summary').filter({ hasText: /^Nhật ký sửa chữa$/ }).click();
        await expect(page.getByRole('region', { name: 'Nhật ký sửa chữa', exact: true }).getByText(entry.work_description)).toBeVisible();
        await expect(page.getByRole('dialog')).toHaveCount(0);
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
        expect(writes).toEqual([]);
      }
    });
  }
}
