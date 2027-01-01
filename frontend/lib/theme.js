export const themeKey = 'football-theme'

// Executed synchronously in the document head, before the first paint.
export const initialTheme = `try {
  document.documentElement.dataset.theme = localStorage.getItem('${themeKey}') === 'dark' ? 'dark' : 'light'
} catch { document.documentElement.dataset.theme = 'light' }`

export function saveTheme(value) {
  localStorage.setItem(themeKey, value)
  document.documentElement.dataset.theme = value
}
