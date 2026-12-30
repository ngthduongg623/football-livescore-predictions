import { test, expect } from '@playwright/test'

test.use({ timezoneId: 'Asia/Ho_Chi_Minh', viewport: { width: 390, height: 820 } })

test('official ties, deduction and switching scope', async ({ page }) => {
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).click()
  const rows = page.locator('tbody tr')
  await expect(rows).toHaveCount(4)
  await expect(page.getByText('Dữ liệu mẫu', { exact: true })).toHaveCount(1)
  await expect(page.getByText(/Xác nhận lúc/)).toBeVisible()
  await expect(rows.first()).toContainText('Hà Nội')
  await expect(rows.nth(1)).toContainText('Hải Phòng')
  await expect(rows.locator('td:last-child')).toHaveText(['10', '10', '6', '1'])
  await expect(page.getByText(/Công bố lúc/)).toBeVisible()
  await expect(page).toHaveURL(/seasonId=\d+&stageId=\d+/)
  await page.getByLabel('Bảng đấu').selectOption({ label: 'Bảng B' })
  await expect(rows.first()).toContainText('Nam Định')
  const old = page.url()
  await page.getByLabel('Mùa giải').selectOption({ label: '2025/2026' })
  await expect(rows.first()).toContainText('Hải Phòng')
  await expect(rows.first().locator('td:last-child')).toHaveText('13')
  expect(page.url()).not.toBe(old)
  await page.reload()
  await expect(rows.first()).toContainText('Hải Phòng')
  await page.getByLabel('Bảng đấu').selectOption({ label: 'Loại trực tiếp' })
  await expect(page.getByText(/không có bảng xếp hạng/i)).toBeVisible()
  await expect(rows).toHaveCount(0)
  await page.getByLabel('Giải đấu', { exact: true }).selectOption({ label: 'Giải mẫu Nam' })
  await expect(rows.first()).toContainText('Cần Thơ')
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
})

test('a failed refresh keeps the last confirmed table visible', async ({ page }) => {
  await page.route('**/standings?*', async (route) => {
    const response = await route.fetch()
    const body = await response.json()
    body.meta.stale = true
    await route.fulfill({ response, json: body })
  })
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).click()
  await expect(page.getByRole('status')).toContainText('Dữ liệu có thể đã cũ')
  await expect(page.getByText(/Xác nhận lúc/)).toBeVisible()
  await expect(page.locator('tbody tr').first()).toContainText('Hà Nội')
})

test('late table cannot replace a newer selection', async ({ page }) => {
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).click()
  await expect(page.locator('tbody tr').first()).toContainText('Hà Nội')
  const held = Promise.withResolvers()
  await page.route(
    '**/standings?*',
    async (route) => {
      const response = await route.fetch()
      held.resolve(() => route.fulfill({ response }))
    },
    { times: 1 },
  )
  await page.getByLabel('Bảng đấu').selectOption({ label: 'Bảng B' })
  const release = await held.promise
  await page.getByLabel('Mùa giải').selectOption({ label: '2025/2026' })
  await expect(page.locator('tbody tr').first()).toContainText('Hải Phòng')
  await release()
  await expect(page.getByLabel('Bảng đấu').locator('option:checked')).toHaveText('Bảng A')
  await expect(page.locator('tbody tr').first()).toContainText('Hải Phòng')
})

test('previous season from filtered calendar preserves selection and position', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 400 })
  await page.goto('/?date=2025-10-21')
  const filter = page.getByLabel('Lọc giải đấu')
  const [leagueId] = await filter.selectOption({ label: 'Giải mẫu Bắc' })
  await expect(page).toHaveURL(new RegExp('leagueId=' + leagueId))
  const link = page.getByRole('link', { name: 'Giải mẫu Bắc' })
  await link.scrollIntoViewIfNeeded()
  const top = await link.evaluate((a) => a.getBoundingClientRect().top)
  await link.click()
  await expect(page.getByLabel('Mùa giải').locator('option:checked')).toHaveText('2025/2026')
  await expect(page.locator('tbody tr').first()).toContainText('Hải Phòng')
  await page.goBack()
  await expect(filter).toHaveValue(leagueId)
  await expect(page.getByLabel('Ngày thi đấu')).toHaveValue('2025-10-21')
  await expect.poll(() => link.evaluate((a) => Math.round(a.getBoundingClientRect().top))).toBe(Math.round(top))
})

test('same league on the same day keeps separate season links', async ({ page, request }) => {
  const catalog = await (await request.get('/api/v1/leagues')).json()
  const league = catalog.data.find((item) => item.name === 'Giải mẫu Bắc')
  await page.route('**/api/v1/matches?*', async (route) => {
    const response = await route.fetch()
    const body = await response.json()
    const match = body.data.find((item) => item.league.id === league.id)
    body.data = league.seasons.map((season) => ({
      ...match, id: match.id + '-' + season.id, seasonId: season.id,
    }))
    await route.fulfill({ response, json: body })
  })
  await page.goto('/?date=2026-12-28')
  for (const season of league.seasons) {
    await expect(page.getByRole('link', { name: league.name + ' · ' + season.label }))
      .toHaveAttribute('href', '/leagues/' + league.id + '?seasonId=' + season.id)
  }
})

test('retired team stays ranked without a broken link until replacement is confirmed', async ({ page }) => {
  let state = 'changed'
  await page.route('**/standings?*', async (route) => {
    const response = await route.fetch()
    const body = await response.json()
    if (state !== 'recovered') {
      body.data.rows[0].team = { id: '999999', name: 'Đội cũ', active: false }
      body.meta.stale = true
    }
    await route.fulfill({ response, json: body })
  })
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).click()
  const first = page.locator('tbody tr').first()
  for (const value of ['changed', 'rejected']) {
    state = value
    if (value === 'rejected') await page.reload()
    await expect(first).toContainText('Đội cũ')
    await expect(first.locator('a')).toHaveCount(0)
    await expect(first).toContainText('Không còn tham dự')
    await expect(first.locator('td').first()).toHaveText('1')
    await expect(first.locator('td').last()).toHaveText('10')
    await expect(page.getByText(/Xác nhận lúc/)).toBeVisible()
  }
  const season = await page.getByLabel('Mùa giải').inputValue()
  state = 'recovered'
  await page.reload()
  await first.getByRole('link', { name: 'Hà Nội' }).click()
  await expect(page.getByRole('heading', { name: 'Hà Nội', exact: true })).toBeVisible()
  expect(new URL(page.url()).searchParams.get('seasonId')).toBe(season)
})

test('Highlightly preserves missing goals and official rank across season and group changes', async ({ page }) => {
  await page.route('**/standings?*', async (route) => {
    const response = await route.fetch()
    const json = await response.json()
    json.meta.mode = 'REAL'
    if (json.data.hasTable) {
      json.meta.stale = true
      const [first, second] = json.data.rows
      Object.assign(first, { goalsFor: 41, goalsAgainst: 11, goalDifference: 30 })
      Object.assign(second, { goalsFor: null, goalsAgainst: 11, goalDifference: null })
      second.team.active = false
    }
    await route.fulfill({ response, json })
  })
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).click()
  const rows = page.locator('tbody tr')
  await expect(rows.first()).toContainText('+30')
  await expect(rows.nth(1).getByText('Chưa có dữ liệu')).toHaveCount(2)
  await expect(rows.nth(1)).toContainText('Không còn tham dự')
  await expect(rows.nth(1).locator('a')).toHaveCount(0)
  await page.getByLabel('Bảng đấu').selectOption({ label: 'Bảng B' })
  await page.getByLabel('Mùa giải').selectOption({ label: '2025/2026' })
  await expect(rows.first()).toContainText('Hải Phòng')
  await expect(page.getByText('Dữ liệu có thể đã cũ')).toBeVisible()
  await page.getByLabel('Bảng đấu').selectOption({ label: 'Loại trực tiếp' })
  await expect(page.getByText(/không có bảng xếp hạng/i)).toBeVisible()
  await expect(rows).toHaveCount(0)
})
