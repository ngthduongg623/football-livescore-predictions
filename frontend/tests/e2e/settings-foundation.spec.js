import { test, expect } from '@playwright/test'

for (const member of [false, true]) {
  test('Cài đặt trên màn hình nhỏ ' + (member ? 'khi đăng nhập' : 'cho khách'), async ({ page }) => {
    await page.setViewportSize({ width: 320, height: 700 })
    const viewId = 'test-account'
    await page.route('**/api/v1/auth/session', route => route.fulfill(member
      ? { json: { data: { viewId, email: 'a@example.test', expiresAt: new Date(Date.now() + 60000).toISOString() } } }
      : { status: 401, json: { error: { code: 'SESSION_REQUIRED' } } }))
    await page.route('**/api/v1/health', route => route.fulfill({ json: { mode: 'DEMO' } }))
    await page.route('**/api/v1/favorites', route => route.fulfill({ json: { data: { viewId, teams: [], matches: [] } } }))
    const items = Array.from({length:10}, (_,i) => ({
      kind:'event'+i, label:'Sự kiện '+i, enabled:true, version:0, coverage:'SAMPLE',
    }))
    await page.route('**/api/v1/notifications?*', r => r.fulfill({json:{data:{viewId,items:[],unreadCount:25}}}))
    await page.route('**/api/v1/notifications/preferences', r => r.fulfill({json:{data:{viewId,items}}}))
    await page.goto('/settings')
    await expect(page.getByRole('link', { name: 'Cài đặt' })).toHaveAttribute('aria-current', 'page')
    await expect(page.getByRole('heading', { name: 'Giao diện' })).toBeVisible()
    await expect(page.getByRole('heading', { name: 'Thông báo đẩy' })).toBeVisible()
    await expect(page.getByRole('button', { name: member ? 'Đăng xuất' : 'Đăng nhập' })).toBeVisible()
    await expect(page.getByRole('heading', { name: 'Sự kiện yêu thích' })).toHaveCount(member ? 1 : 0)
    await expect(page.getByRole('switch')).toHaveCount(member ? 10 : 0)
    await expect(page.locator('.noticeBell b')).toHaveCount(member ? 1 : 0)
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(320)
  })
}
