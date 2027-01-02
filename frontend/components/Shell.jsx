'use client'
import { usePathname } from 'next/navigation'
import { useInbox } from '../lib/notifications'
import Link from 'next/link'
import { AccountActions } from './AuthProvider'
import { useContext, useEffect, useState } from 'react'

import { Favorites } from '../lib/favorites'

export function Ball() {
  return (
    <svg viewBox="0 0 64 64" aria-hidden="true" fill="currentColor">
      <circle cx="32" cy="32" r="30" />
      <g fill="#0b181d" stroke="#0b181d" strokeWidth="2" strokeLinejoin="round">
        <path d="M31 19 44 28 39 43 23 43 18 28Z M20 7 31 12 43 7Q31 2 20 7 M5 26 13 23 15 12Q6 19 5 26 M59 26 51 23 49 12Q58 19 59 26 M10 49 19 51 22 58Q13 55 10 49 M54 49 45 51 42 58Q51 55 54 49" />
        <path d="M31 12V21M13 23 20 29M44 28 51 23M23 43 19 51M39 43 45 51" />
      </g>
    </svg>
  )
}

function Bell() {
  const { viewId } = useContext(Favorites) ?? {}
  const { unreadCount } = useInbox(true)
  if (!viewId) return null
  return <Link className="noticeBell" href="/notifications" aria-label={unreadCount == null ? 'Thông báo' : 'Thông báo, ' + unreadCount + ' chưa đọc'}>
    <span aria-hidden="true">🔔<span className="noticeTitle"> Thông báo</span>{unreadCount > 0 && <b>{unreadCount}</b>}</span>
  </Link>
}

export default function Shell({ sim = false, back = '/', zone, children }) {
  const favorites = useContext(Favorites)
  const path = usePathname()
  const [calendar,setCalendar]=useState('/')
  useEffect(()=>{
    if(path==='/settings'){
      try{
        const previous=sessionStorage.getItem('calendar-return')
        if(/^\/\?date=\d{4}-\d{2}-\d{2}(&leagueId=\d+)?$/.test(previous))setCalendar(previous)
      }catch{}
    }
  },[path])
  const [mode, setMode] = useState('')
  useEffect(() => {
    if (!sim) fetch('/api/v1/health').then(r => r.json()).then(x => setMode(x.mode)).catch(() => {})
  }, [sim])
  return (
    <>
      <a
        href="#main"
        className="skip-link"
        onClick={(event) => {
          // Changing the fragment would trigger the schedule's history listener.
          event.preventDefault()
          document.getElementById('main')?.focus()
        }}
      >
        Đến nội dung chính
      </a>
      <header>
        <div className="wrap bar">
          <Link href={back} className="brand">
            <Ball />
            Scoreboard
          </Link>
          <nav><Bell />
            <Link href="/search" aria-current={path === '/search' ? 'page' : undefined}>
              Tìm kiếm
            </Link>
            <Link href={path==='/settings'?calendar:back} aria-current={path === '/' ? 'page' : undefined}>
              Lịch thi đấu
            </Link>
            <Link
              href={sim ? '/simulations' : '/simulations?from=' + encodeURIComponent(back)}
              aria-current={sim ? 'page' : undefined}
            >
              Mô phỏng
            </Link>
            <Link href="/settings" onClick={()=>{
              if(path==='/')try{sessionStorage.setItem('calendar-return',location.pathname+location.search)}catch{}
            }} aria-current={path === '/settings' ? 'page' : undefined}>
              Cài đặt
            </Link>
          </nav>
          {zone && (
            <span className="zone">
              <svg
                viewBox="0 0 24 24"
                width="16"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                aria-hidden
              >
                <circle cx="12" cy="12" r="9" />
                <path d="M12 6v6l4 2" />
              </svg>
              {zone}
            </span>
          )}
        </div>
        <AccountActions />
      </header>
      <main className="wrap" id="main" tabIndex={-1}>
        {!sim && mode === 'FREE' && (
          <aside className="panel" style={{ padding: '1rem' }}>
            <strong>Dữ liệu thật · Free · 2023/24 và 2024/25</strong>
            <p>Lịch sử giải đấu. Chỉ một số trận có diễn biến và thống kê. Chưa có đội hình đầy đủ.</p>
            <a href="/?date=2023-08-12">Mùa 2023/24</a> · <a href="/?date=2024-08-17">Mùa 2024/25</a>
          </aside>
        )}
        {!sim && mode === 'REAL' && <strong>Dữ liệu thật</strong>}
        {favorites?.error && <aside className="panel" role="alert">
          {favorites.error} <button disabled={favorites.busy} onClick={() => favorites.load(true)}>Tải lại yêu thích</button>
        </aside>}
        {children}
      </main>
    </>
  )
}

export function Hero({ title, children }) {
  return (
    <section className="hero">
      <div className="pitch" aria-hidden>
        <i />
        <span>
          <Ball />
        </span>
      </div>
      <div className="heroCopy">
        <h1>{title}</h1>
        {children}
      </div>
    </section>
  )
}
