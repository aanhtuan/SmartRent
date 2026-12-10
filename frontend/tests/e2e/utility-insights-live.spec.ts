import { assertSyntheticRuntime } from './synthetic-runtime';
import {test,expect,Page,APIRequestContext} from '@playwright/test';
import fs from 'node:fs';import crypto from 'node:crypto';
const runtimeFile=process.env.SMARTRENT_E2E_RUNTIME || '../.local/utility-insights-runtime.json';
test.skip(!fs.existsSync(runtimeFile),'Start the isolated synthetic harness first.');
const config=fs.existsSync(runtimeFile)?JSON.parse(fs.readFileSync(runtimeFile,'utf8')):{accounts:{},base_url:''};
test.beforeAll(async ({request}) => { if(fs.existsSync(runtimeFile)) await assertSyntheticRuntime(request,config); });
const owner=config.accounts.LANDLORD_ONE;
const iso=(date:Date)=>date.toLocaleDateString('en-CA',{timeZone:'Asia/Ho_Chi_Minh'});
const today=iso(new Date()),now=new Date(today+'T12:00:00'),period=today.slice(0,7)+'-01';
async function api(request:APIRequestContext,token:string,method:string,url:string,data?:unknown,expected=200){const r=await request.fetch(config.base_url+url,{method,headers:{Authorization:`Bearer ${token}`},data});expect(r.status(),`${method} ${url}`).toBe(expected);return r.json();}
async function login(page:Page,account:{email:string;password:string}){await page.goto('/login');await page.getByLabel(/^Email/).fill(account.email);await page.getByLabel(/^Mật khẩu/).fill(account.password);await page.getByRole('button',{name:'Đăng nhập',exact:true}).click();await expect(page.getByRole('heading',{name:'Việc cần làm',exact:true})).toBeVisible();}
async function nav(page:Page,href:string){const menu=page.getByRole('button',{name:'Mở menu'});if(await menu.isVisible())await menu.click();await page.locator(`nav a[href="${href}"]`).click();}
test('two roles: enter actual readings, issue invoice, durable alert, tenant statistics and AI fallback',async({browser,request},info)=>{
 const ownerToken=(await (await request.post(config.base_url+'/api/auth/login',{data:owner})).json()).access_token;
 const suffix=crypto.randomUUID().slice(0,8),tenant={email:`utility.${suffix}@smartrent.test`,password:crypto.randomUUID()};
 const profile=await api(request,ownerToken,'POST','/api/tenant-profiles/provision',{...tenant,full_name:'Người thuê kiểm thử điện nước'},201);
 const tenantToken=(await (await request.post(config.base_url+'/api/auth/login',{data:tenant})).json()).access_token;
 const property=await api(request,ownerToken,'POST','/api/properties',{name:`Điện nước ${suffix}`,address:'Địa chỉ giả lập'},201);
 const room=await api(request,ownerToken,'POST',`/api/properties/${property.id}/rooms`,{room_code:`U-${suffix}`},201);
 await api(request,ownerToken,'PUT',`/api/properties/${property.id}/tariffs`,{electricity_rate:3000,water_rate:10000,internet_fee:100000,garbage_fee:0,other_fees:0});
 const first=new Date(now.getFullYear(),now.getMonth()-4,1,12),end=new Date(now.getFullYear()+1,now.getMonth(),1,12);
 const contract=await api(request,ownerToken,'POST','/api/contracts',{room_id:room.id,tenant_profile_id:profile.id,start_date:iso(first),end_date:iso(end),monthly_rent:2000000,deposit_amount:0},201);
 await api(request,ownerToken,'POST',`/api/contracts/${contract.id}/lifecycle`,{action:'REQUEST_CONFIRMATION'});
 await api(request,ownerToken,'POST',`/api/contracts/${contract.id}/sign`,{signature:'Synthetic owner signature'});
 await api(request,tenantToken,'POST',`/api/contracts/${contract.id}/sign`,{signature:'Synthetic tenant signature'});
 await api(request,ownerToken,'POST',`/api/contracts/${contract.id}/lifecycle`,{action:'CONFIRM_HANDOVER'});
 await api(request,tenantToken,'POST',`/api/contracts/${contract.id}/lifecycle`,{action:'CONFIRM_HANDOVER'});
 await api(request,ownerToken,'POST',`/api/contracts/${contract.id}/lifecycle`,{action:'ACTIVATE'});
 // Seed historical comparison only. The affected current reading/creation/issue journey uses UI.
 let electricity=0,water=0;
 for(let i=0;i<4;i++){
  const p=new Date(first.getFullYear(),first.getMonth()+i,1,12),recorded=new Date(p.getFullYear(),p.getMonth()+1,0,12),days=recorded.getDate();
  const nextElectricity=electricity+(i?days*10:0),nextWater=water+(i?days:0);
  await api(request,ownerToken,'POST','/api/meter-readings',{room_id:room.id,contract_id:contract.id,billing_period:iso(p),recorded_date:iso(recorded),old_electricity_kwh:electricity,new_electricity_kwh:nextElectricity,old_water_m3:water,new_water_m3:nextWater},201);
  const bill=await api(request,ownerToken,'POST','/api/invoices/from-meter-reading',{contract_id:contract.id,billing_period:iso(p),due_date:iso(recorded)},201);
  await api(request,ownerToken,'POST',`/api/invoices/${bill.id}/issue`,{revision:0});electricity=nextElectricity;water=nextWater;
 }
 const oc=await browser.newContext({viewport:{width:1440,height:1000}}),tc=await browser.newContext({viewport:{width:390,height:844}}),op=await oc.newPage(),tp=await tc.newPage();
 try{
  await login(op,owner);await nav(op,'/landlord/utilities');await op.getByLabel('Khu trọ',{exact:true}).selectOption(property.id);
  await expect(op.getByLabel(`${room.room_code} điện cũ`)).toHaveValue(String(electricity));
  await op.getByLabel(/^Ngày ghi chỉ số/).fill(today);
  await op.getByLabel('Hạn thanh toán hóa đơn').fill(today);
  await op.getByLabel(`${room.room_code} điện mới`).fill(String(electricity+now.getDate()*15));
  await op.getByLabel(`${room.room_code} nước mới`).fill(String(water+now.getDate()));
  const reading=op.waitForResponse(r=>r.url().endsWith('/api/meter-readings')&&r.request().method()==='POST');
  await op.getByRole('button',{name:'Lưu chỉ số',exact:true}).click();expect((await reading).status()).toBe(201);
  const created=op.waitForResponse(r=>r.url().endsWith('/api/invoices/from-meter-reading')&&r.request().method()==='POST');
  await op.getByRole('button',{name:'Tạo hóa đơn nháp',exact:true}).click();const invoice=await (await created).json();
  await login(tp,tenant);await nav(tp,'/tenant/utility-insights');
  await expect(tp.getByRole('heading',{name:'Thống kê điện nước',exact:true})).toBeVisible();await expect(tp.getByText('Mức dùng tăng cao — cần kiểm tra',{exact:true})).toHaveCount(0);
  await nav(op,'/invoices');await op.getByLabel('Trạng thái',{exact:true}).selectOption('DRAFT');await op.getByRole('button',{name:room.room_code,exact:true}).first().click();
  const issued=op.waitForResponse(r=>r.url().includes(`/invoices/${invoice.id}/issue`)&&r.request().method()==='POST');await op.getByRole('button',{name:'Phát hành hóa đơn',exact:true}).click();expect((await issued).status()).toBe(200);
  await nav(tp,'/notifications');const alert=tp.locator('article').filter({hasText:'Mức dùng điện hoặc nước tăng từ 50%'});await expect(alert).toHaveCount(1);
  await alert.getByRole('link',{name:'Mở nội dung liên quan'}).click();await expect(tp.getByText('Mức dùng tăng cao — cần kiểm tra',{exact:true})).toBeVisible();
  await expect(tp.getByLabel('Kỳ phân tích')).toHaveValue(period);await expect(tp.getByRole('list',{name:'Lượng điện theo tháng'})).toBeVisible();
  const ai=tp.waitForResponse(r=>r.url().endsWith('/utility-insights/ai-preview'));await tp.getByRole('button',{name:'AI giải thích',exact:true}).click();expect((await ai).status()).toBe(503);
  await expect(tp.getByText(/AI chưa trả được giải thích hợp lệ/)).toBeVisible();await expect(tp.getByText(/quan sát đồng hồ/)).toBeVisible();
  await tp.screenshot({path:info.outputPath('tenant-utility-insights-ai-fallback.png'),fullPage:true});
  await tp.getByRole('heading',{name:'Thống kê điện nước',exact:true}).scrollIntoViewIfNeeded();
  await expect(tp.getByText('Mức dùng điện hoặc nước tăng từ 50% so với lịch sử. Mở thống kê để xem số liệu và các bước kiểm tra.',{exact:true})).not.toBeVisible({timeout:8000});
  await tp.screenshot({path:info.outputPath('tenant-utility-insights-mobile.png'),fullPage:true});await op.screenshot({path:info.outputPath('owner-issued-utility-invoice.png'),fullPage:true});
  expect(await tp.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  const billed=await api(request,tenantToken,'GET',`/api/invoices/${invoice.id}`);expect(billed.total).toBe(invoice.total);expect(billed.paid).toBe(0);
  const before=await api(request,tenantToken,'GET','/api/maintenance-requests');
  await tp.getByRole('link',{name:'Báo sự cố để kiểm tra'}).click();await expect(tp.getByLabel('Mô tả sự cố chi tiết')).toHaveValue(/Nhờ kiểm tra điện nước/);
  const after=await api(request,tenantToken,'GET','/api/maintenance-requests');expect(after.items.length).toBe(before.items.length);
  await tp.getByRole('dialog').getByRole('button',{name:'Đóng',exact:true}).first().click();
  await nav(tp,'/notifications');await expect(tp.locator('article').filter({hasText:'Mức dùng điện hoặc nước tăng từ 50%'})).toHaveCount(1);
  const stored=await api(request,tenantToken,'GET','/api/notifications');expect(stored.items.filter((n:{type:string;source:{id:string}})=>n.type==='UTILITY_USAGE_ALERT'&&n.source.id===invoice.id)).toHaveLength(1);
 }finally{await Promise.allSettled([oc.close(),tc.close()]);}
});
