import { initialTheme } from '../lib/theme'
import './style.css'
import './profiles.css'
import './globals.css'
import './account.css'
import AuthProvider from '../components/AuthProvider'

export const metadata = {
  title: 'Scoreboard · Lịch thi đấu và kết quả bóng đá',
}

export default function RootLayout({ children }) {
  return (
    <html lang="vi" data-theme="light" suppressHydrationWarning>
      <head><script dangerouslySetInnerHTML={{__html: initialTheme}} /></head>
      <body><AuthProvider>{children}</AuthProvider></body>
    </html>
  )
}
