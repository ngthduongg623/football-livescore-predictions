import { test, expect } from '@playwright/test'
import { randomUUID } from 'node:crypto'

test.use({ timezoneId: 'Asia/Ho_Chi_Minh', viewport: { width: 390, height: 700 }, trace: 'off' })

test('failed login preserves the filtered schedule and focus', async ({ page }) => {
  await page.goto('/?date=2026-12-28')
  const filter = page.getByLabel('Lọc giải đấu')
  await filter.selectOption({ label: 'Giải mẫu Bắc' })
  await expect(page.locator('[data-match]')).toHaveCount(3)
  const trigger = page.getByRole('button', { name: 'Yêu thích' })
  const location = page.url()
  const offset = await page.evaluate(() => window.scrollY)
  await trigger.click()
  const dialog = page.getByRole('dialog')
  await dialog.getByLabel('Email').fill(randomUUID() + '@example.test')
  await dialog.getByLabel('Mật khẩu').fill(randomUUID())
  await dialog.getByRole('button', { name: 'Đăng nhập' }).click()
  await expect(dialog.getByRole('status')).toContainText('không đúng')
  await dialog.getByRole('button', { name: 'Hủy' }).click()
  await expect(trigger).toBeFocused()
  expect(page.url()).toEqual(location)
  await expect(filter.locator('option:checked')).toHaveText('Giải mẫu Bắc')
  await expect.poll(() => page.evaluate(() => window.scrollY)).toEqual(offset)
})
