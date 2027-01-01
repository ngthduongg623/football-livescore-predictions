import { test, expect } from '@playwright/test'
import { randomUUID } from 'node:crypto'

test.use({ trace:'off', video:'off', screenshot:'off', timezoneId:'Asia/Ho_Chi_Minh' })
const schedule='http://localhost:3000/?date=2026-12-28'
const button=(p,name)=>p.getByRole('button',{name,exact:true})
const match=p=>p.locator('[data-favorite="matches-1"]').first()
const team=p=>p.locator('[data-favorite="teams-1"]').first()
const profile='http://localhost:3000/teams/1?seasonId=3'

test('guest cannot read or change either selection',async ({page})=>{
  for (const [url,select] of [[schedule,match],[profile,team]]) {
    await page.goto(url)
    await expect(select(page)).not.toHaveAttribute('aria-pressed','true')
    await select(page).click()
    const guestDialog = page.getByRole('dialog')
    await expect(guestDialog).toBeVisible()
    if (url === schedule) {
      await guestDialog.getByLabel('Email').fill(randomUUID()+'@example.test')
      await guestDialog.getByLabel('Mật khẩu').fill(randomUUID())
      await button(guestDialog,'Đăng nhập').click()
      await expect(guestDialog.getByRole('status')).toContainText('không đúng')
    }
    await button(page,'Hủy').click()
    await expect(select(page)).toBeFocused()
  }
  const csrf=await (await page.request.get('/api/v1/auth/csrf')).json()
  for(const kind of ['teams','matches']) {
    for(const method of ['GET','PUT','DELETE']) {
      const result=await page.request.fetch('/api/v1/favorites'+(method==='GET'?'':'/'+kind+'/1'),
        {method,headers:{Origin:'http://localhost:3000','X-XSRF-TOKEN':csrf.data.token}})
      expect(result.status()).toBe(401)
    }
  }
  await page.goto('/simulations')
  await button(page,'Bắt đầu').click()
  await expect(page.locator('[data-match]').first()).toBeVisible()
  await expect(page.locator('[data-favorite]')).toHaveCount(0)
})

test('persistent mismatch blocks writes until explicit retry',async({page})=>{
  const viewId=randomUUID()
  const meta={mode:'DEMO',confirmedAt:new Date().toISOString()}
  let reads=0, consistent=false
  await page.route('**/auth/session',route=>route.fulfill({json:{data:{
    viewId,email:'fixture@example.test',expiresAt:new Date(Date.now()+600000).toISOString()
  }}}))
  await page.route('**/api/v1/notifications?*',r=>r.fulfill({json:{meta,data:{viewId,items:[],unreadCount:0}}}))
  await page.route('**/api/v1/favorites',route=>route.fulfill({json:{meta,data:{
    viewId,teams:[{id:'1',available:false}],matches:[]
  }}}))
  await page.route('**/favorites/matches?*',route=>{
    reads++
    return route.fulfill({json:{meta,data:{viewId,matches:[],teamIds:consistent?['1']:['2'],matchIds:[]}}})
  })
  await page.goto('/favorites?date=2026-07-02')
  await expect(page.getByText(/Danh sách vừa thay đổi/)).toBeVisible()
  expect(reads).toBe(2)
  await expect(team(page)).toBeDisabled()
  consistent=true
  await button(page,'Thử lại').click()
  await expect(team(page)).toBeEnabled()
  expect(reads).toBe(3)
})

test('two devices, eight changes and context', async ({page, browser, request})=>{
  test.setTimeout(100000)
  const email=randomUUID()+'@example.test', password=randomUUID()
  const token=(await (await request.get('/api/v1/auth/csrf')).json()).data.token
  const post=(path,data)=>request.post('/api/v1/auth/'+path,{data,headers:{Origin:'http://localhost:3000','X-XSRF-TOKEN':token}})
  expect((await post('register',{email})).status()).toBe(202)
  let code
  await expect.poll(async()=>{
    const inbox=await (await request.get('http://127.0.0.1:8025/api/v1/messages')).json()
    const mail=inbox.messages.find(m=>m.To.some(t=>t.Address===email))
    if(!mail)return false
    const body=await (await request.get('http://127.0.0.1:8025/api/v1/message/'+mail.ID)).json()
    code=body.Text.split('#token=')[1]?.trim().split(/\s/)[0]
    return !!code
  },{timeout:25000}).toBe(true)
  expect((await post('verify',{token:code,password})).status()).toBe(204)
  const other=await browser.newPage({timezoneId:'Asia/Ho_Chi_Minh'})
  for(const p of [page,other]){
    await p.goto(schedule)
    await match(p).click()
    const dialog=p.getByRole('dialog')
    await dialog.getByLabel('Email').fill(email)
    await dialog.getByLabel('Mật khẩu').fill(password)
    await button(dialog,'Đăng nhập').click()
    await expect(button(p,'Đăng xuất')).toBeVisible()
    await expect(match(p)).toHaveAttribute('aria-pressed','false')
    await expect(match(p)).toBeFocused()
  }
  for(const [source,target] of [[page,other],[other,page]]) {
    for(const [url,select] of [[profile,team],[schedule,match]]) {
      await source.goto(url)
      for(const saved of [true,false]) {
        await expect(select(source)).toBeEnabled()
        const response = source.waitForResponse(r => r.url().includes('/favorites/') && r.request().method() === (saved ? 'PUT':'DELETE'))
        await select(source).click()
        expect((await response).status()).toBe(204)
        await expect(select(source)).toHaveAttribute('aria-pressed',String(saved))
        await target.goto(url)
        await expect(select(target)).toHaveAttribute('aria-pressed',String(saved))
      }
    }
  }
  await other.goto('http://localhost:3000/favorites?date=2026-07-02')
  await expect(other.getByText('Không có trận yêu thích trong ngày.')).toBeVisible()
  // Change the direct selection after the other device has read its summary.
  await page.goto(schedule)
  for(const next of [true,false]){
    await other.route('**/favorites/matches?date=2026-12-28*',async route=>{
      await match(page).click()
      await expect(match(page)).toHaveAttribute('aria-pressed',String(next))
      await route.continue()
    },{times:1})
    await other.getByLabel('Ngày yêu thích').fill('2026-12-28')
    if(next){
      await expect(other.getByText(/Đã lưu riêng/).first()).toBeVisible()
      await expect(match(other)).toHaveAttribute('aria-pressed','true')
      await expect(other.locator('.profile-row a[href^="/matches/1?"]')).toHaveCount(1)
    }else{
      await expect(other.getByText('Không có trận yêu thích trong ngày.')).toBeVisible()
      await expect(match(other)).toHaveCount(0)
    }
    await other.getByLabel('Ngày yêu thích').fill('2026-07-02')
    await expect(other.getByText('Không có trận yêu thích trong ngày.')).toBeVisible()
  }
  const day='/favorites?date=2026-12-28'
  await page.goto(profile)
  await team(page).click()
  await expect(team(page)).toHaveAttribute('aria-pressed','true')
  await page.goto(schedule)
  await match(page).click()
  await expect(match(page)).toHaveAttribute('aria-pressed','true')
  await other.getByLabel('Ngày yêu thích').fill('2026-12-28')
  await expect(other.locator('[data-match="1"]')).toHaveCount(1)
  await expect(team(other)).toHaveAttribute('aria-pressed','true')
  await expect(match(other)).toHaveAttribute('aria-pressed','true')
  await match(other).click()
  await expect(match(other)).toHaveAttribute('aria-pressed','false')
  await page.goto(day)
  await expect(page.locator('[data-match="1"]')).toHaveCount(1)
  await expect(match(page)).toHaveAttribute('aria-pressed','false')
  await expect(team(page)).toHaveAttribute('aria-pressed','true')
  await team(page).click()
  await expect(page.getByText('Không có trận yêu thích trong ngày.')).toBeVisible()
  await page.goto(schedule)
  await match(page).click()
  await expect(match(page)).toHaveAttribute('aria-pressed','true')
  await button(page,'Yêu thích').click()
  const row=page.locator('[data-match="1"]')
  await row.click()
  await page.getByRole('link',{name:'Trở về yêu thích'}).click()
  await expect(row).toBeFocused()
  await page.getByLabel('Ngày yêu thích').fill('2026-07-02')
  await expect(page.getByText('Không có trận yêu thích trong ngày.')).toBeVisible()
  await page.context().setOffline(true)
  await expect(match(page)).toHaveCount(0)
  await expect(page.getByText(/Mất mạng/).first()).toBeVisible()
  await page.context().setOffline(false)
  await page.reload()
  await expect(match(page)).toHaveAttribute('aria-pressed','true')
  // Lose the response after the server has accepted the change.
  let writes=0
  await page.route('**/api/v1/favorites/matches/1',async route=>{
    writes++
    expect((await route.fetch()).status()).toBe(204)
    await route.abort('connectionreset')
  })
  await match(page).click()
  await expect(page.getByText(/Chưa xác nhận thay đổi/)).toBeVisible()
  await expect(match(page)).toBeDisabled()
  await button(page,'Tải lại yêu thích').click()
  await expect(match(page)).toHaveCount(0)
  expect(writes).toBe(1)
  await page.unroute('**/api/v1/favorites/matches/1')
  await page.goto(profile)
  await team(page).click()
  await expect(team(page)).toHaveAttribute('aria-pressed','true')
  // Only simulate withdrawal in the summary. DELETE still uses the real backend.
  await page.route('**/api/v1/favorites',async route=>{
    const response=await route.fetch()
    const json=await response.json()
    json.data.teams=json.data.teams.map(({id})=>({id,available:false}))
    await route.fulfill({response,json})
  })
  await page.goto('/favorites?date=2026-07-02')
  await expect(page.getByText(/Không còn khả dụng/)).toBeVisible()
  await expect(team(page)).toBeEnabled()
  const removed=page.waitForResponse(r=>r.url().endsWith('/favorites/teams/1') && r.request().method()==='DELETE')
  await team(page).press('Enter')
  expect((await removed).status()).toBe(204)
  await expect(team(page)).toHaveCount(0)
  await other.close()
})

test('provider rollback preserves new saved ids privately and allows removal', async ({ page, browser }) => {
  const other = await browser.newPage()
  const saved = new Set(['41'])
  for (const p of [page, other]) {
    const viewId = randomUUID()
    const mine = p === page ? saved : new Set()
    const meta = { mode: 'REAL', confirmedAt: new Date().toISOString(), stale: false }
    await p.route('**/auth/session', r => r.fulfill({ json: { data: {
      viewId, email: viewId+'@example.test', expiresAt: new Date(Date.now()+600000).toISOString(),
    } } }))
    await p.route('**/api/v1/notifications?*',r=>r.fulfill({json:{meta,data:{viewId,items:[],unreadCount:0}}}))
    await p.route('**/api/v1/favorites', r => r.fulfill({ json: { meta, data: {
      viewId, teams: [], matches: [...mine].map(id => ({ id, available:false })),
    } } }))
    await p.route('**/favorites/matches?*', r => r.fulfill({ json: { meta, data: {
      viewId, matches: [], teamIds: [], matchIds: [...mine],
    } } }))
    await p.route('**/favorites/matches/41', r => {
      expect(r.request().method()).toBe('DELETE')
      mine.delete('41')
      return r.fulfill({ status:204 })
    })
    await p.goto('http://localhost:3000/favorites?date=2026-12-06')
    await expect(button(p,'Đăng xuất')).toBeVisible()
  }
  await expect(other.getByText(/Không còn khả dụng/)).toHaveCount(0)
  await expect(page.getByText(/Không còn khả dụng.*41/)).toBeVisible()
  await page.locator('[data-favorite="matches-41"]').click()
  await expect(page.getByText(/Không còn khả dụng/)).toHaveCount(0)
  expect(saved.size).toBe(0)
  await other.close()
})
