import { test, expect } from './fixtures';
import type { Page } from '@playwright/test';

// UI journeys use explicit synthetic API/provider fixtures; no request reaches the retained backend.
async function fixture(page: Page, role: 'TENANT'|'LANDLORD') {
 const writes: string[] = [], previews: string[] = [];
 const invoice={id:'invoice-ai',contract_id:'contract-ai',billing_period:'2026-11-01',due_date:'2026-11-05',issue_state:'ISSUED',payment_state:'PARTIAL',overdue:true,revision:2,total:3100000,paid:100000,outstanding:3000000,refund_due:0,items:[{id:'rent-ai',category:'RENT',description:'Kỳ thuê',amount:3100000,paid:100000,outstanding:3000000}],receipts:[],proofs:[]};
 const contract={id:'contract-ai',room_id:'room-ai',tenant_profile_id:'tenant-profile-ai',start_date:'2026-01-01',end_date:'2026-12-31',status:'ACTIVE',monthly_rent:3100000,deposit_amount:500000,payment_day:5,terms:'Hai bên đối chiếu khoản cọc trước khi xác nhận.',updated_at:'2026-11-01T00:00:00Z'};
 const items=[{key:'invoice:invoice-ai:pay',source_type:'invoice',source_id:'invoice-ai',title:'Theo dõi hóa đơn kiểm thử',next_actor:role,due_date:'2026-11-05',url:'/cases/invoice/invoice-ai'},{key:'contract:contract-ai:expiry',source_type:'contract',source_id:'contract-ai',title:'Xem hợp đồng kiểm thử',next_actor:role,due_date:'2026-12-31',url:'/cases/contract/contract-ai'}];
 let revision=0;const messages: {id:string;author_id:string;body:string;created_at:string}[]=[];
 await page.route('**/api/**', async route=>{
  const path=new URL(route.request().url()).pathname, method=route.request().method();
  if(method!=='GET') {
   if(path.endsWith('/ai-preview')||path==='/api/maintenance-requests/preview')previews.push(path);
   else if(path!=='/api/auth/login')writes.push(path);
  }
  if(path==='/api/auth/login')return route.fulfill({json:{access_token:'fixture',token_type:'Bearer',user:{id:'viewer-ai',email:'viewer@smartrent.test',role}}});
  if(path==='/api/runtime-capabilities')return route.fulfill({json:{ai_enabled:true,data_mode:'synthetic',model:'gemma-4-26b-a4b-it'}});
  if(path==='/api/notifications/stream')return route.fulfill({contentType:'text/event-stream',body:': fixture\n\n'});
  if(path==='/api/work-inbox/ai-preview')return route.fulfill({json:{state:'AVAILABLE',summary:'Đối chiếu các hồ sơ đang cần phản hồi.',items,total:2,analyzed:2,counts:{invoice:1,contract:1},next_steps:['Mở hóa đơn để đối chiếu.'],missing_information:[],source_version:'inbox-v1',context_is_partial:false,expires_at:new Date(Date.now()+600000).toISOString()}});
  if(path==='/api/work-inbox')return route.fulfill({json:{items,total:2,page:1,page_size:20,source_version:'inbox-v1'}});
  if(path.endsWith('/ai-source'))return route.fulfill({json:{source_version:`source-${revision}`}});
  if(path.endsWith('/ai-preview'))return route.fulfill({json:{state:'AVAILABLE',facts:path.includes('/contract/')?'Cọc thỏa thuận: 500000 đồng.':'Phải thu: 3100000 đồng. Đã thu: 100000 đồng.',summary:path.includes('/contract/')?'Đối chiếu điều khoản và phương án cọc với hợp đồng gốc.':'Đối chiếu khoản còn nợ với hóa đơn gốc.',suggestion:'Xin làm rõ khoản cần đối chiếu.',fact_items:[],citations:path.includes('/contract/')?[{kind:'contract_terms',id:'contract-ai',quote:contract.terms}]:[],missing_information:['Cần đối chiếu thông tin còn thiếu.'],next_steps:['Mở hồ sơ gốc.'],context_is_partial:true,source_version:'source-v1',expires_at:new Date(Date.now()+600000).toISOString()}});
  if(path==='/api/maintenance-requests/preview')return route.fulfill({json:{room_id:'room-ai',original_description:route.request().postDataJSON().original_description,ai_classification_status:'NEEDS_INFORMATION',classification:{category:'PLUMBING',priority:'MEDIUM',summary:'Cần đối chiếu tình trạng vòi nước.',missing_information:['Nước rò ở vị trí nào?'],confidence:0.7},preview_token:'fixture',expires_at:new Date(Date.now()+600000).toISOString()}});
  if(path.endsWith('/messages')){messages.unshift({id:'message-ai',author_id:'viewer-ai',body:route.request().postDataJSON().body,created_at:new Date().toISOString()});revision++;return route.fulfill({json:{revision,messages,appointments:[]}});}
  if(/^\/api\/cases\/[^/]+\/[^/]+$/.test(path))return route.fulfill({json:{revision,messages,appointments:[]}});
  if(path==='/api/invoices/invoice-ai')return route.fulfill({json:invoice});
  if(path.endsWith('/payment-qr'))return route.fulfill({json:{qr:null}});
  if(path==='/api/rooms/room-ai')return route.fulfill({json:{id:'room-ai',property_id:'property-ai',room_code:'A101',status:'OCCUPIED'}});
  if(path==='/api/contracts/contract-ai')return route.fulfill({json:contract});
  if(path.endsWith('/operations'))return route.fulfill({json:{renewal:null,checkout:null,checkout_history:[],deposit_transfers:[]}});
  if(path.endsWith('/deposit/payment-instructions'))return route.fulfill({json:{amount:500000,reference:'SDSYNTHETIC',status:'RECORDED',bank_account:null,qr_image_data_url:null,receipt:{id:'deposit-ai',amount:500000,status:'HELD',held_at:'2026-01-01T00:00:00Z',refund_amount:null,deduction_amount:null,deduction_reason:null}}});
  if(path.endsWith('/utility-insights'))return route.fulfill({json:{contract_id:'contract-ai',threshold_percent:50,baseline_periods:3,months:[]}});
  if(path==='/api/invoices/report')return route.fulfill({json:{received:0,debt_by_category:[]}});
  if(path==='/api/invoices')return route.fulfill({json:{items:[invoice],page:1,page_size:100}});
  if(path==='/api/contracts')return route.fulfill({json:{items:[contract],page:1,page_size:100}});
  if(['/api/properties','/api/tenant-profiles','/api/maintenance-requests','/api/notifications','/api/media'].includes(path))return route.fulfill({json:{items:[],page:1,page_size:100}});
  return route.fallback();
 });
 await page.goto('/login');await page.getByLabel(/^Email/).fill('viewer@smartrent.test');await page.getByLabel(/^Mật khẩu/).fill('fixture-password');await page.getByRole('button',{name:'Đăng nhập',exact:true}).click();
 await expect(page.getByRole('heading',{name:'Việc cần làm',exact:true})).toBeVisible();
 return {writes,previews};
}

for(const role of ['TENANT','LANDLORD'] as const) test(`${role}: contextual explanation and draft need an explicit send`,async({page},info)=>{
 await page.setViewportSize({width:1280,height:1600});
 const f=await fixture(page,role);
 expect(f.previews).toHaveLength(0);
 if(role==='LANDLORD'){
  await page.getByRole('button',{name:'Tóm tắt công việc',exact:true}).click();
  await expect(page.getByText('2/2 việc',{exact:true})).toBeVisible();
  expect(f.writes).toHaveLength(0);
 }
 await page.locator('a[href="/cases/invoice/invoice-ai"]').first().click();
 await page.getByRole('button',{name:'Vì sao thay đổi so với tháng trước?',exact:true}).click();
 await expect(page.getByText('Đối chiếu khoản còn nợ với hóa đơn gốc.',{exact:true})).toBeVisible();
 expect(f.writes).toHaveLength(0);
 await page.getByLabel('Nội dung gửi cho bên kia').fill('Nội dung tôi đang soạn.');
 await page.getByRole('button',{name:'Đưa vào ô soạn',exact:true}).click();
 await expect(page.getByLabel('Nội dung gửi cho bên kia')).toHaveValue('Nội dung tôi đang soạn.\n\nXin làm rõ khoản cần đối chiếu.');
 expect(f.writes).toHaveLength(0);
 await page.getByRole('button',{name:'Gửi trao đổi',exact:true}).click();
 await expect.poll(()=>f.writes.length).toBe(1);
 expect(f.writes[0]).toBe('/api/cases/invoice/invoice-ai/messages');
 await expect(page.getByText('Đối chiếu khoản còn nợ với hóa đơn gốc.',{exact:true})).toHaveCount(0);
 await page.getByRole('link',{name:'Về việc cần làm',exact:true}).click();
 await page.locator('a[href="/cases/contract/contract-ai"]').first().click();
 await page.getByRole('button',{name:'So sánh hợp đồng kế tiếp',exact:true}).click();
 await expect(page.getByText('Đối chiếu điều khoản và phương án cọc với hợp đồng gốc.',{exact:true})).toBeVisible();
 await page.getByRole('region',{name:'Trợ lý AI theo hồ sơ'}).screenshot({path:info.outputPath(`${role.toLowerCase()}-contextual-ai.png`)});
 await page.setViewportSize({width:390,height:844});
 await page.keyboard.press('Escape');
 await expect.poll(()=>page.getByRole('complementary',{name:'Điều hướng SmartRent'}).evaluate(node=>node.getBoundingClientRect().right)).toBeLessThanOrEqual(0);
 await page.getByRole('region',{name:'Trợ lý AI theo hồ sơ'}).scrollIntoViewIfNeeded();
 expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
 await page.screenshot({path:info.outputPath(`${role.toLowerCase()}-contextual-ai-mobile.png`)});
});

test('maintenance preview preserves the original and never creates a request',async({page},info)=>{
 await page.setViewportSize({width:1280,height:1400});
 const f=await fixture(page,'TENANT');
 await page.locator('nav a[href="/tenant/maintenance"]').first().click();
 await page.getByRole('button',{name:'Báo sự cố mới'}).click();
 await expect(page.getByLabel('Phòng đang ở')).toHaveValue('Phòng A101');
 await expect(page.getByLabel('Chọn phòng gặp sự cố')).toHaveCount(0);
 expect(f.previews).toHaveLength(0);
 const original='Vòi nước bếp bị rò từ sáng nay.';
 await page.getByLabel('Mô tả sự cố chi tiết').fill(original);
 await page.getByRole('button',{name:'Phân tích với AI'}).click();
 await expect(page.getByText('Nước rò ở vị trí nào?')).toBeVisible();
 await expect(page.getByLabel('Mô tả sự cố chi tiết')).toHaveValue(original);
 expect(f.writes).toHaveLength(0);
 await expect(page.locator('dd').filter({hasText:'Nước / Vệ sinh'})).toBeVisible();
 await expect(page.locator('dd').filter({hasText:'Trung bình'})).toBeVisible();
 await page.getByRole('dialog').screenshot({path:info.outputPath('maintenance-room-ai.png')});
 await page.getByRole('button',{name:'Áp dụng loại và mức ưu tiên đề xuất'}).click();
 await expect(page.getByLabel('Loại vấn đề')).toHaveValue('PLUMBING');
 await page.getByLabel('Mô tả sự cố chi tiết').fill(original+' Rò tại chân vòi.');
 await expect(page.getByText('Nước rò ở vị trí nào?')).toHaveCount(0);
 expect(f.writes).toHaveLength(0);
 await page.setViewportSize({width:390,height:844});
 await expect(page.getByRole('dialog')).toBeVisible();
 expect(await page.getByRole('dialog').evaluate(node=>node.scrollWidth<=node.clientWidth)).toBe(true);
});

test('maintenance with multiple rented rooms requires an explicit room choice',async({page})=>{
 const f=await fixture(page,'TENANT');
 await page.route('**/api/contracts?**',route=>route.fulfill({json:{items:['101','202'].map(code=>({id:`contract-${code}`,room_id:`room-${code}`,tenant_profile_id:'tenant-profile-ai',start_date:'2026-01-01',end_date:'2026-12-31',status:'ACTIVE'})),page:1,page_size:100}}));
 await page.route('**/api/rooms/room-*',route=>{
  const id=new URL(route.request().url()).pathname.split('/').pop()!;
  return route.fulfill({json:{id,property_id:'property-ai',room_code:id.slice(5),status:'OCCUPIED'}});
 });
 await page.locator('nav a[href="/tenant/maintenance"]').first().click();
 await page.getByRole('button',{name:'Báo sự cố mới'}).click();
 await page.getByLabel('Mô tả sự cố chi tiết').fill('Đèn trần bị hỏng.');
 await expect(page.getByLabel('Chọn phòng gặp sự cố')).toHaveValue('');
 await expect(page.getByRole('button',{name:'Gửi yêu cầu',exact:true})).toBeDisabled();
 await expect(page.getByRole('button',{name:'Phân tích với AI'})).toBeDisabled();
 await page.getByLabel('Chọn phòng gặp sự cố').selectOption('room-202');
 await expect(page.getByRole('button',{name:'Gửi yêu cầu',exact:true})).toBeEnabled();
 expect(f.previews).toHaveLength(0);expect(f.writes).toHaveLength(0);
});

test('provider unavailability is distinct from invalid output and never retries or sends',async({page},info)=>{
 const f=await fixture(page,'TENANT');
 await page.locator('a[href="/cases/contract/contract-ai"]').first().click();
 let calls=0;
 await page.route('**/api/cases/contract/contract-ai/ai-preview',async route=>{
  calls++;
  return route.fulfill({json:{state:'UNAVAILABLE',facts:'Cọc thỏa thuận: 500000 đồng.',fact_items:[],citations:[],summary:'',suggestion:'',missing_information:[],next_steps:[],context_is_partial:true,source_version:'source-v1',expires_at:new Date(Date.now()+600000).toISOString()}});
 });
 await page.getByLabel('Câu hỏi cho trợ lý').fill('Xin giải thích phương án cọc.');
 await page.getByRole('button',{name:'Xem gợi ý AI',exact:true}).click();
 await expect(page.getByText('Dịch vụ AI đang tạm thời không khả dụng.',{exact:false})).toBeVisible();
 await expect(page.getByLabel('Câu hỏi cho trợ lý')).toHaveValue('Xin giải thích phương án cọc.');
 await expect(page.getByRole('button',{name:'Đưa vào ô soạn',exact:true})).toHaveCount(0);
 await page.getByText('Dữ kiện từ hệ thống',{exact:true}).click();
 await expect(page.getByText('Cọc thỏa thuận: 500000 đồng.',{exact:true})).toBeVisible();
 await page.getByRole('region',{name:'Trợ lý AI theo hồ sơ'}).screenshot({path:info.outputPath('provider-unavailable.png')});
 expect(calls).toBe(1);expect(f.writes).toHaveLength(0);
});

test('formatted AI output stays readable, safe and usable at narrow widths', async ({page}, info) => {
 const f = await fixture(page, 'LANDLORD');
 await page.locator('a[href="/cases/invoice/invoice-ai"]').first().click();
 const longText = 'Dữ liệu cần đối chiếu '.repeat(20) + 'abcdefghij'.repeat(30);
 let modelAssetRequests = 0;
 await page.route('https://invalid.test/**', async route => {modelAssetRequests++; await route.abort();});
 await page.route('**/api/cases/invoice/invoice-ai/ai-preview', async route => route.fulfill({json:{
  state:'AVAILABLE', facts:'Phải thu: 3100000 đồng. Đã thu: 100000 đồng.',
  summary:'## Các khoản cần đối chiếu\n\nKiểm tra **hóa đơn gốc** trước khi phản hồi.\n\n- Tiền phòng và khoản điều chỉnh.\n- Tiền điện, tiền nước theo chỉ số đã ghi.\n\n| Khoản | Ghi chú |\n| --- | --- |\n| Điện | Kiểm tra chỉ số |\n| Nước | Đối chiếu ngày đo |\n\n<p>Nội dung đã được chia rõ từng phần.</p><img src="https://invalid.test/pixel" onerror="window.aiUnsafe=true"><script>window.aiUnsafe=true</script>',
  suggestion:'<p>Xin làm rõ <strong>khoản điều chỉnh</strong> trong hóa đơn.</p>',
  fact_items:[{id:'total',label:'Phải thu',value:'3100000',source_type:'invoice',source_id:'invoice-ai'}],
  citations:[{kind:'conversation',id:'invoice-ai',quote:'Nguyên văn <b>nội dung</b> do hai bên cung cấp.'}],
  missing_information:['Thông tin về khoản điều chỉnh.', longText], next_steps:['Mở hóa đơn gốc.', 'Đối chiếu chỉ số và ngày ghi.'],
  context_is_partial:true,source_version:'v1',expires_at:new Date(Date.now()+600000).toISOString(),
 }}));
 await page.getByRole('button',{name:'Giải thích hóa đơn',exact:true}).click();
 const panel = page.getByRole('region',{name:'Trợ lý AI theo hồ sơ'});
 await expect(panel.getByRole('heading',{name:'Các khoản cần đối chiếu'})).toBeVisible();
 await expect(panel.getByText('hóa đơn gốc',{exact:true})).toBeVisible();
 await expect(panel.getByRole('table')).toBeVisible();
 await expect(panel.locator('img,script,iframe')).toHaveCount(0);
 expect(await page.evaluate(() => 'aiUnsafe' in window)).toBe(false);
 await expect(panel.getByText('Nguyên văn <b>nội dung</b> do hai bên cung cấp.')).toBeVisible();
 await page.getByRole('button',{name:'Đưa vào ô soạn'}).click();
 await expect(page.getByLabel('Nội dung gửi cho bên kia')).toHaveValue('Xin làm rõ khoản điều chỉnh trong hóa đơn.');
 for (const width of [1440, 768, 390, 320]) {
  await page.setViewportSize({width,height:1000});
  await page.keyboard.press('Escape');
  await expect.poll(()=>page.getByRole('complementary',{name:'Điều hướng SmartRent'}).evaluate(node=>node.getBoundingClientRect().right)).toBeLessThanOrEqual(width >= 1024 ? width : 0);
  expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  expect(await panel.evaluate(node=>node.scrollWidth<=node.clientWidth)).toBe(true);
  // The app scrolls inside <main>. A taller capture viewport avoids clipping an
  // element screenshot at that ancestor; interaction/overflow checks above use 1000px.
  const panelHeight = await panel.evaluate(node => node.getBoundingClientRect().height);
  await page.setViewportSize({width,height:Math.ceil(panelHeight)+200});
  await panel.scrollIntoViewIfNeeded();
  await panel.screenshot({path:info.outputPath(`ai-readable-${width}.png`)});
 }
 expect(modelAssetRequests).toBe(0);expect(f.writes).toHaveLength(0);
});
