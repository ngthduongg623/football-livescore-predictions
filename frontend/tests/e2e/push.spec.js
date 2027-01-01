import { test,expect } from '@playwright/test'

test('thiết bị không hỗ trợ',async({page})=>{
  await page.addInitScript(()=>Object.defineProperty(window,'PushManager',{value:undefined}))
  await page.goto('/settings')
  await expect(page.getByText(/không hỗ trợ/i)).toBeVisible()
})

test('khách chọn giờ, chỉ hỏi quyền khi bật, lỗi đăng ký không bật giả',async({page})=>{
  await page.addInitScript(()=>{
    window.requests=0
    Object.defineProperty(window,'Notification',{value:{permission:'default',requestPermission:async()=>{window.requests++;return 'denied'}}})
    Object.defineProperty(window,'PushManager',{value:class {}})
  })
  await page.route('**/api/v1/push/**',r=>r.fulfill({json:{data:{supported:true,enabled:false,generation:0}}}))
  await page.goto('/settings')
  const time=page.getByLabel(/Giờ nhận/)
  await expect(time).toHaveValue('07:00')
  await time.fill('08:15')
  expect(await page.evaluate(()=>window.requests)).toBe(0)
  await page.getByRole('button',{name:'Bật thông báo đẩy'}).click()
  await expect(page.getByText(/đã chặn/i)).toBeVisible()
  expect(await page.evaluate(()=>window.requests)).toBe(1)
})

test('ghi giờ, hủy lượt đang chờ và giữ trạng thái khi máy chủ từ chối',async({page})=>{
  let device={generation:0,enabled:false},fail=true
  await page.addInitScript(()=>{
    Object.defineProperty(window,'Notification',{value:{permission:'granted',requestPermission:async()=> 'granted'}})
    const sub={toJSON:()=>({endpoint:'https://fcm.googleapis.com/sample'}),unsubscribe:async()=>true}
    const reg={pushManager:{getSubscription:async()=>sub}}
    Object.defineProperty(navigator,'serviceWorker',{value:{ready:Promise.resolve(reg),register:async()=>reg,getRegistration:async()=>reg}})
  })
  await page.route('**/api/v1/auth/csrf',r=>r.fulfill({json:{data:{token:'test'}}}))
  await page.route('**/api/v1/push/config',r=>r.fulfill({json:{data:{supported:true}}}))
  await page.route('**/api/v1/push/device',r=>{
    if(r.request().method()==='PUT'){
      if(fail){fail=false;return r.fulfill({status:503,json:{error:{message:'Không lưu được'}}})}
      const change=r.request().postDataJSON()
      device={...device,pending:change.enabled,guestTime:change.guestTime,generation:device.generation+1}
    }
    return r.fulfill({json:{data:device}})
  })
  await page.goto('/settings')
  const turnOn=page.getByRole('button',{name:'Bật thông báo đẩy'})
  await page.getByLabel(/Giờ nhận/).fill('08:15')
  await turnOn.click()
  await expect(page.getByText(/Không lưu được/)).toBeVisible()
  await expect(page.getByLabel(/Giờ nhận/)).toHaveValue('07:00')
  await page.getByLabel(/Giờ nhận/).fill('08:15')
  await turnOn.click()
  await expect(page.getByText(/chờ xác nhận/)).toBeVisible()
  await page.getByRole('button',{name:'Tắt thông báo đẩy'}).click()
  await expect(turnOn).toBeVisible()
  await page.reload()
  await expect(page.getByLabel(/Giờ nhận/)).toHaveValue('08:15')
})

test('worker nhận mã sau khi đóng tab, khử trùng và từ chối lượt sai phiên',async({context,page})=>{
  await context.grantPermissions(['notifications'])
  await page.goto('/settings')
  await page.evaluate(async()=>{await navigator.serviceWorker.register('/sw.js');await navigator.serviceWorker.ready})
  const worker=context.serviceWorkers()[0]
  await page.close()
  const result=await worker.evaluate(async()=>{
    let count=0,revoked=false
    self.registration.showNotification=async()=>{count++}
    self.fetch=async()=>revoked?new Response(null,{status:404}):Response.json({data:{
      tag:'12345678-1234-1234-1234-123456789abc',title:'M',personal:true,expiresAt:new Date(Date.now()+60000).toISOString(),
    }})
    const id='12345678-1234-1234-1234-123456789abc'
    await Promise.all([receive({id}),receive({id})])
    revoked=true
    let denied=false
    try{await receive({id})}catch{denied=true}
    return {count,denied}
  })
  expect(result).toEqual({count:1,denied:true})
})
