'use client'
import Link from 'next/link'
import { useParams, useRouter } from 'next/navigation'
import { useEffect } from 'react'
import { useSimulation } from '../layout'
import MatchDetail from '../../../components/MatchDetail'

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
        <MatchDetail match={match} mode="SIMULATION" />
      )}
    </>
  )
}
