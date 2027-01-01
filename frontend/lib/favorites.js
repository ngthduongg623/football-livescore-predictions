import { createContext, useContext, useEffect } from 'react'

export const Favorites = createContext(null)

// The day and its complete membership sets come from one repeatable-read transaction.
export function sameSelections(summary, day) {
  function equal(items, ids) {
    if (!Array.isArray(ids) || items.length !== ids.length) return false
    const members = new Set(ids)
    return members.size === items.length && items.every(item => members.has(item.id))
  }
  return summary.viewId === day.viewId && equal(summary.teams, day.teamIds) &&
    equal(summary.matches, day.matchIds) && equal(summary.leagues ?? [], day.leagueIds ?? [])
}

export function useScheduleSelections(date, league) {
  const load = useContext(Favorites)?.load
  useEffect(() => {
    if (date) load?.()
  }, [load, date, league])
}

export function createSelections(api, viewId, publish, expire, uncertain = {}) {
  let cancelled = false
  let data, writing = false, error = '', sequence = 0
  const show = busy => publish({ data, viewId, error, busy })
  function fail(reason, message) {
    if ([401,409].includes(reason.status) || reason.name === 'AbortError') return expire()
    error = message
    show(false)
  }
  async function load(manual = false) {
    if (uncertain.current === viewId && !manual && !data) {
      error = 'Chưa xác nhận thay đổi. Hãy tải lại trước khi thử lại.'
      show(false)
      return
    }
    if (writing) return
    cancelled = false
    const current = ++sequence
    show(true)
    try {
      const result = await api.request('favorites')
      if (current !== sequence) return
      if (result.viewId !== viewId) return expire()
      uncertain.current = null
      data = result
      error = ''
      show(false)
    } catch (reason) {
      if (current === sequence) fail(reason, error || 'Không tải được yêu thích. Vui lòng tải lại.')
    }
  }
  async function change(kind, id, saved) {
    if (cancelled || !data || writing || error) return
    if (!navigator.onLine) {
      error = 'Mất mạng. Chưa gửi thay đổi. Hãy tải lại khi có mạng.'
      show(false)
      return
    }
    const current = ++sequence
    writing = true
    uncertain.current = viewId
    show(true)
    try {
      await api.request('favorites/' + kind + '/' + id, saved ? 'DELETE' : 'PUT')
      if (current !== sequence) return
      writing = false
      uncertain.current = null
      await load()
    } catch (reason) {
      writing = false
      if (current === sequence) fail(reason, 'Chưa xác nhận thay đổi. Hãy tải lại trước khi thử lại.')
    }
  }
  return { load, change, cancel: () => { cancelled = true; sequence++; data = undefined } }
}

export function usePriority() {
  const data = useContext(Favorites)?.data
  const saved = (kind, id) => !!data?.[kind]?.some(item => item.id === id)
  const labels = match => [
    saved('matches', match.id) && 'Trận yêu thích',
    [match.home, match.away].some(t => saved('teams', t.id)) && 'Đội yêu thích',
    saved('leagues', match.league?.id) && 'Giải yêu thích',
  ].filter(Boolean)
  const first = (items, predicate) => [...items.filter(predicate), ...items.filter(x => !predicate(x))]
  return { saved, labels, first }
}
