import { test, expect } from './fixtures';

const landlord = { id: 'landlord-demo', email: 'landlord@smartrent.test', role: 'LANDLORD' };
const tenant = { id: 'tenant-demo', email: 'tenant@smartrent.test', role: 'TENANT' };
const contract = { id:'contract-demo',tenant_profile_id:'profile-demo',room_id:'room-demo',start_date:'2020-01-01',end_date:'2099-12-31',status:'ACTIVE',monthly_rent:5500000,deposit_amount:5500000 };
async function mockApi(page: import('@playwright/test').Page, role: 'LANDLORD' | 'TENANT') {
  await page.route('**/api/**', async route => {
    const path = new URL(route.request().url()).pathname;
    const data: Record<string, unknown> = {
      '/api/auth/login': { access_token:'browser-fixture',token_type:'Bearer',user:role==='LANDLORD'?landlord:tenant },
      '/api/users/me/intake-code': { code:'tenant-shared-fixture-code-1234567',expires_at:'2099-01-01T00:00:00Z' },
      '/api/properties': { items:[{id:'property-demo',name:'[DEMO] Roovea',address:'Địa chỉ mẫu',status:'ACTIVE'}] },
      '/api/properties/property-demo/rooms': { items:[{id:'room-demo',property_id:'property-demo',room_code:'PT000007',status:'OCCUPIED',monthly_rent:5500000}] },
      '/api/tenant-profiles': { items:[{id:'profile-demo',user_id:'tenant-demo',full_name:'[DEMO] Nguyễn Minh An',phone_number:null}] },
      '/api/contracts': { items:role==='LANDLORD'?[contract]:[] },
      '/api/payments': { items:role==='LANDLORD'?[{id:'bill-demo',contract_id:'contract-demo',billing_period:'2026-11-01',due_date:'2026-11-10',amount:5500000,status:'OVERDUE'}]:[] },
      '/api/maintenance-requests': { items:[] },
      '/api/notifications': { items:[] },
      '/api/analytics/financial-summary': {year:2026,total_revenue:0,total_pending:0,total_overdue:5500000,monthly_breakdown:[]},
      '/api/analytics/occupancy': {total_rooms:1,occupied_rooms:1,available_rooms:0,occupancy_rate:100},
    };
    if(path==='/api/notifications/stream') { await route.fulfill({status:200,contentType:'text/event-stream',body:': fixture\n\n'}); return; }
    if (!(path in data)) { await route.fallback(); return; }
    await route.fulfill({status:200,contentType:'application/json',body:JSON.stringify(data[path])});
  });
  await page.goto('/login');
  await page.getByLabel(/Email/i).fill(role==='LANDLORD'?landlord.email:tenant.email);
  await page.getByLabel(/^Mật khẩu/).fill('browser-fixture-password');
  await page.getByRole('button',{name:/Đăng nhập/}).click();
}

test('landlord can follow rooms, contract holders and debt from operations', async ({page})=>{
  await mockApi(page,'LANDLORD');
  await page.getByRole('link',{name:'Vận hành thuê trọ',exact:true}).click();
  await expect(page.getByRole('heading',{name:'Vận hành thuê trọ',exact:true})).toBeVisible();
  const row=page.getByRole('row').filter({hasText:'PT000007'});
  await expect(row).toContainText('[DEMO] Nguyễn Minh An');
  await expect(row).toContainText('Đang thuê');
  await expect(row).toContainText('5.500.000');
  await expect(page.getByText('6. Trả phòng', {exact:true})).toBeVisible();
});

test('new tenant explicitly creates an intake code before management onboarding', async ({page})=>{
  await mockApi(page,'TENANT');
  await expect(page.getByRole('heading',{name:'Bắt đầu thuê phòng'})).toBeVisible();
  await page.getByRole('button',{name:'Tạo mã tiếp nhận',exact:true}).click();
  await expect(page.getByLabel('Mã tiếp nhận',{exact:true})).toHaveText('tenant-shared-fixture-code-1234567');
  await expect(page.getByText('Mã dùng một lần, hết hạn sau 15 phút. Tạo mã mới sẽ hủy mã trước.')).toBeVisible();
});
