import { test, expect } from './fixtures';

// Synthetic UI fixtures never reach the retained local database.
for (const width of [1440, 390]) {
  test(`monthly landlord workflow, partial receipts and keyboard at ${width}px`, async ({ page }) => {
    await page.setViewportSize({ width, height: 900 });
    const errors: string[] = [];
    page.on('pageerror', e => errors.push(e.message));
    const month = new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Ho_Chi_Minh' }).slice(0, 7);
    const today = new Date().toLocaleDateString('en-CA');
    const property = { id: 'p1', name: 'Khu trọ kiểm thử', status: 'ACTIVE' };
    const room = { id: 'r1', property_id: 'p1', room_code: 'P101', status: 'OCCUPIED', base_rent: 2500000, max_occupants: 3, current_occupants: 2 };
    const contract = { id: 'c1', room_id: 'r1', tenant_profile_id: 't1', status: 'ACTIVE', start_date: '2026-01-01', end_date: '2027-12-31', monthly_rent: 2500000 };
    const tenant = { id: 't1', full_name: 'Người thuê kiểm thử' };
    let readings: Record<string, unknown>[] = [];
    let invoice: any = null;
    let failReceipt = true;
    const requests: any[] = [];
    const wrap = (items: unknown[]) => ({ items, page: 1, page_size: 100 });
    await page.route('**/api/**', async route => {
      const req = route.request(), url = new URL(req.url()), path = url.pathname, method = req.method();
      const reply = (data: unknown, status = 200) => route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(data) });
      if (path === '/api/auth/login') return reply({ access_token: 'synthetic-ui-token', user: { id: 'owner', role: 'LANDLORD', email: 'owner@example.test' } });
      if (path === '/api/notifications/stream') return route.fulfill({ status: 200, contentType: 'text/event-stream', body: ': fixture\n\n' });
      if (path === '/api/notifications') return reply(wrap([]));
      if (path === '/api/properties') return reply(wrap([property]));
      if (path === '/api/properties/p1/rooms') return reply(wrap([room]));
      if (path === '/api/tenant-profiles') return reply(wrap([tenant]));
      if (path === '/api/contracts') return reply(wrap([contract]));
      if (path === '/api/maintenance-requests') return reply(wrap([]));
      if (path === '/api/invoices/report') return reply({ received: invoice?.paid ?? 0, debt_by_category: invoice ? invoice.items.map((i: any) => ({ category: i.category, outstanding: i.outstanding })) : [] });
      if (path === '/api/contracts/c1/meter-readings') return reply(readings);
      if (path === '/api/rooms/r1/latest-meter-reading') return reply(readings[0] ?? null);
      if (path === '/api/meter-readings') {
        const b = req.postDataJSON();
        expect(b.new_electricity_kwh).toBe(100); expect(b.new_water_m3).toBe(10);
        readings = [{ ...b, id: 'reading1', total_utility_amount: 450000, recorded_date: today }];
        return reply(readings[0], 201);
      }
      if (path === '/api/invoices/from-meter-reading') {
        expect(req.postDataJSON()).toMatchObject({ contract_id: 'c1', billing_period: month + '-01' });
        expect(readings).toHaveLength(1);
        invoice = { id: 'i1', contract_id: 'c1', room_code: 'P101', property_name: property.name, billing_period: month + '-01', due_date: month + '-28', issue_state: 'DRAFT', payment_state: 'UNPAID', revision: 0, total: 2950000, paid: 0, outstanding: 2950000, overdue: false,
          items: [{ id: 'rent', category: 'RENT', description: 'Tiền phòng', amount: 2500000, paid: 0, outstanding: 2500000 }, { id: 'elec', category: 'ELECTRICITY', description: 'Điện', amount: 350000, paid: 0, outstanding: 350000 }, { id: 'water', category: 'WATER', description: 'Nước', amount: 100000, paid: 0, outstanding: 100000 }], receipts: [], proofs: [] };
        return reply(invoice, 201);
      }
      if (path === '/api/invoices') return reply(wrap(invoice ? [invoice] : []));
      if (path === '/api/invoices/i1') return reply(invoice);
      if (path === '/api/invoices/i1/issue') { invoice.issue_state = 'ISSUED'; invoice.revision++; return reply(invoice); }
      if (path === '/api/invoices/i1/receipts' && method === 'POST') {
        const b = req.postDataJSON(); requests.push(b);
        if (failReceipt) { failReceipt = false; return reply({ error: { code: 'SERVICE_UNAVAILABLE', message: 'Kết nối gián đoạn. Vui lòng thử lại.' } }, 503); }
        for (const allocation of b.allocations) {
          const item = invoice.items.find((i: any) => i.id === allocation.item_id);
          expect(allocation.amount).toBeLessThanOrEqual(item.outstanding);
          item.paid += allocation.amount; item.outstanding -= allocation.amount;
        }
        invoice.paid += b.amount; invoice.outstanding -= b.amount; invoice.payment_state = 'PARTIAL'; invoice.revision++;
        invoice.receipts.push({ id: 'receipt' + requests.length, ...b });
        return reply(invoice, 201);
      }
      throw new Error(`Missing fixture: ${method} ${path}`);
    });
    await page.goto('/login');
    await page.getByLabel(/^Email/).fill('owner@example.test');
    await page.getByLabel(/^Mật khẩu/).fill('synthetic-only');
    await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
    await expect(page.getByRole('heading', { name: 'Tổng quan quản lý phòng trọ' })).toBeVisible();
    await page.screenshot({ path: `test-results/internal-dashboard-${width}.png`, fullPage: true });
    await page.getByRole('button', { name: 'Ghi điện nước', exact: true }).click();
    await expect(page.getByRole('heading', { name: 'Điện nước', exact: true })).toBeVisible();
    await page.getByLabel('P101 điện mới').fill('100'); await page.getByLabel('P101 nước mới').fill('10');
    await page.getByRole('button', { name: 'Lưu chỉ số', exact: true }).click();
    await expect(page.getByText('Đã lưu chỉ số', { exact: true })).toBeVisible();
    await page.getByRole('button', { name: 'Tạo hóa đơn nháp', exact: true }).click();
    await expect(page.getByText('Đã tạo hóa đơn nháp.', { exact: false })).toBeVisible();
    await page.screenshot({ path: `test-results/internal-utilities-${width}.png`, fullPage: true });
    await page.getByRole('link', { name: 'Mở hóa đơn', exact: true }).click();
    const opener = width > 640 ? page.getByRole('button', { name: 'Xem hóa đơn P101' }) : page.getByRole('button', { name: /P101 ·/ });
    await opener.click();
    const dialog = page.getByRole('dialog');
    await expect(dialog).toBeVisible();
    await page.keyboard.press('Shift+Tab');
    expect(await dialog.evaluate(el => el.contains(document.activeElement))).toBe(true);
    await page.getByRole('button', { name: 'Phát hành hóa đơn', exact: true }).click();
    await page.getByText('Ghi nhận tiền thực nhận và phân bổ', { exact: true }).click();
    await page.getByLabel(/^Ngày nhận tiền/).fill(today);
    await page.getByLabel(/^Mã giao dịch/).fill('SYNTHETIC-1');
    await page.getByLabel('Phân bổ: Tiền phòng', { exact: true }).fill('2500000');
    const submit = page.getByRole('button', { name: 'Xác nhận đã đối soát và thu tiền', exact: true });
    await submit.click(); await expect(dialog.getByRole('alert')).toBeVisible();
    await expect(page.getByLabel('Phân bổ: Tiền phòng', { exact: true })).toHaveValue('2500000');
    await submit.click();
    await expect(page.getByLabel('Phân bổ: Tiền phòng', { exact: true })).toHaveCount(0);
    expect(requests[0].submission_key).toBe(requests[1].submission_key);
    await page.getByLabel(/^Mã giao dịch/).fill('SYNTHETIC-2');
    await page.getByLabel('Phân bổ: Tiền nước', { exact: true }).fill('100000');
    await submit.click();
    await expect(dialog.getByText('Còn nợ 350.000 ₫', { exact: true })).toBeVisible();
    expect(requests[2].allocations).toEqual([{ item_id: 'water', amount: 100000 }]);
    expect(requests[2].submission_key).not.toBe(requests[1].submission_key);
    await page.screenshot({ path: `test-results/internal-receipts-${width}.png`, fullPage: true });
    await page.keyboard.press('Escape'); await expect(dialog).toHaveCount(0);
    await expect(opener).toBeFocused();
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
    expect(errors).toEqual([]);
  });
}
