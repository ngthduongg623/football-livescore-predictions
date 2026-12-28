import { expect, it } from 'vitest'
import { render, screen, within } from '@testing-library/react'
import MatchDetail from '../../components/MatchDetail'

const fixture = {
  id: '51',
  league: { name: 'League' },
  home: { id: '10', name: 'Home' },
  away: { id: '11', name: 'Away' },
  status: 'FINISHED',
  minute: null,
  score: { home: 1, away: 0 },
  events: [
    { id: 'a', minute: 45, addedMinute: 2, teamId: '10', kind: 'GOAL', player: { name: 'An' } },
    { id: 'b', minute: 50, teamId: '11', kind: 'GOAL', revoked: true },
  ],
  stats: { home: { possessionPct: 51, shots: 2, shotsOnTarget: 0 }, away: {} },
}

it('renders REAL responses without inventing missing numbers or adding revoked goals', () => {
  render(<MatchDetail match={fixture} mode="REAL" />)
  const rows = screen.getAllByRole('listitem')
  expect(rows[0]).toHaveTextContent(/45\+2′.*Home.*An/)
  expect(rows[1]).toHaveTextContent(/Bàn bị hủy.*Away/)
  expect(screen.getByText('1–0')).toBeVisible()
  expect(screen.queryByText('Mô phỏng')).toBeNull()
  const row = within(screen.getByRole('row', { name: /Sút trúng đích/ }))
  expect(row.getAllByRole('cell').map((cell) => cell.textContent)).toEqual(['0', 'Chưa có dữ liệu'])
  expect(screen.getByText('51%')).toBeVisible()
})
