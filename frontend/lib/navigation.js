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
