import './style.css'
import './profiles.css'
import './globals.css'

export const metadata = {
  title: 'Lịch thi đấu và kết quả bóng đá',
}

export default function RootLayout({ children }) {
  return (
    <html lang="vi">
      <body>{children}</body>
    </html>
  )
}
