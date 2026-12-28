import { it, expect } from 'vitest'
import { render, screen } from '@testing-library/react'
import MatchCard from '../../components/MatchCard'

const match = {
  id: '51',
  home: { name: 'A' },
  away: { name: 'B' },
  penalties: { home: 4, away: 3 },
}

it.each(['POSTPONED', 'SCHEDULED'])('hides invalid penalties for %s', (status) => {
  render(<MatchCard match={{ ...match, status }} mode="REAL" />)
  expect(screen.queryByText(/Luân lưu/)).not.toBeInTheDocument()
})

it('keeps final goals separate from the shootout', () => {
  render(<MatchCard match={{ ...match, status: 'FINISHED', score: { home: 1, away: 1 } }} mode="REAL" />)
  expect(screen.getByText('1–1')).toBeVisible()
  expect(screen.getByText('Luân lưu 4–3')).toBeVisible()
})
