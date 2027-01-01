'use client'
import { createContext, useContext, useEffect, useRef, useState, useMemo } from 'react'
import { createPrivateApi } from '../lib/privateApi'
import { rememberAuthContext } from '../lib/navigation'
import { watchSession } from '../lib/sessionGuard'
import AuthDialog from './AuthDialog'

import { bind } from '../lib/push'
import { usePathname } from 'next/navigation'
import { Favorites, createSelections } from '../lib/favorites'

const Auth = createContext(null)

export function AccountActions() {
  const auth = useContext(Auth)
  if (!auth) return null
  const { session, open, logout, notice } = auth
  return (
    <div className="wrap accountActions">
      {notice && <small role="status">{notice}</small>}
      {notice === 'Chưa xác nhận đăng xuất.' && <button onClick={logout}>Thử lại đăng xuất</button>}
      {session && <span>{session.email}</span>}
      <button disabled={session === undefined} onClick={event => open(event, true)}>Yêu thích</button>
      {session ? <button onClick={logout}>Đăng xuất</button> :
        <button disabled={session === undefined} onClick={event => open(event, false)}>Đăng nhập</button>}
    </div>
  )
}

export default function AuthProvider({ children }) {
  const [api] = useState(() => createPrivateApi())
  const [session, setSession] = useState(undefined)
  const [snapshot, setSnapshot] = useState({})
  const path = usePathname()
  const view = session?.viewId
  useEffect(() => {
    if(view) bind(view).catch(()=>setNotice('Chưa liên kết được thông báo. Hãy mở lại Cài đặt.'))
  },[view])
  const guard = useRef(null)
  const uncertain = useRef(null)
  const selections = useMemo(() => view && createSelections(api, view, setSnapshot, () => guard.current.expire(), uncertain), [api, view])
  useEffect(() => {
    if (path !== '/') selections?.load()
  }, [path, selections])
  useEffect(() => () => selections?.cancel(), [selections])
  const [dialog, setDialog] = useState(null)
  const [notice, setNotice] = useState('')
  const restore = useRef(null)
  const pendingFocus = useRef(false)
  useEffect(() => {
    if (pendingFocus.current && !dialog && !snapshot.busy && (!view || snapshot.viewId === view)) {
      pendingFocus.current = false
      requestAnimationFrame(() => restore.current?.())
    }
  }, [dialog, view, snapshot])

  useEffect(() => {
    guard.current = watchSession(api, (data, message = '') => {
      if (data && data.viewId !== uncertain.current) uncertain.current = null
      setSnapshot({})
      setSession(data)
      setNotice(message)
      if (data) setDialog(null)
    })
    return () => guard.current.dispose()
  }, [api])

  function open(event, favorite) {
    if (session) {
      const date = new URLSearchParams(location.search).get('date')
      location.assign('/favorites' + (date ? '?date=' + encodeURIComponent(date) : ''))
      return
    }
    restore.current = rememberAuthContext(event.currentTarget)
    setDialog({ favorite })
  }
  function close() {
    pendingFocus.current = true
    setDialog(null)
  }
  function logout() { return guard.current.logout() }
  return (
    <Auth.Provider value={{ session, open, logout, notice }}>
      <Favorites.Provider value={{
        ...(view && snapshot.viewId === view ? snapshot : { busy: session === undefined || !!view }),
        ...selections, viewId: view, api, expire: () => guard.current.expire(), invite: event => open(event, true),
      }}>
        {children}
      </Favorites.Provider>
      {dialog && <AuthDialog {...dialog} close={close} api={api} onLogin={(data, start) => guard.current.login(data, start)} />}
    </Auth.Provider>
  )
}
