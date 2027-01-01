import { test, expect } from '@playwright/test'
import { writeFile } from 'node:fs/promises'

test.use({ timezoneId: 'Asia/Ho_Chi_Minh' })
const schedule = '/api/v1/matches?date=2026-12-28&tz=Asia%2FHo_Chi_Minh'
async function start(page) {
  await page.clock.install({ time: new Date('2026-12-28T10:00:00Z') })
  await page.clock.pauseAt(new Date('2026-12-28T10:00:01Z'))
  await page.goto('/?date=2026-07-02')
  await expect(page.getByText('Không có trận phù hợp')).toBeVisible()
  await page.getByRole('link', { name: 'Mô phỏng', exact: true }).first().click()
  await page.getByRole('button', { name: 'Bắt đầu', exact: true }).click()
  await expect(page.locator('[data-revision="1"]')).toBeVisible()
}
for (const detail of [false, true])
  test(detail ? 'detail latency' : 'list latency', async ({ page, request }, info) => {
    test.setTimeout(90000)
    const before = await (await request.get(schedule)).json()
    expect(before.data.length).toBe(5)
    const initial = page.waitForResponse((r) => r.url().includes('/snapshot?'))
    await start(page)
    const first = await (await initial).json()
    const match = page.locator('[data-match="sim-1"]')
    await expect(match.locator('[data-minute]')).toHaveCount(0)
    await page.getByRole('button', { name: 'Đang diễn ra' }).click()
    await expect(page.locator('[data-match]')).toHaveCount(2)
    if (detail) {
      await match.click()
      await expect(page).toHaveURL(/simulations\/sim-1/)
      await expect(page.getByRole('heading', { name: 'Diễn biến' })).toBeVisible()
    } else await page.getByRole('button', { name: 'Tất cả' }).click()
    const run = await page.locator('[data-run]').getAttribute('data-run')
    const measurements = []
    const frames = []
    for (let pass = 1; pass <= 2; pass++) {
      if (pass === 2) {
        const reset = page.waitForResponse((r) => r.url().includes('/snapshot?'))
        await page.getByRole('button', { name: 'Chạy lại' }).click()
        const replay = await (await reset).json()
        expect(replay.data).toEqual(first.data)
        expect(replay.meta.runId).not.toBe(run)
        await expect(page.locator('[data-revision="1"]')).toHaveAttribute('data-run', replay.meta.runId)
      }
      await expect(match.locator('[data-score]')).toHaveText('0–0')
      await expect(match.getByText('Mô phỏng', { exact: true })).toBeVisible()
      if (detail) await expect(page.locator('.event')).toHaveCount(0)
      const activeRun = await page.locator('[data-run]').getAttribute('data-run')
      for (let revision = 2; revision <= 21; revision++) {
        const pending = page
          // A navigation or replay can leave a duplicate initial snapshot in flight.
          .waitForResponse((response) => {
            const url = new URL(response.url())
            return (
              url.pathname.endsWith('/snapshot') &&
              url.searchParams.get('runId') === activeRun &&
              Number(url.searchParams.get('elapsedSeconds')) === (revision - 1) * 10
            )
          })
          .then((response) => ({ response, received: Date.now() }))
        await page.clock.fastForward(10000)
        const { response, received } = await pending
        const snapshot = await response.json()
        expect(snapshot.meta.revision).toBe(revision)
        await expect(page.locator('[data-revision="' + revision + '"]')).toBeVisible()
        const { minute, score } = snapshot.data[0]
        await expect(match.locator('[data-score]')).toHaveText(score.home + '–' + score.away)
        if (minute !== null) await expect(match.locator('[data-minute]')).toHaveText(minute + '′')
        await expect(match.getByText('Mô phỏng', { exact: true })).toBeVisible()
        if (detail && revision === 8) await expect(page.getByText(/Bàn bị hủy/)).toBeVisible()
        if (pass === 1) frames.push(snapshot.data)
        else expect(snapshot.data).toEqual(frames[revision - 2])
        if (detail) {
          const events = snapshot.data[0].events
          await expect(page.locator('.event')).toHaveCount(events.length)
          for (const [index, event] of events.entries()) {
            const row = page.locator('.event').nth(index)
            await expect(row).toContainText(event.minute + '′')
            await expect(row).toContainText(event.revoked ? 'Bàn bị hủy' : 'Bàn thắng')
          }
        } else {
          await expect(page.locator('[data-match="sim-2"] [data-score]')).toHaveText(
            snapshot.data[1].score.home + '–' + snapshot.data[1].score.away,
          )
        }
        if (revision === 7 || revision === 8)
          await expect(match.locator('[data-score]')).toHaveText(revision === 7 ? '1–0' : '0–0')
        const displayed = Date.now()
        measurements.push({ pass, revision, received, displayed, ms: displayed - received })
        expect(displayed - received).toBeLessThanOrEqual(30000)
      }
      await expect(page.getByText(/Đã kết thúc/)).toBeVisible()
    }
    expect(measurements).toHaveLength(40)
    const path = info.outputPath('latency.json')
    await writeFile(path, JSON.stringify(measurements, null, 2))
    await info.attach('latency.json', { path, contentType: 'application/json' })
    console.log(
      info.title,
      measurements.map((m) => m.ms),
    )
    await page.getByRole('link', { name: 'Lịch thi đấu', exact: true }).first().click()
    await expect(page.getByText('Không có trận phù hợp')).toBeVisible()
    expect(await (await request.get(schedule)).json()).toEqual(before)
  })

test('offline, duplicate, stale and recovery', async ({ page, context }) => {
  await start(page)
  const first = await page.locator('[data-run]').getAttribute('data-run')
  await context.setOffline(true)
  await expect(page.getByText(/Mất kết nối/).first()).toBeVisible()
  await page.route('**/snapshot?*', (route) =>
    route.continue({
      url: route
        .request()
        .url()
        .replace(/elapsedSeconds=\d+/, 'elapsedSeconds=0'),
    }),
  )
  await context.setOffline(false)
  await page.clock.fastForward(120000)
  await expect(page.getByText(/Dữ liệu trễ/)).toHaveCount(0)
  await page.clock.fastForward(1000)
  await expect(page.getByText(/Dữ liệu trễ/)).toBeVisible()
  await page.unroute('**/snapshot?*')
  await page.clock.fastForward(10000)
  await expect(page.locator('[data-revision="14"]')).toHaveAttribute('data-run', first)
  await expect(page.getByText(/Dữ liệu trễ|Mất kết nối/)).toHaveCount(0)
})

test('missing session and obsolete version require choosing again', async ({ page }) => {
  await page.goto('/simulations/sim-1')
  await expect(page.getByRole('button', { name: 'Bắt đầu' })).toBeVisible()
  await page.route(
    '**/snapshot?*',
    (route) =>
      route.fulfill({
        status: 409,
        json: {
          error: { code: 'SCENARIO_VERSION', message: 'Hãy chọn lại kịch bản', retryable: false },
        },
      }),
    { times: 1 },
  )
  await page.getByRole('button', { name: 'Bắt đầu' }).click()
  await expect(page.getByRole('main').getByRole('alert')).toContainText('Hãy chọn lại kịch bản')
})

for (const detail of [false, true])
  test('late network failure after correction ' + (detail ? 'detail' : 'list'), async ({ page }) => {
    await start(page)
    const match = page.locator('[data-match="sim-1"]')
    if (detail) {
      await match.click()
      await expect(page.getByRole('heading', { name: 'Diễn biến' })).toBeVisible()
    }
    const held = Promise.withResolvers()
    const next = Promise.withResolvers()
    await page.route('**/snapshot?*', (route) => {
      const second = new URL(route.request().url()).searchParams.get('elapsedSeconds')
      if (second === '50') return held.resolve(route)
      if (second === '80') return next.resolve(route)
      return route.continue()
    })
    await page.clock.fastForward(50000)
    const late = await held.promise
    await page.clock.fastForward(10000)
    await expect(match.locator('[data-score]')).toHaveText('1–0')
    await page.clock.fastForward(10000)
    await expect(match.locator('[data-score]')).toHaveText('0–0')
    const confirmed = await page.locator('.stamp').innerText()
    await page.clock.fastForward(10000)
    const pending = await next.promise
    const failed = page.waitForEvent('requestfailed', (r) => r.url() === late.request().url())
    await late.abort()
    await failed
    await page.clock.runFor(100)
    await expect(page.locator('.stamp')).toHaveText(confirmed)
    await expect(match.locator('[data-score]')).toHaveText('0–0')
    if (detail) await expect(page.getByText(/Bàn bị hủy/)).toBeVisible()
    await expect(page.getByRole('main').getByRole('alert')).toHaveCount(0)
    await pending.continue()
    await expect(page.locator('[data-revision="9"]')).toBeVisible()
  })

for (const action of ['link', 'back', 'removed', 'restart'])
  test('list position ' + action, async ({ page }) => {
    await page.setViewportSize({ width: 390, height: 290 })
    await start(page)
    const filter = page.getByRole('button', { name: 'Đang diễn ra' })
    await filter.click()
    const row = page.locator('[data-match="sim-2"]')
    const run = await page.locator('[data-run]').getAttribute('data-run')
    await expect(row).toBeVisible()
    await page.evaluate(() => document.fonts.ready.then(() => true))
    // Leave room below the row. A shorter score update can reduce the maximum scroll position.
    await row.evaluate((el, top) => window.scrollBy(0, el.getBoundingClientRect().top - top), action === 'back' ? 125 : 155)
    const offset = await row.evaluate((el) => el.getBoundingClientRect().top)
    expect(await page.evaluate(() => scrollY)).toBeGreaterThan(0)
    await row.click()
    await expect(page.getByRole('heading', { name: 'Diễn biến' })).toBeVisible()
    if (action === 'restart') {
      await page.getByRole('button', { name: 'Chạy lại' }).click()
      await expect(page.locator('[data-run]')).not.toHaveAttribute('data-run', run)
    }
    await page.clock.fastForward(action === 'removed' ? 200000 : 10000)
    await expect(page.locator('[data-revision="' + (action === 'removed' ? 21 : 2) + '"]')).toBeVisible()
    if (action === 'back' || action === 'restart') await page.goBack()
    else await page.getByRole('link', { name: 'Danh sách trận' }).click()
    await expect(filter).toHaveAttribute('aria-pressed', action === 'restart' ? 'false' : 'true')
    await page.clock.runFor(50)
    if (action !== 'restart') await expect(page.locator('[data-run]')).toHaveAttribute('data-run', run)
    if (action === 'removed') await expect(page.locator('[data-match]')).toHaveCount(0)
    if (action === 'removed' || action === 'restart')
      await expect.poll(() => page.evaluate(() => scrollY)).toBe(0)
    else
      await expect
        .poll(() => row.evaluate((el) => el.getBoundingClientRect().top))
        .toBeCloseTo(offset, 0)
  })

test('Highlightly missing schedule opens simulation and a replay cannot restore a cancelled goal', async ({ page }) => {
  const meta = { mode: 'REAL', confirmedAt: '2026-12-30T00:00:00Z', stale: false }
  await page.route('**/api/v1/leagues', route =>
    route.fulfill({ json: { data: [{ id: '2', name: 'Ligue 1' }], meta } }))
  await page.route('**/api/v1/matches?*', route =>
    route.fulfill({ json: { data: [], meta: { ...meta, unconfirmedLeagueIds: ['2'] } } }))
  await page.clock.install({ time: new Date('2026-12-28T10:00:00Z') })
  await page.clock.pauseAt(new Date('2026-12-28T10:00:01Z'))
  await page.goto('/?date=2026-12-06&leagueId=2')
  await expect(page.getByText(/Lịch chưa được xác nhận/)).toBeVisible()
  await page.getByRole('link', { name: 'Mở mô phỏng' }).click()
  await page.getByRole('button', { name: 'Bắt đầu', exact: true }).click()
  await expect(page.locator('[data-revision="1"]')).toBeVisible()
  const score = page.locator('[data-match="sim-1"] [data-score]')
  const goal = page.waitForResponse(/snapshot\?.*elapsedSeconds=60\b/)
  await page.clock.fastForward(60000)
  const old = await (await goal).json()
  await expect(score).toHaveText('1–0')
  await page.clock.fastForward(10000)
  await expect(score).toHaveText('0–0')
  await page.route('**/snapshot?*', route => route.fulfill({ json: old }), { times: 1 })
  const replay = page.waitForResponse(/snapshot\?.*elapsedSeconds=80\b/)
  await page.clock.fastForward(10000)
  await (await replay).finished()
  await page.clock.runFor(100)
  await expect(page.locator('[data-revision="8"]')).toBeVisible()
  await expect(score).toHaveText('0–0')
  await page.clock.fastForward(10000)
  await expect(page.locator('[data-revision="10"]')).toBeVisible()
})
