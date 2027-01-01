'use client'
import { useEffect, useState } from 'react'

export default function EventPreferences({ account }) {
  const [items, setItems] = useState([])
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [retry, setRetry] = useState(0)
  function fail(e) {
    if (e.status === 401 || e.name === 'AbortError' || (e.status === 409 && e.code !== 'VERSION_CONFLICT')) account.expire()
    else setError(e.message)
  }
  useEffect(() => {
    let active = true
    setError('')
    account.api.request('notifications/preferences').then(result => {
      if (active) setItems(result.items)
    }).catch(e => { if (active) fail(e) })
    return () => { active = false }
  }, [retry, account.api])
  async function toggle(item) {
    setBusy(true)
    try {
      await account.api.request('notifications/preferences/' + item.kind, 'PUT',
        { enabled: !item.enabled, version: item.version })
      setItems(all => all.map(row => row === item ? {...row, enabled: !row.enabled, version: row.version + 1} : row))
    } catch (e) { fail(e) }
    finally { setBusy(false) }
  }
  return <>
    <p>Áp dụng cho Thông báo và tin đẩy trên mọi thiết bị của tài khoản. Bật lại chỉ nhận sự kiện mới.</p>
    {error && <p role="alert">{error} <button onClick={() => setRetry(n => n+1)}>Tải lại</button></p>}
    {!items.length && !error && <p>Đang tải…</p>}
    {items.map(item => <p key={item.kind}><label>
      <input type="checkbox" role="switch" checked={item.enabled} disabled={busy || !!error} onChange={() => toggle(item)} /> {item.label}
    </label> <small>{{UNVERIFIED:'Nguồn chưa xác nhận',ARCHIVE_ONLY:'Chỉ có dữ liệu lưu trữ',SAMPLE:'Dữ liệu mẫu',CONDITIONAL:'Tùy độ phủ nguồn'}[item.coverage]}</small></p>)}
  </>
}
