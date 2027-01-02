import { test, expect } from '@playwright/test'

test.use({ viewport: { width: 390, height: 820 }, timezoneId: 'Asia/Ho_Chi_Minh' })

test('namesakes, transfer, back to search', async ({ page }) => {
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Tìm kiếm' }).click()
  await page.getByRole('searchbox').fill('inh Quân')
  await page.getByRole('button', { name: 'Tìm' }).click()
  const results = page.locator('a[href^="/players/"]')
  await expect(results).toHaveCount(3)
  await results.filter({ hasText: 'Hà Nội' }).click()
  await expect(page.getByTestId('goals')).toHaveText('3')
  const before = page.url()
  await page.getByLabel('Đội bóng').selectOption({ label: 'Hải Phòng' })
  await expect(page.getByTestId('goals')).toHaveText('2')
  expect(page.url()).not.toEqual(before)
  await page.reload()
  await expect(page.getByTestId('goals')).toHaveText('2')
  await page.goBack()
  await expect(page.getByRole('searchbox')).toHaveValue('inh Quân')
  await expect(results).toHaveCount(3)
})

test('standings to team, match and squad', async ({ page }) => {
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).click()
  await page.getByRole('table').getByRole('link', { name: 'Hà Nội', exact: true }).click()
  await expect(page.getByText(/3 thắng.*1 hòa.*1 thua/)).toBeVisible()
  const before = page.url()
  await page.locator('a[data-match]').last().click()
  await page.getByRole('link', { name: 'Trở về đội' }).click()
  await expect(page).toHaveURL(before)
  await expect(page.locator('a[data-match]').last()).toBeInViewport()
  await page.getByRole('link', { name: /Minh Quân/ }).click()
  await expect(page.getByTestId('goals')).toHaveText('3')
  await expect(page.getByText('Chưa có dữ liệu')).toBeVisible()
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390)
})

test('shared lowercase term opens league and scheduled match in the chosen season', async ({ page }) => {
  await page.goto('/search?q=bắc')
  const league = page.locator('.profile-row').filter({ hasText: 'Giải đấu' })
  await expect(league).toContainText('Giải mẫu Bắc')
  const team = page
    .locator('.profile-row')
    .filter({ hasText: 'Bắc Ninh' })
    .filter({ hasText: '2026/2027' })
  await expect(team).toContainText('Đội bóng')
  await team.click()
  await expect(page.getByRole('heading', { name: 'Bắc Ninh' })).toBeVisible()
  await page.goBack()
  await league.click()
  await page.getByRole('table').getByRole('link', { name: 'Hà Nội', exact: true }).click()
  const upcoming = page.locator('a[data-match]').filter({ hasText: '23:50' })
  const match = await upcoming.getAttribute('data-match')
  await upcoming.click()
  await expect(page).toHaveURL(new RegExp('/matches/' + match + '[?]'))
  const card = page.locator('[data-match="' + match + '"]')
  for (const label of ['Hải Phòng', 'Hà Nội', '23:50']) await expect(card).toContainText(label)
  await expect(page.getByText(/Giải mẫu Bắc/).first()).toBeVisible()
})

test('team league link and Back retain group B', async ({ page }) => {
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).click()
  await page.getByLabel('Bảng đấu').selectOption({ label: 'Bảng B' })
  const row = page.getByRole('table').getByRole('link', { name: 'Nam Định' })
  await expect(row).toBeVisible()
  const url = page.url()
  await row.click()
  await page.getByRole('link', { name: /Giải mẫu Bắc/ }).click()
  await expect(page).toHaveURL(url)
  await expect(row).toBeInViewport()
  await row.click()
  await expect(page.getByRole('heading', { name: 'Nam Định' })).toBeVisible()
  await page.goBack()
  await expect(page).toHaveURL(url)
  await expect(row).toBeInViewport()
})

test('form and squad restore the selected link', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 300 })
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).click()
  await page.getByRole('table').getByRole('link', { name: 'Hà Nội', exact: true }).click()
  for (const selector of ['.outcomes a', 'a[href^="/players/"]']) {
    const link = page.locator(selector).last()
    await link.evaluate((el) => el.scrollIntoView({ block: 'center' }))
    const top = (await link.boundingBox()).y
    await link.click()
    if (selector.startsWith('.')) await page.getByRole('link', { name: 'Trở về đội' }).click()
    else {
      await expect(page.getByTestId('goals')).toBeVisible()
      await page.goBack()
    }
    await expect(link).toBeVisible()
    await expect.poll(async () => Math.abs((await link.boundingBox()).y - top)).toBeLessThan(5)
  }
})

test('pagination survives navigation to a team', async ({ page }) => {
  await page.goto('/search?q=n&page=1')
  await expect(page.locator('a.profile-row')).toHaveCount(20)
  await page.getByRole('link', { name: /Trang sau/ }).click()
  await expect(page.getByRole('heading', { name: /Trang 2/ })).toBeVisible()
  const url = page.url()
  await page.locator('a[href^="/teams/"]').first().click()
  await expect(page.getByRole('heading', { name: 'Phong độ' })).toBeVisible()
  await page.goBack()
  await expect(page).toHaveURL(url)
  await expect(page.getByRole('searchbox')).toHaveValue('n')
  await expect(page.getByRole('link', { name: /Trang trước/ })).toBeVisible()
})

test('missing squad preserves team form and fixtures until recovery', async ({ page }) => {
  await page.route('**/api/v1/teams/*?*', async (route) => {
    const response = await route.fetch()
    const body = await response.json()
    body.meta.stale = true
    body.data.squad = null
    await route.fulfill({ response, json: body })
  }, { times: 1 })
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).click()
  await page.getByRole('table').getByRole('link', { name: 'Hà Nội', exact: true }).click()
  await expect(page.getByText('Chưa có dữ liệu đội hình cho mùa này.')).toBeVisible()
  await expect(page.getByText(/3 thắng.*1 hòa.*1 thua/)).toBeVisible()
  for (const title of ['Lịch sắp tới', 'Kết quả']) {
    const panel = page.locator('section').filter({ has: page.getByRole('heading', { name: title, exact: true }) })
    await expect(panel.locator('a[data-match]').first()).toBeVisible()
  }
  await page.reload()
  await expect(page.getByRole('link', { name: /Minh Quân/ })).toBeVisible()
})

test('Highlightly partial search keeps zero goals distinct from missing assists after transfer', async ({ page }) => {
  await page.route('**/api/v1/players/*?*', async (route) => {
    const response = await route.fetch()
    const json = await response.json()
    json.meta.mode = 'REAL'
    json.data.assists = null
    if (json.data.team.name === 'Hà Nội') json.data.goals = 0
    await route.fulfill({ response, json })
  })
  await page.goto('/search?q=INH%20Quân')
  await page.locator('a[href^="/players/"]').filter({ hasText: 'Hà Nội' }).click()
  await expect(page.getByTestId('goals')).toHaveText('0')
  await expect(page.getByTestId('assists')).toHaveText('Chưa có dữ liệu')
  await page.getByLabel('Đội bóng').selectOption({ label: 'Hải Phòng' })
  await expect(page.getByTestId('goals')).toHaveText('2')
  await expect(page.getByTestId('assists')).toHaveText('Chưa có dữ liệu')
})

test('season switch keeps the penalty win in form when the squad is missing', async ({ page }) => {
  await page.route('**/api/v1/teams/*?*', async (route) => {
    const response = await route.fetch()
    const json = await response.json()
    json.meta.stale = true
    json.data.squad = null
    await route.fulfill({ response, json })
  })
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).click()
  const season = page.getByLabel('Mùa giải')
  await season.selectOption({ label: '2025/2026' })
  await expect(page.locator('tbody tr').first()).toContainText('Hải Phòng')
  await season.selectOption({ label: '2026/2027' })
  await page.getByRole('table').getByRole('link', { name: 'Hà Nội', exact: true }).click()
  await expect(page.getByText('Chưa có dữ liệu đội hình cho mùa này.')).toBeVisible()
  const card = page.locator('a[data-match]').filter({ hasText: 'Luân lưu 4–3' }).first()
  const id = await card.getAttribute('data-match')
  await expect(page.locator('.outcomes a.W[href^="/matches/' + id + '?"]')).toHaveText('Thắng')
  await expect(page.getByText(/3 thắng.*1 hòa.*1 thua/)).toBeVisible()
})

test('partial squad labels verified links and teams without a sample', async ({ page }) => {
  let empty = false
  await page.route('**/api/v1/teams/*?*', async (route) => {
    const response = await route.fetch()
    const body = await response.json()
    body.data.squadPartial = true
    body.data.squad = empty ? [] : body.data.squad.slice(0, 1)
    await route.fulfill({ response, json: body })
  })
  await page.goto('/?date=2026-12-28')
  await page.getByRole('link', { name: 'Giải mẫu Bắc' }).click()
  await page.getByRole('table').getByRole('link', { name: 'Hà Nội', exact: true }).click()
  await expect(page.getByText(/Đội hình chưa đầy đủ/)).toBeVisible()
  await expect(page.locator('a.profile-row[href*="/players/"]')).toHaveCount(1)
  empty = true
  await page.reload()
  await expect(page.getByText(/Đội hình chưa đầy đủ/)).toBeVisible()
  await expect(page.getByText('Chưa có dữ liệu', { exact: true }).first()).toBeVisible()
})
