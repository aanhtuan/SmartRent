import { test, expect } from './fixtures';
const id='53a8594c-acee-4b83-b96d-e8c746ff293f';
for(const width of [390,1440])test(`technician ${width}px: retained form, safe retry, conflict refresh and revocation`,async({page},info)=>{
 await page.setViewportSize({width,height:900});await page.clock.install();let attempts=0,revision=2,revoked=false,status='PROCESSING';const writes:Record<string,unknown>[]=[];
 const job=()=>({id,room_code:'P-101',property_name:'Nhà trọ thử nghiệm',address:'Địa chỉ giả lập',original_description:'Vòi nước rò ở bếp',status,workflow_revision:revision,assignment:{id:'assignment-1',instructions:'Kiểm tra lúc 9 giờ'}});
 await page.route('**/api/**',async route=>{
  const path=new URL(route.request().url()).pathname;
  if(path==='/api/auth/login')return route.fulfill({json:{access_token:'synthetic',user:{id:'technician',email:'tech@smartrent.test',role:'TECHNICIAN'}}});
  if(path.endsWith('/work-reports')){
   if(route.request().method()==='POST'){
    writes.push(route.request().postDataJSON());attempts++;
    if(attempts===1){revision=3;return route.abort('failed');}
    if(attempts===2)return route.fulfill({status:409,json:{error:{code:'CONFLICT',message:'Dữ liệu đã thay đổi. Vui lòng thử lại.'}}});
    return route.fulfill({status:201,json:{id:'report',...writes.at(-1)}});
   }
   return route.fulfill({json:{items:[],page:1,page_size:20}});
  }
  if(path===`/api/technician-jobs/${id}`)return revoked?route.fulfill({status:404,json:{error:{code:'NOT_FOUND',message:'Không còn được giao'}}}):route.fulfill({json:job()});
  if(path==='/api/technician-jobs')return route.fulfill({json:{items:revoked?[]:[job()],page:1,page_size:20}});
  if(path==='/api/runtime-capabilities')return route.fulfill({json:{ai_enabled:false,data_mode:'synthetic'}});
  if(path==='/api/notifications/stream')return route.fulfill({contentType:'text/event-stream',body:': fixture\n\n'});
  if(path==='/api/notifications')return route.fulfill({json:{items:[],page:1,page_size:20}});
  return route.fallback();
 });
 await page.goto('/login');await page.getByLabel(/^Email/).fill('tech@smartrent.test');await page.getByLabel(/^Mật khẩu/).fill('synthetic-password');await page.getByRole('button',{name:'Đăng nhập',exact:true}).click();
 await expect(page).toHaveURL(/\/technician\/jobs$/);await expect(page.locator('nav a[href="/landlord/technicians"]')).toHaveCount(0);
 await page.getByRole('button',{name:'Mở công việc'}).click();await page.getByLabel('Loại báo cáo').selectOption('RESULT');await page.getByLabel('Chi phí sửa chữa (đ)').fill('0');await page.getByLabel('Công việc đã thực hiện').fill('Đã thay gioăng và kiểm tra kín.');
 await page.getByRole('button',{name:'Gửi báo cáo'}).click();await expect(page.getByRole('alert')).toContainText('Nội dung đã được giữ lại');
 await expect(page.getByLabel('Công việc đã thực hiện')).toHaveValue('Đã thay gioăng và kiểm tra kín.');
 await page.getByRole('button',{name:'Gửi báo cáo'}).click();await expect(page.getByRole('alert')).toContainText('Dữ liệu đã thay đổi');expect(writes[1]).toEqual(writes[0]);
 await page.getByRole('button',{name:'Gửi báo cáo'}).click();await expect(page.getByText('Đã gửi báo cáo cho chủ trọ.')).toBeVisible();expect(writes[2].revision).toBe(3);expect(writes[2].submission_key).not.toBe(writes[0].submission_key);
 expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);await page.locator('main').evaluate(el=>el.scrollTo(0,0));await page.screenshot({path:info.outputPath(`technician-${width}.png`),fullPage:true});
 status='AWAITING_CONFIRMATION';await page.clock.fastForward(15000);
 await expect(page.getByText('Chủ trọ đã gửi kết quả, đang chờ người thuê xác nhận.',{exact:true})).toBeVisible();
 await expect(page.getByLabel('Công việc đã thực hiện')).toHaveCount(0);
 revoked=true;await page.getByRole('button',{name:'Trở về danh sách'}).click();await page.getByRole('button',{name:'Mở công việc'}).click();
 // Revisit performs a fresh authorized read; stale content disappears on a denied read.
 await expect(page.getByText('Không truy cập được công việc',{exact:true})).toBeVisible();await expect(page.getByLabel('Công việc đã thực hiện')).toHaveCount(0);
});
