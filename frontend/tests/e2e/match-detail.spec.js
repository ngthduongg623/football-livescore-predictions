import { test, expect } from '@playwright/test'

test.use({ timezoneId: 'Asia/Ho_Chi_Minh', viewport: { width: 390, height: 440 } })

for (const action of ['link', 'back', 'removed']) {
  test('match detail and return via ' + action, async ({ page }) => {
    await page.goto('/?date=2026-12-28')
    const filter = page.getByLabel('Lọc giải đấu')
    await filter.selectOption({ label: 'Giải mẫu Bắc' })
    const matches = page.locator('[data-match]')
    await expect(matches).toHaveCount(3)
    const row = matches.first()
    const id = await row.getAttribute('data-match')
    await row.evaluate((el) => scrollBy(0, el.getBoundingClientRect().top - 115))
    const top = await row.evaluate((el) => el.getBoundingClientRect().top)
    await row.click()
    await expect(page).toHaveURL(new RegExp('/matches/' + id))
    await expect(page.getByText('Luân lưu 4–3')).toBeVisible()
    await expect(page.locator('[data-minute]')).toHaveCount(0)
    await expect(page.locator('.event')).toHaveCount(5)
    await expect(page.locator('.event').first()).toContainText('45+2′')
    await expect(page.locator('.event').nth(1)).toContainText('Thay người')
    await expect(page.locator('.event').nth(3)).toContainText('Bàn bị hủy')
    const table = page.getByRole('table')
    await expect(table.locator('thead th')).toHaveText(['Hà Nội', 'Chỉ số', 'Hải Phòng'])
    await expect(table.getByRole('row').filter({ hasText: 'Sút trúng đích' }).locator('td')).toHaveText([
      '6',
      '3',
    ])
    await expect(table.getByRole('row').filter({ hasText: 'Thẻ đỏ' }).locator('td')).toHaveText([
      '0',
      '0',
    ])
    await expect(table.getByRole('row').filter({ hasText: 'Kiểm soát bóng' }).locator('td')).toHaveText([
      'Chưa có dữ liệu',
      'Chưa có dữ liệu',
    ])
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
    if (action === 'removed')
      await page.route('**/matches?*', async (route) => {
        const response = await route.fetch()
        const data = await response.json()
        data.data = data.data.filter((m) => m.id !== id)
        await route.fulfill({ response, json: data })
      })
    if (action === 'back') await page.goBack()
    else await page.getByRole('link', { name: 'Trở về lịch' }).click()
    await expect(matches).toHaveCount(action === 'removed' ? 2 : 3)
    await expect(filter.locator('option:checked')).toHaveText('Giải mẫu Bắc')
    await expect(page.getByLabel('Ngày thi đấu', { exact: true })).toHaveValue('2026-12-28')
    if (action === 'removed') await expect.poll(() => page.evaluate(() => scrollY)).toBe(0)
    else
      await expect.poll(() => row.evaluate((el) => el.getBoundingClientRect().top)).toBeCloseTo(top, 0)
  })
}

test('simulation exposes the same statistics table', async ({ page }) => {
  await page.clock.install({ time: new Date('2026-12-28T10:00:00Z') })
  await page.clock.pauseAt(new Date('2026-12-28T10:00:01Z'))
  await page.goto('/simulations')
  await page.getByRole('button', { name: 'Bắt đầu' }).click()
  await page.locator('[data-match="sim-1"]').click()
  await expect(page.getByRole('table')).toBeVisible()
  await expect(page.locator('[data-match]')).toContainText('Mô phỏng')
  const target = page.getByRole('row').filter({ hasText: 'Sút trúng đích' }).locator('td')
  await page.clock.fastForward(70000)
  await expect(target).toHaveText(['1', '0'])
  await expect(page.locator('.event')).toContainText('Bàn bị hủy')
  await page.clock.fastForward(130000)
  await expect(target).toHaveText(['6', '3'])
  await page.getByRole('button', { name: 'Chạy lại' }).click()
  await expect(target).toHaveText(['0', '0'])
})

test('Highlightly keeps source order within added time and leaves unverified totals blank', async ({ page }) => {
  await page.route(/\/api\/v1\/matches\/\d+$/, async (route) => {
    const response = await route.fetch()
    const json = await response.json()
    json.meta.mode = 'REAL'
    const { events, stats } = json.data
    events[0].kind = 'YELLOW_CARD'
    Object.assign(events[1], { minute: 45, addedMinute: 2 })
    stats.home.shots = null
    stats.away.shots = 0
    stats.away.shotsOnTarget = 0
    await route.fulfill({ response, json })
  })
  await page.goto('/?date=2026-12-28')
  await page.getByLabel('Lọc giải đấu').selectOption({ label: 'Giải mẫu Bắc' })
  await expect(page.locator('[data-match]')).toHaveCount(3)
  await page.locator('[data-match]').first().click()
  const events = page.locator('.event')
  await expect(events.nth(0)).toContainText(/45\+2′.*Thẻ vàng/)
  await expect(events.nth(1)).toContainText(/45\+2′.*Thay người/)
  await expect(events.nth(3)).toContainText('Bàn bị hủy')
  await expect(page.getByText('Luân lưu 4–3')).toBeVisible()
  await expect(page.getByRole('row').filter({ hasText: 'Tổng số cú sút' }).locator('td'))
    .toHaveText(['Chưa có dữ liệu', '0'])
  await page.getByRole('link', { name: 'Trở về lịch' }).click()
  await expect(page.getByLabel('Lọc giải đấu').locator('option:checked')).toHaveText('Giải mẫu Bắc')
})
