'use client'
import { useContext, useEffect, useState, useRef } from 'react'
import { useRouter } from 'next/navigation'
import Shell from '../../components/Shell'
import { Favorites } from '../../lib/favorites'
import { useInbox } from '../../lib/notifications'
import { rememberInbox, restoreInbox } from '../../lib/navigation'

const time = value => new Date(value).toLocaleString('vi-VN')

function Inbox({ account }) {
  const { items, meta, skew, load, offline, error, nextCursor, unreadCount } = useInbox()
  const [failed, setFailed] = useState(null)
  const [busy, setBusy] = useState(false)
  const router = useRouter()
  useEffect(() => { if (items) restoreInbox(account.viewId) }, [!!items])
  const opened=useRef(false)
  useEffect(()=>{
    if(!items || opened.current)return
    const id=new URLSearchParams(location.search).get('open')
    if(!id)return
    const item=items.find(i=>i.id===id)
    if(!item && nextCursor){load(true);return}
    opened.current=true
    history.replaceState(history.state,'','/notifications')
    if(item)open(item)
  },[items])
  async function open(item, operationId) {
    setBusy(true)
    setFailed(null)
    try {
      if (!item) await account.api.request('notifications/read-all', 'PUT', { operationId })
      else if (!item.readAt) await account.api.request('notifications/' + item.id + '/read', 'PUT')
      if (item) {
        rememberInbox(account.viewId, 'notice-' + item.id, items.length)
        router.push('/matches/' + item.fixtureId + '?from=%2Fnotifications')
      }
      window.dispatchEvent(new Event('inbox-change'))
    } catch (e) {
      if ([401,409].includes(e.status) || e.name === 'AbortError') account.expire()
      else if (e.status === 404) load()
      else setFailed({ item, operationId, message: e.message })
    } finally { setBusy(false) }
  }
  return <>
    {meta && <p role="status">{(offline || meta.stale || Date.now()+skew-Date.parse(meta.confirmedAt)>120000) && 'Dữ liệu trễ · '}
      {meta.confirmedAt ? 'Xác nhận lúc ' + time(meta.confirmedAt) : 'Chưa có dữ liệu xác nhận'}</p>}
    {failed ? <p role="alert">{failed.message} <button onClick={() => open(failed.item, failed.operationId)}>Thử lại</button></p> :
      error && <p role="alert">{error} <button onClick={() => load()}>Thử lại</button></p>}
    {!items && !error && <p>Đang tải…</p>}
    {items?.length === 0 && <p>Chưa có thông báo. Hãy lưu trận, đội hoặc giải yêu thích để theo dõi.</p>}
    {items?.length > 0 && <button disabled={busy || !unreadCount || !!failed?.operationId} onClick={() => open(null, crypto.randomUUID())}>Đánh dấu tất cả đã đọc</button>}
    {items?.map(item => {
      const change = item.change
      return <article key={item.id} className="panel" data-inbox={item.id}>
        <small>{item.simulated && 'Dữ liệu mẫu · '}{item.league} · {item.season} {item.stage} {item.round} · {time(item.confirmedAt)}</small>
        <h2>{item.home} – {item.away}</h2>
        <p>{item.label} {change?.home != null && change.home + '–' + change.away}
          {change?.kickoff && ['RESCHEDULED','REMINDER_15'].includes(item.kind) && ' · ' + time(change.kickoff)}</p>
        <strong>{item.readAt ? 'Đã đọc' : 'Chưa đọc'}</strong>{' '}
        <button id={'notice-' + item.id} disabled={busy} onClick={() => open(item)}>Xem trận</button>
      </article>
    })}
    {nextCursor && <button onClick={() => load(true)}>Tải thêm</button>}
  </>
}

export default function Notifications() {
  const account = useContext(Favorites)
  return <Shell><h1>Thông báo</h1>
    {account.viewId ? <Inbox key={account.viewId} account={account}/> :
      account.busy ? <p>Đang xác nhận phiên…</p> : <button onClick={account.invite}>Đăng nhập để xem thông báo</button>}
  </Shell>
}
