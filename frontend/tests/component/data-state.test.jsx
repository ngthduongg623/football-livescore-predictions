import { expect, test, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/react'
import DataState from '../../components/DataState'
import { createLatestRequest } from '../../lib/api'
import { rememberPosition, restorePosition } from '../../lib/navigation'

test('keeps stale data, labels demo and offers retry', () => {
  const retry = vi.fn()
  render(<DataState meta={{mode: 'DEMO', stale: true, confirmedAt: '2026-10-01T10:00:00Z'}}
    error={{message: 'Lỗi tải', retryable: true}} onRetry={retry}>Lịch cũ</DataState>)
  expect(screen.getByText('Dữ liệu mẫu')).toBeVisible()
  expect(screen.getByText('Lịch cũ')).toBeVisible()
  expect(screen.getByRole('time')).toHaveAttribute('datetime', '2026-10-01T10:00:00Z')
  fireEvent.click(screen.getByRole('button', {name: 'Thử lại'}))
  expect(retry).toHaveBeenCalledOnce()
})

test('distinguishes loading, empty and an unsupported date', () => {
  const view = render(<DataState loading empty="Không có trận phù hợp" />)
  expect(screen.getByRole('status')).toHaveTextContent('Đang tải')
  view.rerender(<DataState empty="Không có trận phù hợp" />)
  expect(screen.getByRole('status')).toHaveTextContent('Không có trận phù hợp')
  view.rerender(<DataState onRetry={vi.fn()} error={{
    message: 'Ngày nằm ngoài phạm vi dữ liệu',
    retryable: false,
    supportedRanges: [{ from: '2025-08-15', to: '2027-05-30' }],
  }} />)
  expect(screen.getByRole('alert')).toHaveTextContent('2025-08-15')
  expect(screen.queryByRole('button')).not.toBeInTheDocument()
})

test('late response cannot replace newer data', async () => {
  const accept = vi.fn()
  const load = createLatestRequest(accept, vi.fn())
  const slow = Promise.withResolvers()
  const pending = load(() => slow.promise)
  await load(async () => 'new')
  slow.resolve('old')
  await pending
  expect(accept.mock.calls).toEqual([['new']])
})

test('restores filters and scrolls to top if the saved row disappeared', () => {
  const scroll = vi.spyOn(window, 'scrollTo').mockImplementation(() => {})
  rememberPosition({date: '2026-07-02', leagueId: '1'}, 'match-1')
  restorePosition()
  expect(location.search).toContain('leagueId=1')
  expect(scroll).toHaveBeenCalledWith(0, 0)
  scroll.mockRestore()
})
