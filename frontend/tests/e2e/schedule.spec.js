import { test, expect } from '@playwright/test'
test.use({ timezoneId: 'Asia/Ho_Chi_Minh', viewport: { width: 390, height: 840 } })
test('schedule, filter and recover outside the two seasons', async ({ page }) => {
  await page.goto('/?date=2026-12-28')
  await expect(page.getByText('Dữ liệu mẫu', { exact: true }).first()).toBeVisible()
  await expect(page.locator('[data-match]')).toHaveCount(5)
  await expect(page.getByText('Luân lưu 4–3')).toBeVisible()
  await expect(page.getByText('23:50')).toBeVisible()
  await expect(page.locator('[data-minute]')).toHaveCount(0)
  await page.getByLabel('Lọc giải đấu').selectOption({ label: 'Giải mẫu Bắc' })
  await expect(page.locator('[data-match]')).toHaveCount(3)
  const date = page.getByLabel('Ngày thi đấu', { exact: true })
  await date.fill('2024-01-01')
  await expect(page.getByText('Ngày nằm ngoài phạm vi dữ liệu')).toBeVisible()
  await expect(page.getByText(/2025-08-01.*2027-05-31/)).toBeVisible()
  await date.fill('2026-07-02')
  await expect(page.getByText('Không có trận phù hợp')).toBeVisible()
  await expect(page.getByLabel('Lọc giải đấu').locator('option:checked')).toHaveText('Giải mẫu Bắc')
  await page.getByRole('button', { name: 'Xóa lọc' }).click()
  await expect(page).not.toHaveURL(/leagueId/)
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
})

test('retry a failed publication and navigate to the previous season', async ({ page }) => {
  await page.route(
    '**/matches?*',
    (route) =>
      route.fulfill({
        status: 503,
        json: {
          error: { code: 'DATA_UNAVAILABLE', retryable: true, message: 'Dữ liệu chưa sẵn sàng' },
        },
      }),
    { times: 1 },
  )
  await page.goto('/?date=2025-10-21')
  await expect(page.getByRole('main').getByRole('alert')).toContainText('Dữ liệu chưa sẵn sàng')
  await expect(page.getByText('Không có trận phù hợp')).toHaveCount(0)
  await page.getByRole('button', { name: 'Thử lại' }).click()
  await expect(page.locator('[data-score]')).toHaveText('0–0')
})

test('Highlightly keeps known fixtures while another league awaits confirmation', async ({ page }) => {
  const meta = { mode: 'REAL', confirmedAt: '2026-12-30T00:00:00Z', stale: false }
  const leagues = [{ id: '1', name: 'Premier League' }, { id: '2', name: 'Ligue 1' }]
  const match = {
    id: '3', league: leagues[0], seasonId: '4', stageId: '5', round: 'Regular Season - 14',
    home: { id: '6', name: 'Tottenham' }, away: { id: '7', name: 'Arsenal' },
    kickoffAt: '2026-12-06T16:30:00Z', status: 'FINISHED', score: { home: 1, away: 1 },
  }
  let confirmed = false
  await page.setViewportSize({ width: 390, height: 320 })
  await page.route('**/api/v1/leagues', route => route.fulfill({ json: { data: leagues, meta } }))
  await page.route('**/api/v1/matches?*', route => {
    const query = new URL(route.request().url()).searchParams
    expect(query.get('date')).toBe('2026-12-06')
    expect(query.get('tz')).toMatch(/^Asia\/(Ho_Chi_Minh|Saigon)$/)
    return route.fulfill({ json: {
      data: query.get('leagueId') === '2' ? [] : [match],
      meta: confirmed ? meta : { ...meta, unconfirmedLeagueIds: ['2'] },
    } })
  })
  await page.goto('/?date=2026-12-06')
  await expect(page.locator('[data-score]')).toHaveText('1–1')
  const warning = page.getByRole('status').filter({ hasText: 'Lịch chưa được xác nhận' })
  await expect(warning).toContainText('Ligue 1')
  await expect(warning).not.toContainText('Premier League')
  await page.getByLabel('Lọc giải đấu').selectOption('2')
  await expect(page.locator('[data-match]')).toHaveCount(0)
  await expect(warning).toBeVisible()
  await expect(page.getByText('Không có trận phù hợp')).toHaveCount(0)
  await expect(page.getByRole('link', { name: 'Mở mô phỏng' })).toBeVisible()
  const retry = warning.getByRole('button', { name: 'Thử lại' })
  await retry.evaluate((button) => button.scrollIntoView({ block: 'center' }))
  const before = await page.evaluate(() => scrollY)
  expect(before).toBeGreaterThan(0)
  const refreshed = page.waitForResponse(/matches\?.*leagueId=2/)
  await retry.click()
  await (await refreshed).finished()
  await expect(retry).toBeEnabled()
  await expect.poll(() => page.evaluate(() => scrollY)).toBeCloseTo(before, 0)
  confirmed = true
  await warning.getByRole('button', { name: 'Thử lại' }).click()
  await expect(page.getByText('Không có trận phù hợp')).toBeVisible()
  await expect(warning).toHaveCount(0)
  await expect(page).toHaveURL(/date=2026-12-06&leagueId=2/)
})
