import { test, expect } from '@playwright/test'
import { randomUUID } from 'node:crypto'

test.use({ trace:'off', video:'off', screenshot:'off', timezoneId:'Asia/Ho_Chi_Minh' })
const origin='http://localhost:3000'
const favorites=origin+'/favorites?date=2026-12-28'
const schedule=origin+'/?date=2026-12-28'
const team=origin+'/teams/1?seasonId=3'
const match=origin+'/matches/1'
const button=(p,name)=>p.getByRole('button',{name,exact:true})
const mark=(p,key)=>p.locator('[data-favorite="'+key+'"]').first()
const saved=p=>p.locator('[data-favorite][aria-pressed=true]')
async function post(request,path,data) {
  const token=(await (await request.get(origin+'/api/v1/auth/csrf')).json()).data.token
  return (await request.post(origin+'/api/v1/auth/'+path,{data,headers:{Origin:origin,'X-XSRF-TOKEN':token}})).status()
}
async function link(request,email,path) {
  let token
  await expect.poll(async()=>{
    const url='http://127.0.0.1:8025/api/v1/'
    const inbox=await (await request.get(url+'messages')).json()
    for(const m of inbox.messages.filter(m=>m.To.some(t=>t.Address===email))) {
      const body=await (await request.get(url+'message/'+m.ID)).json()
      token=body.Text.split('/auth/'+path+'#token=')[1]?.trim().split(/\s/)[0]
      if(token)return true
    }
    return false
  },{timeout:25000}).toBe(true)
  return token
}
async function account(request) {
  const email=randomUUID()+'@example.test', password=randomUUID()
  expect(await post(request,'register',{email})).toBe(202)
  const ready=Date.now()+61000
  expect(await post(request,'verify',{token:await link(request,email,'verify'),password})).toBe(204)
  return {email,password,ready}
}
async function login(p,user) {
  await button(p,'Đăng nhập').click()
  const form=p.getByRole('dialog')
  await form.getByLabel('Email').fill(user.email)
  await form.getByLabel('Mật khẩu').fill(user.password)
  await button(form,'Đăng nhập').click()
  await expect(button(p,'Đăng xuất')).toBeVisible()
}
async function logout(p) {
  await button(p,'Đăng xuất').click()
  await expect(button(p,'Đăng nhập')).toBeEnabled()
  await expect(saved(p)).toHaveCount(0)
}
test('HTML headers prevent framing of account actions', async({request})=>{
  for(const url of [schedule,team,match,favorites,origin+'/auth/verify',origin+'/auth/reset']){
    const response=await request.get(url)
    expect(response.ok()).toBe(true)
    expect(response.headers()['content-security-policy']).toContain("frame-ancestors 'none'")
  }
})

test('delayed logout stays private on tab return',async({page,request})=>{
  await page.goto(schedule)
  await login(page,await account(request))
  let release
  const wait=new Promise(resolve=>{release=resolve})
  await page.route('**/auth/logout',async route=>{await wait; await route.continue()})
  const pending=page.waitForRequest('**/auth/logout')
  await button(page,'Đăng xuất').click()
  await pending
  await page.evaluate(()=>{
    window.dispatchEvent(new Event('pagehide'))
    window.dispatchEvent(new Event('pageshow'))
  })
  await expect(button(page,'Đăng nhập')).toBeDisabled()
  release()
  await expect(button(page,'Đăng nhập')).toBeEnabled()
  expect((await page.request.get(origin+'/api/v1/auth/session')).status()).toBe(401)
})

test('offline while awaiting PUT and DELETE requires reconciliation',async({page,request})=>{
  await page.goto(schedule)
  await login(page,await account(request))
  for(const savedAfter of [true,false]){
    let writes=0
    const path='**/favorites/matches/1'
    await page.route(path,async route=>{
      writes++
      expect((await route.fetch()).status()).toBe(204)
      await page.context().setOffline(true)
      await route.abort()
    })
    await mark(page,'matches-1').click()
    await expect(page.getByText(/Mất mạng/).first()).toBeVisible()
    await page.context().setOffline(false)
    await expect(page.getByText(/Chưa xác nhận thay đổi/)).toBeVisible()
    await button(page,'Tải lại yêu thích').click()
    await expect(mark(page,'matches-1')).toHaveAttribute('aria-pressed',String(savedAfter))
    expect(writes).toBe(1)
    await page.unroute(path)
  }
})

test('late logout response cannot clear the next account in another tab',async({page,context,request})=>{
  test.setTimeout(80000)
  const a=await account(request), b=await account(request)
  await page.goto(schedule)
  await login(page,a)
  let release, revoked
  const gate=new Promise(resolve=>{release=resolve})
  const serverDone=new Promise(resolve=>{revoked=resolve})
  await page.route('**/auth/logout',async route=>{
    // A separate HTTP context keeps the logout Set-Cookie off the browser until release.
    const outgoing=route.request()
    const response=await request.post(outgoing.url(),{headers:await outgoing.allHeaders()})
    revoked(response.status())
    await gate
    await route.fulfill({response})
  })
  await button(page,'Đăng xuất').click()
  expect(await serverDone).toBe(204)
  const second=await context.newPage()
  try {
    expect((await second.request.get(origin+'/api/v1/favorites')).status()).toBe(401)
    await second.goto(schedule)
    await login(second,b)
    await mark(second,'matches-1').click()
    await expect(mark(second,'matches-1')).toHaveAttribute('aria-pressed','true')
  } finally { release() }
  await expect(page.getByText(b.email,{exact:true})).toBeVisible()
  await second.reload()
  await expect(mark(second,'matches-1')).toHaveAttribute('aria-pressed','true')
  await logout(second)
  const hasJwt=(await context.cookies(origin+'/api/v1')).some(c=>/^football_demo_[a-f0-9-]{36}$/.test(c.name))
  expect(hasJwt).toBe(false)
  expect((await second.request.get(origin+'/api/v1/favorites')).status()).toBe(401)
})

async function seed(p) {
  await p.goto(team)
  await mark(p,'teams-1').click()
  await expect(mark(p,'teams-1')).toHaveAttribute('aria-pressed','true')
  await p.goto(schedule)
  await mark(p,'matches-1').click()
  await expect(mark(p,'matches-1')).toHaveAttribute('aria-pressed','true')
}

test('ten account changes, history, stale tab and unowned choices',async({page,request,context})=>{
  test.setTimeout(180000)
  const a=await account(request), b=await account(request)
  await page.addInitScript(()=>localStorage.setItem('favorites',JSON.stringify({teams:['1'],matches:['1']})))
  await page.goto(favorites)
  await login(page,a)
  await expect(page.getByText('Chưa lưu mục nào.')).toHaveCount(3)
  await seed(page)
  await page.goto(favorites)
  const old=await context.newPage()
  await old.goto('/settings')
  await expect(old.getByRole('switch')).toHaveCount(10)
  await old.getByRole('switch').first().click()
  await expect(old.getByRole('switch').first()).not.toBeChecked()
  await old.goto(team)
  await expect(mark(old,'teams-1')).toHaveAttribute('aria-pressed','true')
  for(let i=0;i<10;i++) {
    await expect(mark(page,'teams-1')).toHaveAttribute('aria-pressed','true')
    await expect(mark(page,'matches-1')).toHaveAttribute('aria-pressed','true')
    await logout(page)
    await expect(saved(old)).toHaveCount(0)
    await expect(old.locator('.noticeBell')).toHaveCount(0)
    if(i===0) {
      await page.goBack()
      await expect(button(page,'Đăng nhập')).toBeVisible()
      await expect(saved(page)).toHaveCount(0)
      await page.goto(favorites)
    }
    await login(page,b)
    await expect(page.getByText('Chưa lưu mục nào.')).toHaveCount(3)
    await expect(mark(old,'teams-1')).toHaveAttribute('aria-pressed','false')
    await expect(old.locator('.noticeBell')).toHaveAccessibleName('Thông báo, 0 chưa đọc')
    await page.goto(schedule)
    await mark(page,'matches-1').click()
    await expect(mark(page,'matches-1')).toHaveAttribute('aria-pressed','true')
    await mark(page,'matches-1').click()
    await expect(mark(page,'matches-1')).toHaveAttribute('aria-pressed','false')
    await logout(page)
    await page.goto(favorites)
    await login(page,a)
    await expect(mark(old,'teams-1')).toHaveAttribute('aria-pressed','true')
  }
  await expect(mark(page,'matches-1')).toHaveAttribute('aria-pressed','true')
  await old.goto('/settings')
  await expect(old.getByRole('switch')).toHaveCount(10)
  await expect(old.getByRole('switch').first()).not.toBeChecked()
})

test('remote reset masks all four pages within 30 seconds even on stalled verification',async({page,browser,request})=>{
  test.setTimeout(165000)
  const a=await account(request)
  await page.goto(schedule)
  await login(page,a)
  await seed(page)
  const second=await browser.newContext({timezoneId:'Asia/Ho_Chi_Minh'})
  const remote=await second.newPage()
  await remote.goto(schedule)
  await login(remote,a)
  await logout(remote)
  expect((await page.request.get(origin+'/api/v1/favorites')).status()).toBe(200)
  await login(remote,a)
  await page.waitForTimeout(Math.max(0,a.ready-Date.now()))
  expect(await post(request,'forgot-password',{email:a.email})).toBe(202)
  const token=await link(request,a.email,'reset')
  const pages=[page,remote,await second.newPage(),await second.newPage()]
  const urls=[schedule,team,match,favorites]
  await Promise.all(pages.map(async(p,i)=>{
    await p.goto(urls[i])
    await expect(saved(p).first()).toBeVisible()
  }))
  await expect(pages[3].locator('main .profile-row a').first()).toBeVisible()
  await expect(pages[3].locator('main [data-match]').first()).toBeVisible()
  let release, stalled=false
  const hold=new Promise(resolve=>{release=resolve})
  await pages[3].route('**/api/v1/notifications**',async route=>{
    await hold
    await route.abort().catch(()=>{})
  })
  await pages[3].route('**/api/v1/auth/session',async route=>{
    stalled=true
    await hold
    await route.abort().catch(()=>{})
  })
  const data={token,newPassword:randomUUID()}
  await Promise.all(pages.map(p=>p.evaluate(()=>{
    window.hiddenAt=0
    const observer=new MutationObserver(()=>{
      if(!document.querySelector('.noticeBell') && !document.querySelector('[data-favorite][aria-pressed=true]') &&
         !document.querySelector('.accountActions span') &&
         (location.pathname!=='/favorites' ||
           !document.querySelector('main .profile-row,main [data-match],main a[href^="/matches/"],main a[href^="/teams/"],main .panel [data-favorite]'))) {
        window.hiddenAt=Date.now()
        observer.disconnect()
      }
    })
    observer.observe(document.body,{subtree:true,attributes:true,childList:true})
  })))
  // Conservative upper bound includes CSRF, reset processing and network latency.
  const start=Date.now()
  expect(await post(request,'reset-password',data)).toBe(204)
  try {
    for(const p of [page,remote]) expect((await p.request.get(origin+'/api/v1/favorites')).status()).toBe(401)
    const elapsed=await Promise.all(pages.map(async p=>{
      await p.waitForFunction(()=>window.hiddenAt>0,null,{timeout:32000})
      return await p.evaluate(()=>window.hiddenAt)-start
    }))
    console.log('SC-003 schedule/team/detail/favorites ms',elapsed)
    expect(stalled).toBe(true)
    expect(elapsed.every(ms=>ms>=0 && ms<=30000)).toBe(true)
  } finally {release()}
  expect(await post(request,'reset-password',data)).toBe(400)
  expect(await post(request,'login',{email:a.email,password:a.password})).toBe(401)
  await page.goto(favorites)
  await login(page,{...a,password:data.newPassword})
  await expect(mark(page,'teams-1')).toHaveAttribute('aria-pressed','true')
  await expect(mark(page,'matches-1')).toHaveAttribute('aria-pressed','true')
  await second.close()
})
