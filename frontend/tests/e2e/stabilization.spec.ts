import {test,expect} from './fixtures';
import type { CaseAppointment } from '../../src/features/coordination/caseTypes';
test.use({timezoneId:'America/Los_Angeles'});
async function login(page:import('@playwright/test').Page){await page.goto('/login');await page.getByLabel(/^Email/).fill('owner@smartrent.test');await page.getByLabel(/^Mật khẩu/).fill('synthetic-password');await page.getByRole('button',{name:'Đăng nhập',exact:true}).click();await expect(page.getByRole('heading',{name:'Việc cần làm',exact:true})).toBeVisible();}
for (const failure of [false, true]) test(`first meter reading: ${failure ? 'real failure stays blocked' : 'empty response allows initial indices'}`, async ({page}) => {
 await page.clock.setFixedTime(new Date('2026-12-10T03:00:00Z'));
 let writes = 0;
 await page.route('**/api/**', async route => {
  const path = new URL(route.request().url()).pathname;
  if (path === '/api/auth/login') return route.fulfill({json:{access_token:'synthetic',user:{id:'owner',email:'owner@smartrent.test',role:'LANDLORD'}}});
  if (route.request().method() !== 'GET') { writes++; return route.abort(); }
  if (path === '/api/notifications/stream') return route.fulfill({contentType:'text/event-stream',body:': fixture\n\n'});
  if (path === '/api/runtime-capabilities') return route.fulfill({json:{ai_enabled:false}});
  if (path === '/api/work-inbox') return route.fulfill({json:{items:[],total:0}});
  if (path === '/api/invoices/report') return route.fulfill({json:{received:0,debt_by_category:[]}});
  if (path === '/api/rooms/room/latest-meter-reading') return failure
   ? route.fulfill({status:500,json:{error:{code:'READ_FAILED',message:'Unavailable'}}})
   : route.fulfill({status:200,body:''});
  if (path === '/api/contracts/contract/meter-readings') return route.fulfill({json:[]});
  const items = path === '/api/properties' ? [{id:'property',name:'Khu thử'}]
   : path === '/api/properties/property/rooms' ? [{id:'room',property_id:'property',room_code:'102',status:'OCCUPIED'}]
   : path === '/api/tenant-profiles' ? [{id:'tenant',full_name:'Người thuê thử'}]
   : path === '/api/contracts' ? [{id:'contract',room_id:'room',tenant_profile_id:'tenant',status:'ACTIVE',start_date:'2026-12-01',end_date:'2027-12-01'}] : [];
  if (['/api/properties','/api/properties/property/rooms','/api/tenant-profiles','/api/contracts','/api/invoices','/api/maintenance-requests','/api/notifications'].includes(path)) return route.fulfill({json:{items,page:1,page_size:100}});
  return route.fallback();
 });
 await login(page);
 await page.locator('nav a[href="/landlord/utilities"]').click();
 if (failure) {
  await expect(page.getByRole('heading',{name:'Không tải được chỉ số phòng 102'})).toBeVisible();
  await expect(page.getByRole('button',{name:'Lưu chỉ số',exact:true})).toHaveCount(0);
 } else {
  await expect(page.getByText(/Lần ghi đầu tiên:/)).toBeVisible();
  await expect(page.getByRole('button',{name:'Lưu chỉ số',exact:true})).toBeEnabled();
  await page.getByLabel('102 điện cũ',{exact:true}).fill('120');
  await page.getByLabel('102 điện mới',{exact:true}).fill('145');
  await page.getByLabel('102 nước cũ',{exact:true}).fill('30');
  await page.getByLabel('102 nước mới',{exact:true}).fill('35');
  await expect(page.getByLabel('102 điện cũ',{exact:true})).toHaveValue('120');
  await page.getByRole('button',{name:'Lịch sử chỉ số'}).click();
  await expect(page.getByText('Chưa có lịch sử chỉ số.',{exact:true})).toBeVisible();
 }
 expect(writes).toBe(0);
});

for (const role of ['LANDLORD', 'TENANT'] as const) test(`repair visit schedule: ${role} proposes or responds`, async ({page}, info) => {
 await page.clock.setFixedTime(new Date('2026-12-10T03:00:00Z'));
 await page.setViewportSize({width: role === 'LANDLORD' ? 390 : 1366, height: 1000});
 const base = '/api/cases/maintenance_request/repair-schedule';
 let revision = 4, failProposal = true;
 const writes: {path: string; body: Record<string, unknown>}[] = [];
 const appointments: CaseAppointment[] = role === 'TENANT' ? [{id:'slot',author_id:'owner',starts_at:'2026-12-11T07:00:00Z',ends_at:'2026-12-11T08:00:00Z',note:'Phòng 102, kiểm tra vòi nước.',state:'PENDING'}] : [];
 const thread = () => ({revision,messages:[],appointments});
 await page.route('**/api/**', async route => {
  const path = new URL(route.request().url()).pathname, method = route.request().method();
  if (path === '/api/auth/login') return route.fulfill({json:{access_token:'synthetic',user:{id:role === 'LANDLORD' ? 'owner' : 'tenant',email:'viewer@smartrent.test',role}}});
  if (path === base && method === 'GET') return route.fulfill({json:thread()});
  if (path.startsWith(base + '/appointments') && method === 'POST') {
   const body = route.request().postDataJSON(); writes.push({path,body});
   if (path.endsWith('/response')) { appointments[0].state = body.state; revision++; return route.fulfill({json:thread()}); }
   if (failProposal) { failProposal = false; revision++; return route.fulfill({status:409,json:{error:{code:'CONFLICT',message:'Hồ sơ vừa được cập nhật.'}}}); }
   appointments.unshift({id:'new-slot',author_id:'owner',starts_at:body.starts_at,ends_at:body.ends_at,note:body.note,state:'PENDING'}); revision++;
   return route.fulfill({json:thread()});
  }
  if (path === '/api/maintenance-requests/repair-schedule') return route.fulfill({json:{id:'repair-schedule',room_id:'room',status:'PROCESSING',original_description:'Vòi nước bếp bị rò.',workflow_revision:2}});
  if (path === '/api/maintenance-requests/repair-schedule/assignment') return route.fulfill({contentType:'application/json',body:'null'});
  if (path === '/api/maintenance-requests/repair-schedule/work-logs') return route.fulfill({json:{items:[],page:1,page_size:20}});
  if (path === '/api/notifications/stream') return route.fulfill({contentType:'text/event-stream',body:': fixture\n\n'});
  if (path === '/api/runtime-capabilities') return route.fulfill({json:{ai_enabled:false,data_mode:'synthetic'}});
  if (path === '/api/work-inbox') return route.fulfill({json:{items:[{key:'repair-schedule',source_type:'maintenance_request',source_id:'repair-schedule',title:'Xem sự cố kiểm thử',url:'/cases/maintenance_request/repair-schedule',next_actor:role}],total:1,page:1,page_size:20}});
  if (path === '/api/invoices/report') return route.fulfill({json:{received:0,debt_by_category:[]}});
  if (path === '/api/media') return route.fulfill({json:[]});
  if (['/api/properties','/api/tenant-profiles','/api/maintenance-requests','/api/notifications','/api/contracts','/api/invoices'].includes(path)) return route.fulfill({json:{items:[],page:1,page_size:100}});
  return route.fallback();
 });
 await page.goto('/login');
 await page.getByLabel(/^Email/).fill('viewer@smartrent.test'); await page.getByLabel(/^Mật khẩu/).fill('synthetic-password');
 await page.getByRole('button',{name:'Đăng nhập',exact:true}).click();
 await expect(page.getByRole('heading',{name:'Việc cần làm',exact:true})).toBeVisible();
 await page.locator('a[href="/cases/maintenance_request/repair-schedule"]').click();
 const schedule = page.getByRole('region',{name:'Lịch đến sửa chữa',exact:true});
 await expect(schedule).toBeVisible();
 await schedule.locator('summary').first().click();
 await expect(page.getByText('Đề xuất lịch mới hoặc lịch thay thế',{exact:true})).toHaveCount(0);
 if (role === 'LANDLORD') {
  await schedule.getByLabel(/Ngày đến sửa/).fill('2026-12-11');
  await schedule.getByLabel(/Từ giờ/).fill('14:00'); await schedule.getByLabel(/Đến giờ/).fill('15:00');
  await schedule.getByLabel(/Địa điểm và nội dung sửa chữa/).fill('Phòng 102, kiểm tra vòi nước.');
  await schedule.getByRole('button',{name:'Gửi đề xuất lịch',exact:true}).click();
  await expect(schedule.getByRole('alert')).toContainText('Nội dung đã được giữ lại');
  await expect(schedule.getByLabel(/Từ giờ/)).toHaveValue('14:00');
  await schedule.getByRole('button',{name:'Gửi đề xuất lịch',exact:true}).click();
  await expect(schedule.getByText('Chờ người thuê đồng ý',{exact:true})).toBeVisible();
  expect(writes).toHaveLength(2);
  expect(writes[0].body).toMatchObject({starts_at:'2026-12-11T07:00:00.000Z',ends_at:'2026-12-11T08:00:00.000Z',revision:4});
  expect(writes[1].body).toMatchObject({submission_key:writes[0].body.submission_key,revision:5});
  await expect(schedule.getByRole('button',{name:'Đồng ý lịch này'})).toHaveCount(0);
 } else {
  await expect(schedule.locator('p').filter({ hasText: /14:00 – 15:00/ })).toBeVisible();
  await schedule.getByRole('button',{name:'Đồng ý lịch này',exact:true}).click();
  await expect(schedule.getByText('Đã thống nhất',{exact:true})).toBeVisible();
  expect(writes).toEqual([{path:base+'/appointments/slot/response',body:{state:'ACCEPTED',revision:4}}]);
 }
 expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
 await schedule.scrollIntoViewIfNeeded();
 await page.screenshot({path:info.outputPath(`repair-schedule-${role}.png`)});
});

for (const width of [390, 1440]) test(`repair case overview and retained disclosure input at ${width}px`, async ({ page }, info) => {
 await page.setViewportSize({ width, height: 1000 });
 const id = 'repair-overview', base = `/api/cases/maintenance_request/${id}`;
 const writes: string[] = [], errors: string[] = [];
 page.on('pageerror', error => errors.push(error.message));
 const item = { id, room_id: 'room', status: 'COMPLETED', original_description: 'Điện bị rò rỉ ở bếp', completion_note: 'Đã thay dây dẫn và kiểm tra an toàn. Người thuê xác nhận sử dụng bình thường.', category: 'ELECTRICITY', priority: 'HIGH', created_at: '2026-12-08T01:00:00Z', updated_at: '2026-12-10T02:00:00Z', workflow_revision: 4 };
 const thread = { revision: 2, appointments: [{ id: 'slot', author_id: 'tenant', starts_at: '2026-12-12T00:45:00Z', ends_at: '2026-12-12T10:45:00Z', note: 'Phòng 102. Gọi khi đến.', state: 'PENDING' }], messages: [{ id: 'message', author_id: 'owner', body: 'Đã kiểm tra lại thiết bị tại bếp.', created_at: '2026-12-10T02:00:00Z' }] };
 await page.route('**/api/**', async route => {
  const path = new URL(route.request().url()).pathname, method = route.request().method();
  if (path === '/api/auth/login') return route.fulfill({ json: { access_token: 'synthetic', user: { id: 'tenant', email: 'viewer@smartrent.test', role: 'TENANT' } } });
  if (method !== 'GET') writes.push(path);
  if (path === base) return route.fulfill({ json: thread });
  if (path === `/api/maintenance-requests/${id}`) return route.fulfill({ json: item });
  if (path === `/api/maintenance-requests/${id}/work-logs`) return route.fulfill({ json: { items: [{ id: 'work-log', performed_by: 'Thợ kiểm thử', work_description: 'Thay dây dẫn, đo cách điện.', created_at: item.updated_at }], page: 1, page_size: 20 } });
  if (path === `/api/maintenance-requests/${id}/history`) return route.fulfill({ json: [{ id: 'history', status: 'COMPLETED', reason: 'Người thuê đã xác nhận.', created_at: item.updated_at }] });
  if (path === '/api/work-inbox') return route.fulfill({ json: { items: [{ key: id, source_type: 'maintenance_request', source_id: id, title: 'Xem hồ sơ kiểm thử', url: `/cases/maintenance_request/${id}`, next_actor: 'TENANT' }], total: 1, page: 1, page_size: 20 } });
  if (path === '/api/runtime-capabilities') return route.fulfill({ json: { ai_enabled: false, data_mode: 'synthetic' } });
  if (path === '/api/notifications/stream') return route.fulfill({ contentType: 'text/event-stream', body: ': fixture\n\n' });
  if (path === '/api/media') return route.fulfill({ json: [] });
  if (['/api/contracts', '/api/invoices', '/api/maintenance-requests', '/api/notifications'].includes(path)) return route.fulfill({ json: { items: [], page: 1, page_size: 100 } });
  return route.fallback();
 });
 await page.goto('/login');
 await page.getByLabel(/^Email/).fill('viewer@smartrent.test'); await page.getByLabel(/^Mật khẩu/).fill('synthetic-password');
 await page.getByRole('button', { name: 'Đăng nhập', exact: true }).click();
 await page.locator('a[href="/cases/maintenance_request/repair-overview"]').click();
 const overview = page.getByRole('region', { name: 'Tổng quan sửa chữa' });
 await expect(overview.getByText(item.original_description, { exact: true })).toBeVisible();
 await expect(overview.getByText(item.completion_note, { exact: true })).toBeVisible();
 await expect(overview.getByText('Đã hoàn thành', { exact: true })).toBeVisible();
 const schedule = page.getByRole('region', { name: 'Lịch đến sửa chữa', exact: true });
 await expect(schedule.getByText(/Chờ chủ trọ đồng ý ·/)).toBeVisible();
 await expect(page.getByRole('textbox')).toHaveCount(0);
 await expect(page.getByRole('button', { name: 'Mở lại yêu cầu', exact: true })).toHaveCount(0);
 expect(await page.locator('main').evaluate(element => element.scrollHeight <= element.clientHeight)).toBe(true);
 await page.screenshot({ path: info.outputPath(`repair-overview-${width}.png`), fullPage: true });

 // Disclosure toggles preserve local drafts and do not submit anything.
 await schedule.locator('summary').first().focus(); await page.keyboard.press('Enter');
 await schedule.getByLabel(/Địa điểm và nội dung sửa chữa/).fill('Nội dung lịch đang soạn.');
 await schedule.locator('summary').first().click(); await schedule.locator('summary').first().click();
 await expect(schedule.getByLabel(/Địa điểm và nội dung sửa chữa/)).toHaveValue('Nội dung lịch đang soạn.');
 await schedule.locator('summary').first().click();
 const discussion = page.locator('summary').filter({ hasText: 'Trao đổi & hình ảnh' });
 await discussion.click();
 await expect(page.getByText(thread.messages[0].body, { exact: true })).toBeVisible();
 await page.getByLabel('Nội dung gửi cho bên kia').fill('Trao đổi đang soạn.');
 await discussion.click(); await discussion.click();
 await expect(page.getByLabel('Nội dung gửi cho bên kia')).toHaveValue('Trao đổi đang soạn.');
 await discussion.click();
 await page.locator('summary').filter({ hasText: /^Nhật ký sửa chữa$/ }).click();
 await expect(page.getByText('Thay dây dẫn, đo cách điện.', { exact: true })).toBeVisible();
 await page.locator('summary').filter({ hasText: /^Lịch sử xử lý$/ }).click();
 await expect(page.getByText('Người thuê đã xác nhận.', { exact: true })).toBeVisible();
 await page.locator('summary').filter({ hasText: 'Yêu cầu sửa lại' }).click();
 const reopen = page.getByRole('button', { name: 'Mở lại yêu cầu', exact: true });
 await expect(reopen).toBeDisabled();
 await page.getByLabel('Lý do cần xử lý tiếp').fill('Thiết bị lại phát sinh sự cố.');
 await expect(reopen).toBeEnabled();
 expect(writes).toEqual([]); expect(errors).toEqual([]);
 expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
});
