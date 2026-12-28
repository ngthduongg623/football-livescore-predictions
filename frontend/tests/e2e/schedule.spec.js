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
