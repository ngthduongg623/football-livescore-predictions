'use client'
import { useContext, useEffect, useRef, useState } from 'react'
import Link from 'next/link'
import Shell from '../../components/Shell'
import MatchCard from '../../components/MatchCard'
import FavoriteButton from '../../components/FavoriteButton'
import { Favorites, sameSelections } from '../../lib/favorites'
import { localDay } from '../../lib/time'
import { rememberFavorite, restoreFavorite } from '../../lib/navigation'

function Source({ meta }) {
  if (!meta) return null
  return <p>{meta.mode === 'DEMO' ? 'Dữ liệu mẫu' : 'Dữ liệu thật'} · {meta.stale && 'Bản cũ · '}
    Xác nhận lúc {new Date(meta.confirmedAt).toLocaleString('vi-VN')}</p>
}

function List({ data, viewId, api, expire, load, busy, error }) {
  const [date, setDate] = useState('')
  const state = useContext(Favorites)
  const reconciling = useRef(false)
  const [snapshot, setDay] = useState(null)
  const day = snapshot?.summary === data && snapshot.date === date ? snapshot : null
  const [retry, setRetry] = useState(0)
  const tz = Intl.DateTimeFormat().resolvedOptions().timeZone
  const from = '/favorites?date=' + date
  const detail = id => '/matches/' + id + '?from=' + encodeURIComponent(from)
  const remember = id => () => rememberFavorite(viewId, date, id)

  useEffect(() => {
    const requested = new URLSearchParams(location.search).get('date')
    setDate(/^\d{4}-\d{2}-\d{2}$/.test(requested) ? requested :
      data.meta.mode === 'FREE' ? '2024-08-17' : localDay())
  }, [])
  useEffect(() => {
    if (!date || busy || error) return
    let active = true
    setDay(null)
    api.request('favorites/matches?' + new URLSearchParams({ date, tz }))
      .then(result => {
        if (!active) return
        if (sameSelections(data, result)) {
          reconciling.current = false
          setDay({ ...result, summary: data, date })
        } else if (!reconciling.current) {
          reconciling.current = true
          load()
        } else {
          setDay({ summary: data, date, conflict: true, error: 'Danh sách vừa thay đổi. Hãy tải lại trước khi sửa.' })
        }
      })
      .catch(error => {
        if (!active) return
        if ([401,409].includes(error.status) || error.name === 'AbortError') expire()
        else setDay({ summary: data, date, error: error.message })
      })
    return () => { active = false }
  }, [date, tz, data, api, retry, busy, error, load])
  useEffect(() => {
    if (day?.matches) restoreFavorite(viewId, date)
  }, [day, date, viewId])

  return <Favorites.Provider value={{ ...state, busy: !!(busy || !day || day.conflict) }}>
    <label>Ngày yêu thích <input type="date" value={date} onChange={event => {
      if (!event.target.value) return
      reconciling.current = false
      setDay(null)
      load()
      setDate(event.target.value)
      history.replaceState(history.state, '', '/favorites?date=' + event.target.value)
    }}/></label> · {tz}
    <section className="panel">
      <h2>Trận trong ngày</h2>
      {!day ? <p role="status">Đang tải lịch…</p> : day.error ?
        <p role="alert">{day.error} <button onClick={() => { reconciling.current = false; load(); setRetry(n => n + 1) }}>Thử lại</button></p> :
        <>
          <Source meta={day.meta} />
          {!day.matches.length && <p>Không có trận yêu thích trong ngày.</p>}
          {day.matches.map(match => <div key={match.id}>
            <p>{match.league.name} {match.savedDirectly && '· Đã lưu riêng'}
              {match.savedTeamIds.length > 0 && ' · Theo đội ' + [match.home, match.away]
                .filter(t => match.savedTeamIds.includes(t.id)).map(t => t.name).join(', ')}</p>
            <MatchCard match={match} href={detail(match.id)} mode={day.meta.mode}
              onOpen={remember('match-' + match.id)} />
          </div>)}
        </>}
    </section>
    <h2>Tất cả mục đã lưu</h2>
    <Source meta={data.meta} />
    {['leagues','teams','matches'].map(kind => <section className="panel" key={kind}>
      <h3>{kind === 'teams' ? 'Đội bóng' : kind === 'leagues' ? 'Giải đấu' : 'Trận lưu riêng'}</h3>
      {!data[kind]?.length && <p>Chưa lưu mục nào.</p>}
      {data[kind]?.map(item => <div className="profile-row" key={item.id}>
        {!item.available ? <span>Không còn khả dụng · #{item.id}</span> : kind === 'leagues' ? <Link href={'/leagues/' + item.id}>★ {item.name}</Link> : kind === 'teams' ?
          <Link href={'/teams/' + item.id + '?seasonId=' + item.seasonId}>
            {item.name} · {item.leagueName} · {item.seasonLabel}
          </Link> :
          <Link href={detail(item.id)} id={'saved-' + item.id} onClick={remember('saved-' + item.id)}>
            {item.home.name} – {item.away.name} · {item.kickoffAt ?
              new Date(item.kickoffAt).toLocaleString('vi-VN') : item.scheduledDate + ' · Chưa rõ giờ'}
          </Link>}
        <FavoriteButton kind={kind} id={item.id} />
      </div>)}
    </section>)}
  </Favorites.Provider>
}

export default function Page() {
  const state = useContext(Favorites)
  return <Shell>
    <h1>Yêu thích</h1>
    {state?.viewId && state.data?.viewId === state.viewId ? <List key={state.viewId} {...state} /> :
      state?.busy ? <p role="status">Đang tải…</p> :
      !state?.viewId && <button onClick={state?.invite}>Đăng nhập để xem yêu thích</button>}
  </Shell>
}
