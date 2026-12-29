import { flushSync } from 'react-dom'

const key = 'football-session-change'

// Only a notification crosses tabs. Session identity always comes from the server.
export function announceChange() {
  try { localStorage.setItem(key, crypto.randomUUID()) } catch { /* periodic verification still runs */ }
}

export function watchSession(api, display) {
  let view, version = 0, checkTimer, deadlineTimer, deadline = 0
  let suspended = false
  function stop() {
    version++
    clearTimeout(checkTimer)
    clearTimeout(deadlineTimer)
    view = null
    api.setView(null)
  }
  function hide(reason = '', pending = false) {
    stop()
    display(pending ? undefined : null, reason)
  }
  function expire() {
    hide('Không thể xác nhận phiên. Vui lòng đăng nhập lại.')
  }
  function confirm(data, start) {
    const limit = Math.min(Date.parse(data.expiresAt), start + 30000)
    if (!data.viewId || !(limit > Date.now())) return expire()
    if (view !== data.viewId) {
      stop()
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
      if (version === current) hide(error.status === 401 ? '' : 'Không thể xác nhận phiên.')
    }
  }
  function resume() {
    if (suspended || document.hidden || !navigator.onLine) return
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
    storage: event => { if (event.key === key) resume() },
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
      const previous = view
      if (!previous) return
      hide('', true)
      const current = version
      api.setView(previous)
      try {
        await api.request('auth/logout', 'POST')
        if (version === current) hide()
        announceChange()
      } catch (error) {
        if (version === current) {
          hide('Chưa xác nhận đăng xuất. Hãy kiểm tra lại phiên.')
          check()
        }
      }
    },
    dispose() {
      stop()
      for (const [name, handler] of Object.entries(events)) window.removeEventListener(name, handler)
      document.removeEventListener('visibilitychange', visibility)
    },
  }
}
