import { chromium } from 'playwright'

// Explicit opt-in. Only a disposable Chrome profile receives this permission.
const origin = 'http://127.0.0.1:' + Number(process.argv[2] ?? 18763)
const context = await chromium.launchPersistentContext('', {
  channel: 'chrome',
  headless: false,
  args: ['--disable-features=NativeNotifications'],
  ignoreDefaultArgs: ['--disable-background-networking'],
})
try {
  console.log('Chrome', context.browser().version())
  await context.grantPermissions(['notifications'], { origin })
  const page = await context.newPage()
  await page.goto(origin)
  const verified = context.waitForEvent('requestfinished', {
    predicate: request => [origin + '/missing', origin + '/verified'].includes(request.url()),
    timeout: 90000,
  })
  await page.click('#go')
  await page.waitForFunction(() => document.querySelector('#msg').textContent.length > 0)
  const message = await page.innerText('#msg')
  if (!message.startsWith('Đóng tab')) throw new Error(message)
  await page.close()
  const request = await verified
  if (!request.url().endsWith('/verified') || (await request.response())?.status() !== 204) throw new Error('Xác nhận thất bại')
  console.log('Đã xác minh thông báo sau khi đóng tab.')
} finally {
  await context.close()
}