import { it, expect, vi, afterEach } from 'vitest'
import { acceptSnapshot, warning, activeMatch } from '../../lib/simulation'

afterEach(() => vi.useRealTimers())
const session = { runId: 'a', scenarioId: 'goal-review', version: '1', started: 0, durationSeconds: 200 }
function frame(revision, home, fields = {}) {
  return {
    meta: { ...session, mode: 'SIMULATION', revision, confirmedSecond: (revision - 1) * 10, ...fields },
    data: [{ score: { home }, events: [{ revoked: home === 0 }] }],
  }
}

it('applies corrections once and ignores other runs, versions and delayed responses', () => {
  const goal = acceptSnapshot(session, frame(7, 1))
  const corrected = acceptSnapshot(goal, frame(8, 0))
  expect(corrected.snapshot.data[0]).toEqual({ score: { home: 0 }, events: [{ revoked: true }] })
  for (const old of [
    frame(7, 1),
    frame(8, 1),
    ...[
      { runId: 'b' },
      { version: '2' },
      { mode: 'REAL' },
      { scenarioId: 'other' },
      { confirmedSecond: 60 },
    ].map((fields) => frame(9, 1, fields)),
  ])
    expect(acceptSnapshot(corrected, old)).toBe(corrected)
  expect(acceptSnapshot(session, frame(0, 0, { confirmedSecond: 0 })).snapshot.meta.revision).toBe(0)
})

it('warns offline immediately and clears only with a fresh confirmation', () => {
  vi.useFakeTimers()
  vi.setSystemTime(0)
  const current = acceptSnapshot(session, frame(1, 0))
  expect(warning({ ...current, offline: true }, Date.now())).toContain('Mất kết nối')
  vi.advanceTimersByTime(120000)
  expect(warning(current, Date.now())).toBe('')
  vi.advanceTimersByTime(1000)
  const stale = acceptSnapshot(current, frame(1, 0))
  expect(warning(stale, Date.now())).toContain('trễ')
  expect(warning(acceptSnapshot({ ...stale, offline: true }, frame(13, 0)), Date.now())).toBe('')
  expect(warning(acceptSnapshot(current, frame(21, 0, { finished: true })), 400000)).toBe('')
})

it('filters only playing periods, breaks and shootouts', () => {
  for (const status of ['FIRST_HALF', 'HALF_TIME', 'SECOND_HALF', 'EXTRA_TIME', 'PENALTIES'])
    expect(activeMatch({ status })).toBe(true)
  for (const status of ['SUSPENDED', 'FINISHED', 'POSTPONED', 'CANCELLED', 'SCHEDULED'])
    expect(activeMatch({ status })).toBe(false)
})
