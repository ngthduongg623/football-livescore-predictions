'use client'
import { useEffect, useState } from 'react'
import Link from 'next/link'
import { getData, createLatestRequest } from '../lib/api'
import { localDay, shift } from '../lib/time'
import DataState from './DataState'
import MatchCard from './MatchCard'
import Shell, { Hero } from './Shell'

function readFilters() {
  const query = new URLSearchParams(location.search)
  const value = query.get('date')
  return {
    date: /^\d{4}-\d{2}-\d{2}$/.test(value) && !isNaN(Date.parse(value)) ? value : localDay(),
    leagueId: query.get('leagueId') || '',
    tz: Intl.DateTimeFormat().resolvedOptions().timeZone,
  }
}

function url({ date, leagueId }) {
  return '/?' + new URLSearchParams(leagueId ? { date, leagueId } : { date })
}

function Calendar({ date, change }) {
  return (
    <div className="calendar">
      <button aria-label="Ngày trước" onClick={() => change(shift(date, -1))}>
        ‹
      </button>
      {[-3, -2, -1, 0, 1, 2, 3].map((offset) => {
        const day = shift(date, offset)
        const label =
          day === localDay()
            ? 'Hôm nay'
            : ['CN', 'Thứ 2', 'Thứ 3', 'Thứ 4', 'Thứ 5', 'Thứ 6', 'Thứ 7'][
                new Date(day + 'T12:00').getDay()
              ]
        return (
          <button
            className={'day ' + (Math.abs(offset) > 1 ? 'wide' : '')}
            key={day}
            aria-pressed={!offset}
            onClick={() => change(day)}
          >
            <small>{label}</small>
            {day.slice(8)}/{day.slice(5, 7)}
          </button>
        )
      })}
      <button aria-label="Ngày sau" onClick={() => change(shift(date, 1))}>
        ›
      </button>
    </div>
  )
}

export default function Schedule() {
  const [filters, setFilters] = useState(null)
  const [leagues, setLeagues] = useState([])
  const [state, setState] = useState({ loading: true })
  const [retry, setRetry] = useState(0)
  useEffect(() => {
    const read = () => setFilters(readFilters())
    read()
    window.addEventListener('popstate', read)
    return () => window.removeEventListener('popstate', read)
  }, [])
  useEffect(() => {
    if (!filters) return
    history.replaceState({ ...history.state }, '', url(filters))
    setState((old) =>
      old.key === url(filters) ? { ...old, loading: true, error: null } : { loading: true },
    )
    const load = createLatestRequest(
      (response) => setState({ ...response, key: url(filters) }),
      (error) => setState((old) => ({ ...old, error, loading: false })),
    )
    load(async (signal) => {
      const catalog = await getData('leagues', {}, signal)
      if (!signal.aborted) setLeagues(catalog.data)
      return getData('matches', filters, signal)
    })
    return load.cancel
  }, [filters, retry])
  const { date, leagueId, tz } = filters ?? {}
  const change = (patch) => setFilters({ ...filters, ...patch })
  const back = filters ? url(filters) : '/'
  const matches = state.data || []
  return (
    <Shell back={back} zone={tz}>
      <Hero title="Lịch thi đấu">
        <p>Theo dõi lịch và kết quả bóng đá theo ngày.</p>
        <Link className="primary" href={'/simulations?from=' + encodeURIComponent(back)}>
          <span aria-hidden>▶</span> Mở mô phỏng
        </Link>
      </Hero>
      {filters && (
        <>
          <div className="toolbar">
            <input
              aria-label="Ngày thi đấu"
              type="date"
              value={date}
              onChange={(e) => e.target.value && change({ date: e.target.value })}
            />
            <button onClick={() => change({ date: localDay() })}>Hôm nay</button>
            <select
              aria-label="Lọc giải đấu"
              value={leagueId}
              onChange={(e) => change({ leagueId: e.target.value })}
            >
              <option value="">Tất cả giải đấu</option>
              {leagues.map((l) => (
                <option key={l.id} value={l.id}>
                  {l.name}
                </option>
              ))}
            </select>
            {leagueId && <button onClick={() => change({ leagueId: '' })}>Xóa lọc</button>}
          </div>
          <Calendar date={date} change={(date) => change({ date })} />
        </>
      )}
      <DataState
        {...state}
        onRetry={() => setRetry((n) => n + 1)}
        empty={!matches.length && 'Không có trận phù hợp'}
      >
        {leagues.map((league) => {
          const group = matches.filter((m) => m.league.id === league.id)
          return (
            group.length > 0 && (
              <section className="panel" key={league.id}>
                <h2>
                  <span className="flag" aria-hidden>
                    {league.country === 'Việt Nam' ? '★' : '⚽'}
                  </span>
                  {league.name}
                  <small>{group.length} trận</small>
                </h2>
                {group.map((m) => (
                  <MatchCard key={m.id} match={m} mode={state.meta.mode} />
                ))}
              </section>
            )
          )
        })}
      </DataState>
      {state.meta?.mode === 'DEMO' && !matches.length && date !== '2026-12-28' && (
        <button onClick={() => change({ date: '2026-12-28' })}>Xem lịch mẫu 28/12/2026</button>
      )}
    </Shell>
  )
}
