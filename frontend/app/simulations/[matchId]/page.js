'use client'
import Link from 'next/link'
import { useParams, useRouter } from 'next/navigation'
import { useEffect } from 'react'
import { useSimulation } from '../layout'
import MatchCard from '../../../components/MatchCard'

export default function SimulationDetail() {
  const { run } = useSimulation()
  const router = useRouter()
  const { matchId } = useParams()
  useEffect(() => {
    if (!run) router.replace('/simulations')
  }, [run, router])
  if (!run?.snapshot) return null
  const match = run.snapshot.data.find((m) => m.id === matchId)
  return (
    <>
      <Link className="return" aria-label="Danh sách trận" href="/simulations">
        ‹ Danh sách trận
      </Link>
      {!match ? (
        <p role="alert">Không tìm thấy trận mô phỏng</p>
      ) : (
        <section className="panel">
          <h2>{match.league.name}</h2>
          <MatchCard match={match} mode="SIMULATION" />
          <h2>Diễn biến</h2>
          {!match.events.length && <p role="status">Chưa có diễn biến</p>}
          {match.events.map((event) => (
            <p className="event" key={event.id}>
              <b>
                {event.minute}
                {event.addedMinute ? '+' + event.addedMinute : ''}′
              </b>
              {event.revoked ? 'Bàn bị hủy' : 'Bàn thắng'} ·{' '}
              {event.teamId === match.home.id ? match.home.name : match.away.name}
            </p>
          ))}
        </section>
      )}
    </>
  )
}
