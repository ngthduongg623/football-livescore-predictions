import './style.css'
import './profiles.css'
import './globals.css'
import './account.css'
import AuthProvider from '../components/AuthProvider'

export const metadata = {
  title: 'Lịch thi đấu và kết quả bóng đá',
}

export default function RootLayout({ children }) {
  return (
    <html lang="vi">
      <body><AuthProvider>{children}</AuthProvider></body>
    </html>
  )
}
