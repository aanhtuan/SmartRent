import {test,expect,Page,APIRequestContext} from '@playwright/test';
import fs from 'node:fs';import crypto from 'node:crypto';
import {assertSyntheticRuntime} from './synthetic-runtime';
const file=process.env.SMARTRENT_E2E_RUNTIME || '../.local/operations-runtime.json';
test.skip(!fs.existsSync(file),'Run scripts/verify-synthetic.py; never uses retained data.');
const config=fs.existsSync(file)?JSON.parse(fs.readFileSync(file,'utf8')):{accounts:{},base_url:''};
test.beforeAll(async({request})=>{if(fs.existsSync(file))await assertSyntheticRuntime(request,config);});
async function api(request:APIRequestContext,token:string,method:string,url:string,data?:unknown,status=200){const r=await request.fetch(config.base_url+url,{method,data,headers:{Authorization:`Bearer ${token}`}});expect(r.status(),`${method} ${url}`).toBe(status);return status===204?null:r.json();}
async function loginToken(request:APIRequestContext,account:{email:string;password:string}){const r=await request.post(config.base_url+'/api/auth/login',{data:account});expect(r.status()).toBe(200);return (await r.json()).access_token as string;}
async function login(page:Page,account:{email:string;password:string},technician=false,heading?:string){await page.goto('/login');await page.getByLabel(/^Email/).fill(account.email);await page.getByLabel(/^Mật khẩu/).fill(account.password);await page.getByRole('button',{name:'Đăng nhập',exact:true}).click();await expect(page.getByRole('heading',{name:heading??(technician?'Việc của tôi':'Việc cần làm'),exact:true})).toBeVisible();}
async function nav(page:Page,href:string){const menu=page.getByRole('button',{name:'Mở menu'});if(await menu.isVisible())await menu.click();await page.locator(`nav a[href="${href}"]`).click();}
async function action(page:Page,name:string,path:string){const response=page.waitForResponse(r=>r.url().includes(path)&&r.request().method()!=='GET');await page.getByRole('button',{name,exact:true}).click();expect((await response).ok()).toBe(true);}

test('three authenticated sessions: provision, assign, evidence, reject, approve, tenant reopen, revoke and disable',async({browser,request},info)=>{
 const suffix=crypto.randomUUID().slice(0,8),owner=config.accounts.LANDLORD_ONE;
 const ownerToken=await loginToken(request,owner),tenant={email:`repair.${suffix}@smartrent.test`,password:crypto.randomUUID()},tech={email:`tech.${suffix}@smartrent.test`,password:crypto.randomUUID()};
 const profile=await api(request,ownerToken,'POST','/api/tenant-profiles/provision',{...tenant,full_name:'Người thuê synthetic'},201),tenantToken=await loginToken(request,tenant);
 const property=await api(request,ownerToken,'POST','/api/properties',{name:`Nhà sửa chữa ${suffix}`,address:'Địa chỉ synthetic'},201);
 const room=await api(request,ownerToken,'POST',`/api/properties/${property.id}/rooms`,{room_code:`T-${suffix}`},201);
 const today=new Date().toLocaleDateString('en-CA',{timeZone:'Asia/Ho_Chi_Minh'});
 const contract=await api(request,ownerToken,'POST','/api/contracts',{room_id:room.id,tenant_profile_id:profile.id,start_date:today,end_date:today.slice(0,4)+'-12-31',monthly_rent:2000000,deposit_amount:0},201);
 await api(request,ownerToken,'POST',`/api/contracts/${contract.id}/lifecycle`,{action:'REQUEST_CONFIRMATION'});
 await api(request,ownerToken,'POST',`/api/contracts/${contract.id}/sign`,{signature:'Synthetic landlord signature'});await api(request,tenantToken,'POST',`/api/contracts/${contract.id}/sign`,{signature:'Synthetic tenant signature'});
 await api(request,ownerToken,'POST',`/api/contracts/${contract.id}/lifecycle`,{action:'CONFIRM_HANDOVER'});await api(request,tenantToken,'POST',`/api/contracts/${contract.id}/lifecycle`,{action:'CONFIRM_HANDOVER'});await api(request,ownerToken,'POST',`/api/contracts/${contract.id}/lifecycle`,{action:'ACTIVATE'});
 const oc=await browser.newContext({viewport:{width:1440,height:1000}}),tc=await browser.newContext({viewport:{width:390,height:844}}),wc=await browser.newContext({viewport:{width:390,height:844}});
 const op=await oc.newPage(),tp=await tc.newPage(),wp=await wc.newPage();
 try{
  await login(op,owner);await nav(op,'/landlord/technicians');await op.getByRole('button',{name:'Cấp tài khoản thợ',exact:true}).click();
  await op.getByLabel('Họ tên thợ').fill(`Thợ synthetic ${suffix}`);await op.getByLabel('Email đăng nhập').fill(tech.email);await op.getByLabel('Mật khẩu ban đầu').fill(tech.password);
  const provision=op.waitForResponse(r=>r.url().endsWith('/api/technicians/provision'));await op.getByRole('button',{name:'Tạo tài khoản',exact:true}).click();const technician=await (await provision).json();
  await expect(op.getByText(`Thợ synthetic ${suffix}`,{exact:true})).toBeVisible();const techToken=await loginToken(request,tech);await login(wp,tech,true);
  await login(tp,tenant);await nav(tp,'/tenant/maintenance');await tp.getByRole('button',{name:'Báo sự cố mới'}).click();const description=`Vòi nước rò synthetic ${suffix}`;await tp.getByLabel('Mô tả sự cố chi tiết').fill(description);await tp.getByLabel('Loại vấn đề').selectOption('PLUMBING');
  const created=tp.waitForResponse(r=>r.url().endsWith('/api/maintenance-requests')&&r.request().method()==='POST');await tp.getByRole('button',{name:'Gửi yêu cầu',exact:true}).click();const repair=await (await created).json(),base=`/api/maintenance-requests/${repair.id}`;
  await nav(op,'/landlord/maintenance');
  const card=op.getByText(description,{exact:true}).locator('xpath=ancestor::div[.//summary[contains(.,"Phân công thợ")]][1]');
  await card.getByRole('button',{name:'Tiếp nhận',exact:true}).click();await card.locator('summary').filter({hasText:'Phân công thợ & báo cáo'}).click();
  await card.getByLabel('Thợ thực hiện').selectOption(technician.id);await card.getByLabel('Hướng dẫn và lịch thực hiện').fill('Kiểm tra van và thay gioăng lúc 9 giờ.');await action(op,'Giao việc','/assignment');
  // A full page of assigned jobs makes the latency check include the bounded per-job location lookups.
  for(let i=0;i<19;i++){
   const extra=await api(request,tenantToken,'POST','/api/maintenance-requests',{room_id:room.id,original_description:`Kiểm tra bổ sung ${i}`,submission_key:crypto.randomUUID()},201);
   await api(request,ownerToken,'PATCH',`/api/maintenance-requests/${extra.id}/status`,{status:'PROCESSING',revision:0});
   await api(request,ownerToken,'POST',`/api/maintenance-requests/${extra.id}/assignment`,{technician_id:technician.id,instructions:'Kiểm tra synthetic',revision:1,submission_key:crypto.randomUUID()});
  }
  const samples:number[]=[];
  for(let i=0;i<20;i++){const started=performance.now();const listing=await api(request,techToken,'GET','/api/technician-jobs?page_size=20');expect(listing.items).toHaveLength(20);samples.push(performance.now()-started);}
  samples.sort((a,b)=>a-b);console.log(`SYNTHETIC_JOB_READ jobs_per_page=20 samples=20 p50_ms=${Math.round(samples[9])} p95_ms=${Math.round(samples[18])}`);expect(samples[18]).toBeLessThan(1500);
  await expect(wp.getByRole('button',{name:'Mở công việc'}).first()).toBeVisible();await wp.getByText(description,{exact:true}).locator('..').getByRole('button',{name:'Mở công việc'}).click();await expect(wp.getByText(description,{exact:true})).toBeVisible();
  await wp.getByLabel('Công việc đã thực hiện').fill('Đang kiểm tra van.');await action(wp,'Gửi báo cáo','/work-reports');await expect(wp.getByText('Đang kiểm tra van.',{exact:true})).toBeVisible();
  await wp.getByLabel('Loại báo cáo').selectOption('RESULT');await wp.getByLabel('Chi phí sửa chữa (đ)').fill('0');await wp.getByLabel('Công việc đã thực hiện').fill('Đã thay gioăng, thử nước.');
  const imageResponse=wp.waitForResponse(r=>r.url().endsWith('/api/media/upload'));
  await wp.getByLabel('Ảnh sửa chữa').setInputFiles({name:'repair.png',mimeType:'image/png',buffer:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jS1sAAAAASUVORK5CYII=','base64')});
  const image=await (await imageResponse).json();await expect(wp.getByText('Đã đính kèm 1 ảnh cho báo cáo này.')).toBeVisible();await action(wp,'Gửi báo cáo','/work-reports');
  await api(request,tenantToken,'GET',`/api/media/${image.id}`,undefined,404);
  await expect(card.getByText('Đã thay gioăng, thử nước.',{exact:true}).first()).toBeVisible();await card.getByLabel('Nhận xét duyệt kết quả').fill('Kiểm tra thêm khi mở van lớn.');await action(op,'Yêu cầu thợ bổ sung','/review');
  await expect(wp.getByText('Cần bổ sung: Kiểm tra thêm khi mở van lớn.')).toBeVisible();
  await wp.getByLabel('Chi phí sửa chữa (đ)').fill('0');await wp.getByLabel('Công việc đã thực hiện').fill('Đã kiểm tra dưới tải lớn, không còn rò.');await action(wp,'Gửi báo cáo','/work-reports');
  await expect(card.getByText('Đã kiểm tra dưới tải lớn, không còn rò.',{exact:true}).first()).toBeVisible();await card.getByLabel('Nhận xét duyệt kết quả').fill('Chủ trọ đã kiểm tra thực tế.');await action(op,'Duyệt, gửi người thuê xác nhận','/review');
  expect((await api(request,ownerToken,'GET',base)).status).toBe('AWAITING_CONFIRMATION');
  await tp.getByRole('link',{name:'Mở hồ sơ để phản hồi kết quả và trao đổi'}).click();await tp.getByLabel('Phản hồi sau sửa chữa').fill('Cần thử thêm vào buổi tối.');await action(tp,'Chưa đạt, yêu cầu xử lý tiếp','/status');
  await api(request,techToken,'GET',`/api/technician-jobs/${repair.id}`,undefined,404);
  // Reopening requires a fresh assignment; review controls for the old assignment stay absent.
  await expect(card.getByText('Chưa giao thợ; chủ trọ có thể tự xử lý.')).toBeVisible();await expect(card.getByLabel('Nhận xét duyệt kết quả')).toHaveCount(0);
  await card.getByLabel('Thợ thực hiện').selectOption(technician.id);await card.getByLabel('Hướng dẫn và lịch thực hiện').fill('Kiểm tra lại buổi tối.');await action(op,'Giao việc','/assignment');
  await wp.getByRole('button',{name:'Trở về danh sách'}).click();await wp.getByText(description,{exact:true}).locator('..').getByRole('button',{name:'Mở công việc'}).click();await wp.getByLabel('Loại báo cáo').selectOption('RESULT');await wp.getByLabel('Chi phí sửa chữa (đ)').fill('0');await wp.getByLabel('Công việc đã thực hiện').fill('Đã kiểm tra lại buổi tối, hoàn tất.');await action(wp,'Gửi báo cáo','/work-reports');
  await expect(card.getByText('Đã kiểm tra lại buổi tối, hoàn tất.',{exact:true}).first()).toBeVisible();await card.getByLabel('Nhận xét duyệt kết quả').fill('Xác minh hoàn tất lần hai.');await action(op,'Duyệt, gửi người thuê xác nhận','/review');
  await expect(wp.getByLabel('Công việc đã thực hiện')).toHaveCount(0);
  await wp.locator('main').evaluate(el=>el.scrollTo(0,0));
  await wp.screenshot({path:info.outputPath('technician-phone-reviewed.png'),fullPage:true});await op.screenshot({path:info.outputPath('landlord-repair-review.png'),fullPage:true});
  await action(tp,'Xác nhận đã giải quyết','/status');expect((await api(request,tenantToken,'GET',base)).status).toBe('COMPLETED');await api(request,techToken,'GET',`/api/technician-jobs/${repair.id}`,undefined,404);
  await nav(wp,'/notifications');await expect(wp.getByText('Chủ trọ đã duyệt kết quả; đang chờ người thuê xác nhận.',{exact:true}).first()).toBeVisible();await wp.reload();await login(wp,tech,true,'Thông báo');await nav(wp,'/notifications');await expect(wp.getByText('Chủ trọ đã duyệt kết quả; đang chờ người thuê xác nhận.',{exact:true}).first()).toBeVisible();
  await nav(op,'/landlord/technicians');const techCard=op.getByText(`Thợ synthetic ${suffix}`,{exact:true}).locator('..');await techCard.getByRole('button',{name:'Khóa tài khoản'}).click();await action(op,'Xác nhận khóa','/disable');await api(request,techToken,'GET','/api/users/me',undefined,401);
  await nav(wp,'/technician/jobs');await expect(wp).toHaveURL(/\/login$/);
  expect(await tp.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
 }finally{await oc.close();await tc.close();await wc.close();}
});
