let favoritePosition

export function favoriteReturn(from) {
  return /^\/favorites\?date=\d{4}-\d{2}-\d{2}$/.test(from)
}

export function rememberFavorite(viewId, date, elementId) {
  const offset = document.getElementById(elementId)?.getBoundingClientRect().top ?? 0
  favoritePosition = { viewId, date, elementId, offset }
}

export function restoreFavorite(viewId, date) {
  const position = favoritePosition
  favoritePosition = undefined
  if (position?.viewId === viewId && position.date === date) restorePosition(position)
}

// The dialog never navigates away. Ignore return URLs supplied by third parties.
export function rememberAuthContext(trigger) {
  const path = location.pathname + location.search
  const y = window.scrollY
  return () => {
    if (location.pathname + location.search !== path) return
    const target = trigger.isConnected ? trigger : document.querySelector('.accountActions button:last-child')
    target?.focus({ preventScroll: true })
    window.scrollTo(0, y)
  }
}

export function rememberPosition(filters, elementId) {
  const url = new URL(location.href)
  for (const [name, value] of Object.entries(filters)) {
    if (value == null || value === '') url.searchParams.delete(name)
    else url.searchParams.set(name, value)
  }
  const offset = document.getElementById(elementId)?.getBoundingClientRect().top ?? 0
  const position = { elementId, offset }
  history.replaceState({ ...history.state, footballPosition: position }, '', url)
  return position
}

// Call once the filtered list is rendered after returning from a detail page.
export function restorePosition(position = history.state?.footballPosition) {
  if (!position) return
  const row = document.getElementById(position.elementId)
  if (row) {
    row.focus({ preventScroll: true })
    window.scrollBy(0, row.getBoundingClientRect().top - position.offset)
  } else {
    document.getElementById('main')?.focus({ preventScroll: true })
    window.scrollTo(0, 0)
  }
}

let inboxPosition
export function rememberInbox(viewId, elementId, count) {
  inboxPosition = { viewId, elementId, pages: Math.ceil(count / 20), offset: document.getElementById(elementId)?.getBoundingClientRect().top ?? 0 }
}
export function inboxPages(viewId) {
  return inboxPosition?.viewId === viewId ? inboxPosition?.pages || 1 : 1
}
export function restoreInbox(viewId) {
  if (inboxPosition?.viewId === viewId) restorePosition(inboxPosition)
  inboxPosition = undefined
}
export function clearInboxPosition() { inboxPosition = undefined }
