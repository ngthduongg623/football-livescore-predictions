'use client'
import { usePathname } from 'next/navigation'
import Link from 'next/link'

export function Ball() {
  return (
    <svg viewBox="0 0 64 64" aria-hidden="true" fill="currentColor">
      <circle cx="32" cy="32" r="30" />
      <g fill="#0b181d" stroke="#0b181d" strokeWidth="2" strokeLinejoin="round">
        <path d="M31 19 44 28 39 43 23 43 18 28Z M20 7 31 12 43 7Q31 2 20 7 M5 26 13 23 15 12Q6 19 5 26 M59 26 51 23 49 12Q58 19 59 26 M10 49 19 51 22 58Q13 55 10 49 M54 49 45 51 42 58Q51 55 54 49" />
        <path d="M31 12V21M13 23 20 29M44 28 51 23M23 43 19 51M39 43 45 51" />
      </g>
    </svg>
  )
}

export default function Shell({ sim = false, back = '/', zone, children }) {
  const path = usePathname()
  return (
    <>
      <a
        href="#main"
        className="skip-link"
        onClick={(event) => {
          // Changing the fragment would trigger the schedule's history listener.
          event.preventDefault()
          document.getElementById('main')?.focus()
        }}
      >
        Đến nội dung chính
      </a>
      <header>
        <div className="wrap bar">
          <Link href={back} className="brand">
            <Ball />
            Sân Cỏ
          </Link>
          <nav>
            <Link href="/search" aria-current={path === '/search' ? 'page' : undefined}>
              Tìm kiếm
            </Link>
            <Link href={back} aria-current={path === '/' ? 'page' : undefined}>
              Lịch thi đấu
            </Link>
            <Link
              href={sim ? '/simulations' : '/simulations?from=' + encodeURIComponent(back)}
              aria-current={sim ? 'page' : undefined}
            >
              Mô phỏng
            </Link>
          </nav>
          {zone && (
            <span className="zone">
              <svg
                viewBox="0 0 24 24"
                width="16"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                aria-hidden
              >
                <circle cx="12" cy="12" r="9" />
                <path d="M12 6v6l4 2" />
              </svg>
              {zone}
            </span>
          )}
        </div>
      </header>
      <main className="wrap" id="main" tabIndex={-1}>
        {children}
      </main>
    </>
  )
}

export function Hero({ title, children }) {
  return (
    <section className="hero">
      <div className="pitch" aria-hidden>
        <i />
        <span>
          <Ball />
        </span>
      </div>
      <div className="heroCopy">
        <h1>{title}</h1>
        {children}
      </div>
    </section>
  )
}
