import { clearNotifications } from './push'
import { clearInboxPosition } from './navigation'
import { flushSync } from 'react-dom'

const key = 'football-session-change'

// Only a notification crosses tabs. Session identity always comes from the server.
export function announceChange() {
  try { localStorage.setItem(key, crypto.randomUUID()) } catch { /* periodic verification still runs */ }
}

export function watchSession(api, display) {
  let view, version = 0, checkTimer, deadlineTimer, deadline = 0
  let suspended = false, changedDuringLogout = false
  let pendingLogout, sending = false, disposed = false
  function retryNotice() {
    hide('Chưa xác nhận đăng xuất.', true)
  }
  function stop() {
    version++
    clearTimeout(checkTimer)
    clearTimeout(deadlineTimer)
    view = null
    api.setView(null)
  }
  function hide(reason = '', pending = false) {
    stop()
    if (!pending) { clearInboxPosition(); clearNotifications() }
    display(pending ? undefined : null, reason)
  }
  function expire() {
    hide('Không thể xác nhận phiên. Vui lòng đăng nhập lại.')
  }
  function confirm(data, start) {
    const limit = Math.min(Date.parse(data.expiresAt), start + 30000)
    if (!data.viewId || !(limit > Date.now())) return expire()
    if (pendingLogout === data.viewId) return retryNotice()
    pendingLogout = null
    if (view !== data.viewId) {
      stop()
      clearNotifications()
      view = data.viewId
      api.setView(view)
      display(data)
    }
    // Polling the same session must not trigger a favorites fetch.
    deadline = limit
    clearTimeout(deadlineTimer)
    clearTimeout(checkTimer)
    deadlineTimer = setTimeout(expire, limit - Date.now())
    checkTimer = setTimeout(check, Math.max(0, start + 20000 - Date.now()))
  }
  async function check() {
    const start = Date.now()
    if (view && start >= deadline) return expire()
    const current = ++version
    if (!view) deadlineTimer = setTimeout(expire, 30000)
    try {
      const result = await api.request('auth/session')
      if (version !== current) return
      if (view && Date.now() >= deadline) return expire()
      confirm(result, start)
    } catch (error) {
      if (version !== current) return
      if (error.status === 401) pendingLogout = null
      if (pendingLogout) return retryNotice()
      hide(error.status === 401 ? '' : 'Không thể xác nhận phiên.')
    }
  }
  function resume() {
    if (sending || suspended || document.hidden || !navigator.onLine) return
    flushSync(() => hide('', true))
    check()
  }
  function leave() {
    suspended = true
    flushSync(() => hide('', true))
  }
  const events = {
    pagehide: leave,
    pageshow: () => { if (suspended) { suspended = false; resume() } },
    storage: event => {
      if (event.key !== key) return
      if (sending) changedDuringLogout = true
      else resume()
    },
    offline: () => flushSync(() => hide('Mất mạng. Đã ẩn dữ liệu riêng.')),
    online: resume,
  }
  function visibility() {
    if (document.hidden) flushSync(() => hide('', true))
    else resume()
  }
  for (const [name, handler] of Object.entries(events)) window.addEventListener(name, handler)
  document.addEventListener('visibilitychange', visibility)
  if (!document.hidden && navigator.onLine) check()
  else hide(navigator.onLine ? '' : 'Mất mạng. Đã ẩn dữ liệu riêng.')
  return {
    login(data, start) {
      confirm(data, start)
      announceChange()
    },
    expire,
    async logout() {
      if (sending || !(view || pendingLogout)) return
      pendingLogout ??= view
      sending = true
      hide('', true)
      // The logout has its own lifetime, independent of page reads.
      const client = api.isolated()
      client.setView(pendingLogout)
      const timeout = setTimeout(() => client.setView(null), 15000)
      try {
        await client.request('auth/logout', 'POST')
        pendingLogout = null
        announceChange()
        if (!disposed) hide()
      } catch (error) {
        if (!disposed) {
          retryNotice()
          if ([401,409].includes(error.status)) check()
        }
      } finally {
        clearTimeout(timeout)
        sending = false
        if (changedDuringLogout && !disposed) {
          changedDuringLogout = false
          resume()
        }
      }
    },
    dispose() {
      disposed = true
      stop()
      for (const [name, handler] of Object.entries(events)) window.removeEventListener(name, handler)
      document.removeEventListener('visibilitychange', visibility)
    },
  }
}
