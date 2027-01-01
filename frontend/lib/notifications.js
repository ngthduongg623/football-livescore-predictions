'use client'
import { useContext, useEffect, useRef, useState } from 'react'
import { inboxPages } from './navigation'
import { Favorites } from './favorites'

export function useRefresh(refresh) {
  const fn = useRef(refresh)
  fn.current = refresh
  useEffect(() => {
    const tick = () => { if (!document.hidden && navigator.onLine) fn.current() }
    const timer = setInterval(tick, 10000)
    window.addEventListener('online', tick)
    document.addEventListener('visibilitychange', tick)
    return () => {
      clearInterval(timer)
      window.removeEventListener('online', tick)
      document.removeEventListener('visibilitychange', tick)
    }
  }, [])
}

export function useInbox(bell = false) {
  const { api, viewId, expire } = useContext(Favorites) ?? {}
  const [state, set] = useState({})
  const generation = useRef(0)
  const current = viewId && state.viewId === viewId ? state : {}
  const depth = useRef(1)
  async function load(more = false) {
    if (!viewId) return
    const version = ++generation.current
    const pages = depth.current + Number(more)
    try {
      let result = await api.request('notifications?limit=' + (bell ? 1 : 20))
      let items = result.items ?? []
      for (let i=1; i<pages && result.nextCursor; i++) {
        const page = await api.request('notifications?before=' + encodeURIComponent(result.nextCursor))
        items = items.concat(page.items)
        result = { ...result, nextCursor: page.nextCursor }
      }
      if (version === generation.current) {
        depth.current = pages
        const skew = (Date.parse(result.meta?.serverTime) || Date.now()) - Date.now()
        set({ ...result, items, skew, offline: !navigator.onLine })
      }
    } catch (error) {
      if (version !== generation.current) return
      if ([401,409].includes(error.status) || error.name === 'AbortError') expire()
      else set(old => ({ ...old, viewId, error: error.message, offline: true }))
    }
  }
  useEffect(() => {
    depth.current = bell ? 1 : inboxPages(viewId)
    set({})
    load()
    function update() { load() }
    function offline() { set(old => ({...old, offline: true})) }
    window.addEventListener('inbox-change', update)
    window.addEventListener('offline', offline)
    return () => {
      generation.current++
      window.removeEventListener('inbox-change', update)
      window.removeEventListener('offline', offline)
    }
  }, [viewId])
  useRefresh(load)
  useEffect(() => {
    if (!current.items?.length) return
    const now = Date.now() + current.skew
    const deadline = Math.min(Date.parse(current.nextUnreadExpiry) || Infinity, ...current.items.map(i => Date.parse(i.expiresAt)))
    const timer = setTimeout(() => {
      set(old => {
        if (old.viewId !== viewId) return old
        const cutoff = Date.now() + old.skew
        const items = old.items.filter(i => Date.parse(i.expiresAt) > cutoff)
        if (!(Date.parse(old.nextUnreadExpiry) <= cutoff) && items.length === old.items.length) return { ...old, items }
        // The oldest unread item may be outside the loaded pages.
        const complete = old.items.filter(i => !i.readAt).length === old.unreadCount
        return { ...old, items, nextUnreadExpiry: null,
          unreadCount: complete ? items.filter(i => !i.readAt).length : null }
      })
      if (navigator.onLine) load()
    }, Math.min(2147483647, Math.max(100,deadline-now)))
    return () => clearTimeout(timer)
  }, [current.items, current.nextUnreadExpiry, viewId])
  return { ...current, load }
}
