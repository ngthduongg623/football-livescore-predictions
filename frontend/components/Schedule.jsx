'use client'
import { useEffect, useState } from 'react'
import { useRefresh } from '../lib/notifications'
import Link from 'next/link'
import { getData, createLatestRequest } from '../lib/api'
import { localDay, shift } from '../lib/time'
import { rememberPosition, restorePosition } from '../lib/navigation'
import DataState from './DataState'
import { usePriority, useScheduleSelections } from '../lib/favorites'
import MatchCard from './MatchCard'
import Shell, { Hero } from './Shell'

// The explicit return link creates a new history entry, unlike browser Back.
let pendingReturn

function readFilters() {
  const query = new URLSearchParams(location.search)
  const value = query.get('date')
  return {
    date: /^\d{4}-\d{2}-\d{2}$/.test(value) && !isNaN(Date.parse(value)) ? value : localDay(),
    ...(['fromTime','toTime'].every(k=>/^\d{10,15}$/.test(query.get(k))) ?
      {fromTime:query.get('fromTime'),toTime:query.get('toTime')} : {}),
    leagueId: query.get('leagueId') || '',
    tz: Intl.DateTimeFormat().resolvedOptions().timeZone,
  }
}

function url({ date, leagueId, fromTime, toTime }) {
  if(fromTime)return '/?' + new URLSearchParams({date,fromTime,toTime,...(leagueId?{leagueId}:{})})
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
  useRefresh(() => setRetry(n => n + 1))
  useEffect(() => {
    const read = () => setFilters(readFilters())
    let active = true
    if (new URLSearchParams(location.search).has('date')) read()
    else fetch('/api/v1/health').then(r => r.json()).then(({ mode }) => {
      if (active) setFilters(mode === 'FREE' ? { ...readFilters(), date: '2024-08-17' } : readFilters())
    }).catch(() => { if (active) read() })
    window.addEventListener('popstate', read)
    return () => {
      active = false
      window.removeEventListener('popstate', read)
    }
  }, [])
  useEffect(() => {
    if (!filters) return
    const nextUrl = url(filters)
    const sameSelection = location.pathname + location.search === nextUrl
    history.replaceState({
      ...history.state,
      footballPosition: sameSelection ? history.state?.footballPosition : undefined,
    }, '', nextUrl)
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
  useScheduleSelections(date, leagueId)
  const change = (patch) => setFilters({ ...filters, ...(patch.date ? {fromTime:null,toTime:null}:{}), ...patch })
  const back = filters ? url(filters) : '/'
  useEffect(() => {
    if (!state.data || state.key !== back || state.loading) return
    const saved = pendingReturn?.url === back ? pendingReturn.position : history.state?.footballPosition
    if (!saved) return
    const frame = requestAnimationFrame(() => {
      restorePosition(saved)
      history.replaceState({ ...history.state, footballPosition: null }, '')
      pendingReturn = null
    })
    return () => cancelAnimationFrame(frame)
  }, [state, back])
  const { saved, labels, first } = usePriority()
  const matches = state.data || []
  const missing = state.meta?.unconfirmedLeagueIds ?? []
  const retrySchedule = () => {
    rememberPosition({}, 'schedule-results')
    setRetry((n) => n + 1)
  }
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
              {first(leagues, l => saved('leagues', l.id)).map((l) => (
                <option key={l.id} value={l.id}>
                  {saved('leagues', l.id) && '★ Giải yêu thích · '}{l.name}
                </option>
              ))}
            </select>
            {leagueId && <button onClick={() => change({ leagueId: '' })}>Xóa lọc</button>}
          </div>
          {filters.fromTime && <p role="status">Kết quả xác nhận từ {new Date(+filters.fromTime).toLocaleString('vi-VN')} đến {new Date(+filters.toTime).toLocaleString('vi-VN')}. <button onClick={()=>change({date})}>Xem lịch ngày</button></p>}
          <Calendar date={date} change={(date) => change({ date })} />
        </>
      )}
      <div id="schedule-results" />
      <DataState
        {...state}
        onRetry={retrySchedule}
        empty={!matches.length && !missing.length && 'Không có trận phù hợp'}
      >
        {missing.length > 0 && (
          <div role="status" className="panel">
            <p>
              Lịch chưa được xác nhận cho{' '}
              {missing.map((id) => leagues.find((league) => league.id === id)?.name ?? id).join(', ')}
            </p>
            {!state.error && (
              <button type="button" disabled={state.loading} onClick={retrySchedule}>
                Thử lại
              </button>
            )}
          </div>
        )}
        {[true, false].flatMap(priority => leagues.map((league) => {
          const groups = Map.groupBy(
            matches.filter((m) => m.league.id === league.id && Boolean(labels(m).length) === priority),
            (m) => m.seasonId,
          )
          return Array.from(groups, ([seasonId, group]) => {
            const anchor = 'league-' + league.id + '-' + seasonId + (priority ? '-priority' : '')
            const season = league.seasons?.find((s) => s.id === seasonId)
            const playoff = season?.stages.find((stage) =>
              stage.name === 'Relegation Round' && group.every((m) => m.stageId === stage.id),
            )
            return (
              <section className="panel" key={anchor}>
                <h2>
                  <span className="flag" aria-hidden>
                    {league.country === 'Việt Nam' ? '★' : '⚽'}
                  </span>
                  <Link
                    id={anchor}
                    href={'/leagues/' + league.id + '?seasonId=' + seasonId + (playoff ? '&stageId=' + playoff.id : '')}
                    title="Xem bảng xếp hạng"
                    onClick={() => rememberPosition({}, anchor)}
                  >
                    {league.name}{playoff && ' · Vòng trụ hạng'}
                    {groups.size > 1 && ' · ' + (season?.label ?? seasonId)}{' '}
                    <span aria-hidden="true">›</span>
                  </Link>
                  <small>{group.length} trận</small>
                </h2>
                {group.map((m) => (
                  <MatchCard
                    key={m.id}
                    match={m}
                    mode={state.meta.mode}
                    href={'/matches/' + m.id + '?from=' + encodeURIComponent(back)}
                    onOpen={() => {
                      pendingReturn = { url: back, position: rememberPosition({}, 'match-' + m.id) }
                    }}
                  />
                ))}
              </section>
            )
          })
        }))}
      </DataState>
      {state.meta?.mode === 'DEMO' && !matches.length && date !== '2026-12-28' && (
        <button onClick={() => change({ date: '2026-12-28' })}>Xem lịch mẫu 28/12/2026</button>
      )}
    </Shell>
  )
}
