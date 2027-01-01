'use client'
import { useEffect, useState } from 'react'
import { useParams } from 'next/navigation'
import { favoriteReturn } from '../../../lib/navigation'
import { useRefresh } from '../../../lib/notifications'
import Link from 'next/link'
import Shell from '../../../components/Shell'
import DataState from '../../../components/DataState'
import MatchDetail from '../../../components/MatchDetail'
import { getData, createLatestRequest } from '../../../lib/api'

export default function MatchPage() {
  const { matchId } = useParams()
  const [state, setState] = useState({ loading: true })
  const [back, setBack] = useState('/')
  const [zone, setZone] = useState()
  const [retry, setRetry] = useState(0)
  useRefresh(() => setRetry(n => n + 1))
  useEffect(() => {
    const from = new URLSearchParams(location.search).get('from')
    setZone(Intl.DateTimeFormat().resolvedOptions().timeZone)
    setBack(
      from === '/notifications' || favoriteReturn(from) || from?.startsWith('/?') || /^\/teams\/\d+\?seasonId=\d+(&stageId=\d+)?$/.test(from) ? from : '/',
    )
    setState(old => old.matchId === matchId ? old : { loading: true })
    const load = createLatestRequest(
      (response) => setState({ ...response, matchId }),
      (error) => setState(old => ({ ...old, loading: false, error })),
    )
    load((signal) => getData('matches/' + encodeURIComponent(matchId), {}, signal))
    return load.cancel
  }, [matchId, retry])
  return (
    <Shell back={favoriteReturn(back) || back.startsWith('/teams/') ? '/' : back} zone={zone}>
      <Link
        href={back}
        className="return"
        aria-label={back === '/notifications' ? 'Trở về thông báo' : favoriteReturn(back) ? 'Trở về yêu thích' : back.startsWith('/teams/') ? 'Trở về đội' : 'Trở về lịch'}
      >
        ‹ {back === '/notifications' ? 'Trở về thông báo' : favoriteReturn(back) ? 'Trở về yêu thích' : back.startsWith('/teams/') ? 'Trở về đội' : 'Trở về lịch'}
      </Link>
      <h1>Chi tiết trận đấu</h1>
      <DataState {...state} onRetry={() => setRetry((n) => n + 1)}>
        {state.data && <MatchDetail match={state.data} mode={state.meta.mode} />}
      </DataState>
    </Shell>
  )
}
