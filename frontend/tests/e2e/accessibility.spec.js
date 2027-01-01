import { test, expect } from '@playwright/test'

test.use({ viewport: { width: 320, height: 700 }, timezoneId: 'Asia/Ho_Chi_Minh' })

test('keyboard invitation keeps scroll and public data on session error', async ({page})=>{
  await page.route('**/api/v1/auth/session',r=>r.fulfill({status:503,json:{error:{code:'UNAVAILABLE'}}}))
  await page.goto('/?date=2026-12-28')
  const row=page.locator('[data-match="1"]')
  const trigger=page.locator('[data-favorite="matches-1"]')
  await expect(row).toBeVisible()
  await expect(page.getByText('Không thể xác nhận phiên.')).toBeVisible()
  await trigger.focus()
  const y=await page.evaluate(()=>window.scrollY)
  await trigger.press('Enter')
  const dialog=page.getByRole('dialog')
  await dialog.getByLabel('Email').fill('keyboard@example.test')
  await dialog.getByLabel('Mật khẩu').fill('invalid')
  await page.route('**/api/v1/auth/login',r=>r.fulfill({status:401,json:{error:{message:'Sai thông tin'}}}),{times:1})
  await dialog.getByLabel('Mật khẩu').press('Enter')
  await expect(dialog.getByRole('status')).toHaveText('Sai thông tin')
  await page.route('**/api/v1/auth/login',r=>r.fulfill({json:{data:{viewId:'keyboard',email:'keyboard@example.test',
    expiresAt:new Date(Date.now()+60000).toISOString()}}}))
  await page.route('**/api/v1/favorites',r=>r.fulfill({json:{data:{viewId:'keyboard',teams:[],matches:[]}}}))
  await page.route('**/api/v1/notifications?*',r=>r.fulfill({json:{data:{viewId:'keyboard',items:[],unreadCount:0}}}))
  await dialog.getByLabel('Mật khẩu').press('Enter')
  await expect(trigger).toBeFocused()
  await expect.poll(()=>page.evaluate(()=>window.scrollY)).toEqual(y)
  await expect(trigger).toHaveAttribute('aria-pressed','false')
  await row.press('Enter')
  await expect(page.getByRole('heading',{name:'Diễn biến'})).toBeVisible()
})

async function fits(page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(320)
}

test('keyboard skip, retry, filter, detail and return', async ({ page }) => {
  await page.route('**/matches?*', (route) => route.abort(), { times: 1 })
  await page.goto('/?date=2026-12-28')
  const retry = page.getByRole('button', { name: 'Thử lại' })
  await expect(retry).toBeVisible()
  await page.keyboard.press('Tab')
  await expect(page.getByRole('link', { name: 'Đến nội dung chính' })).toBeFocused()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('main')).toBeFocused()
  await retry.press('Enter')
  const row = page.locator('a[data-match]').first()
  await expect(row).toBeVisible()
  await fits(page)
  await page.getByLabel('Lọc giải đấu').press('ArrowDown')
  await expect(page.locator('a[data-match]')).toHaveCount(3)
  await row.press('Enter')
  await expect(page.getByRole('heading', { name: 'Diễn biến' })).toBeVisible()
  await fits(page)
  await page.getByRole('link', { name: 'Trở về lịch' }).press('Enter')
  await expect(row).toBeFocused()
})

test('live score names both teams and does not steal focus', async ({ page }) => {
  await page.clock.install({ time: new Date('2026-12-28T10:00:00Z') })
  await page.clock.pauseAt(new Date('2026-12-28T10:00:01Z'))
  await page.goto('/simulations')
  await page.getByRole('button', { name: 'Bắt đầu', exact: true }).press('Enter')
  const row = page.locator('[data-match="sim-1"]')
  await row.focus()
  const teams = await row.locator('.team').allInnerTexts()
  await page.clock.fastForward(60000)
  await expect(row.locator('[data-score]')).toHaveText('1–0')
  const live = row.locator('[aria-live="polite"][aria-atomic="true"]')
  for (const team of teams) await expect(live).toContainText(team.split('\n')[0])
  await expect(row).toBeFocused()
  await fits(page)
  await page.clock.fastForward(10000)
  await expect(live).toContainText('0–0')
  await expect(row).toBeFocused()
})

test('keyboard standings, team, search and transfer on a narrow phone', async ({ page }) => {
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).press('Enter')
  await page.getByRole('region', { name: 'Bảng xếp hạng' }).press('End')
  await fits(page)
  await page.getByRole('table').getByRole('link', { name: 'Hà Nội', exact: true }).press('Enter')
  await expect(page.getByRole('heading', { name: 'Phong độ' })).toBeVisible()
  await fits(page)
  await page.getByRole('link', { name: 'Tìm kiếm' }).press('Enter')
  const query = page.getByRole('searchbox')
  await query.fill('Minh Quân')
  await query.press('Enter')
  await page.locator('a.profile-row').filter({ hasText: 'Hà Nội' }).press('Enter')
  const team = page.getByLabel('Đội bóng')
  const first = await team.locator('option').first().textContent()
  await team.press(first === 'Hải Phòng' ? 'ArrowUp' : 'ArrowDown')
  await expect(page.getByTestId('goals')).toHaveText('2')
  await expect(team).toBeFocused()
  await fits(page)
})

test('Cài đặt bằng bàn phím ở hai kích thước',async({page})=>{
  await page.goto('/settings')
  await page.getByRole('radio',{name:'Sáng'}).press('ArrowRight')
  await expect(page.getByRole('radio',{name:'Tối'})).toBeChecked()
  for(const width of [320,1280]){
    await page.setViewportSize({width,height:800})
    for(const mode of ['Sáng','Tối']){
      await page.getByRole('radio',{name:mode}).check()
      expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)
      const ratios=await page.evaluate(()=>{
        const lum=color=>color.match(/\d+/g).slice(0,3).map(n=>n/255).map(v=>v<=0.04045?v/12.92:((v+.055)/1.055)**2.4)
          .reduce((sum,v,i)=>sum+v*[.2126,.7152,.0722][i],0)
        return [...document.querySelectorAll('main p,main h2,main label')].map(el=>{
          let parent=el
          while(parent.parentElement && getComputedStyle(parent).backgroundColor==='rgba(0, 0, 0, 0)')parent=parent.parentElement
          const a=lum(getComputedStyle(el).color),b=lum(getComputedStyle(parent).backgroundColor)
          return (Math.max(a,b)+.05)/(Math.min(a,b)+.05)
        })
      })
      expect(Math.min(...ratios)).toBeGreaterThanOrEqual(4.5)
    }
  }
})
