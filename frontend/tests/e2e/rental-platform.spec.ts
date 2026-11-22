import { test, expect } from './fixtures';

test('guest finds a public room and sees login requirement without private rental data', async ({page})=>{
 await page.route('**/api/public/rooms**',route=>route.fulfill({json:{items:[{id:'public-room',title:'Phòng mẫu công khai',property_name:'Khu A',address:'Địa chỉ mẫu',monthly_rent:2500000,area_m2:25,description:'Phòng demo',image_urls:[],deposit_amount:2500000,room_type:'Studio',amenities:'Wifi',rules:'Giữ yên lặng',contact:'Liên hệ demo',max_occupants:2,electricity_rate:3500,water_rate:12000}]}}));
 await page.goto('/tim-phong');
 await expect(page.getByRole('heading',{name:'Tìm phòng và bắt đầu hành trình thuê'})).toBeVisible();
 await page.getByRole('button',{name:'Xem chi tiết & liên hệ'}).click();
 await expect(page.getByRole('link',{name:'Đăng nhập để đặt lịch hoặc gửi yêu cầu thuê'})).toBeVisible();
 await expect(page.getByText('Liên hệ: Liên hệ demo')).toBeVisible();
 await expect(page.getByRole('button',{name:'Gửi yêu cầu',exact:true})).toHaveCount(0);
});

test('tenant sees debt per item and reporting a transfer does not pay the invoice', async ({page})=>{
 const invoice={id:'invoice-demo',contract_id:'contract-demo',billing_period:'2026-11-01',due_date:'2026-11-10',issue_state:'ISSUED',payment_state:'PARTIAL',overdue:true,revision:2,total:2950000,paid:2600000,outstanding:350000,items:[{id:'rent',category:'RENT',description:'Kỳ 11',amount:2500000,paid:2500000,outstanding:0},{id:'electricity',category:'ELECTRICITY',description:'Kỳ 11',amount:350000,paid:0,outstanding:350000},{id:'water',category:'WATER',description:'Kỳ 11',amount:100000,paid:100000,outstanding:0}],receipts:[],proofs:[] as {id:string;note:string;state:string;response:null}[]};
 await page.route('**/api/**',async route=>{
  const path=new URL(route.request().url()).pathname;
  if(path==='/api/auth/login')return route.fulfill({json:{access_token:'fixture',token_type:'Bearer',user:{id:'tenant-demo',email:'tenant@smartrent.test',role:'TENANT'}}});
  if(path==='/api/invoices')return route.fulfill({json:{items:[invoice]}});
  if(path==='/api/invoices/invoice-demo/proofs'){invoice.proofs=[{id:'proof',note:'Mã chuyển khoản demo',state:'PENDING',response:null}];return route.fulfill({json:invoice});}
  if(path==='/api/contracts'||path==='/api/payments'||path==='/api/maintenance-requests'||path==='/api/notifications')return route.fulfill({json:{items:[]}});
  if(path==='/api/notifications/stream')return route.fulfill({contentType:'text/event-stream',body:': fixture\n\n'});
  return route.fallback();
 });
 await page.goto('/login');await page.getByLabel(/Email/i).fill('tenant@smartrent.test');await page.getByLabel(/^Mật khẩu/).fill('fixture-password');await page.getByRole('button',{name:/Đăng nhập/}).click();
 await page.getByRole('link',{name:'Hóa đơn từng khoản',exact:true}).click();
 await expect(page.getByRole('row').filter({hasText:'Tiền điện'})).toContainText('350.000');
 await page.getByLabel('Báo đã chuyển khoản (chờ đối soát)').fill('Mã chuyển khoản demo');await page.getByRole('button',{name:'Gửi thông tin thanh toán'}).click();
 await expect(page.getByText('Thông tin thanh toán: Mã chuyển khoản demo · Chờ đối soát')).toBeVisible();
 await expect(page.getByText(/Còn nợ 350.000/)).toBeVisible();
 await expect(page.getByRole('button',{name:'Xác nhận đã đối soát và thu tiền'})).toHaveCount(0);
});
