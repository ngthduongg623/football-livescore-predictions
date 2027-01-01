'use client'
import { useEffect, useRef } from 'react'

export default function DataState({ loading, error, meta, empty, onRetry, children }) {
  const confirmed = meta?.confirmedAt && new Date(meta.confirmedAt)
  const region = useRef(null)
  const retried = useRef(false)
  useEffect(() => {
    if (loading || !retried.current) return
    retried.current = false
    const node = region.current
    if (document.activeElement === document.body || node.contains(document.activeElement)) {
      const target = node.querySelector('[role="alert"] button, a[href], button:enabled, select') ?? node
      target.focus()
    }
  }, [loading, error])
  return (
    <section ref={region} tabIndex={-1} aria-busy={Boolean(loading)}>
      {meta?.mode === 'DEMO' && <strong>Dữ liệu mẫu</strong>}
      {meta?.mode === 'SIMULATION' && <strong>Mô phỏng</strong>}
      {confirmed && (
        <p>
          Cập nhật lúc <time dateTime={meta.confirmedAt}>{confirmed.toLocaleString('vi-VN')}</time>
        </p>
      )}
      {(meta?.stale || (confirmed && (error || (meta.mode === 'REAL' && Date.now() - confirmed.getTime() > 120000)))) && <p role="status">Dữ liệu có thể đã cũ</p>}
      {loading && <p role="status">Đang tải…</p>}
      {error && (
        <div role="alert">
          <p>{error.message}</p>
          {error.code === 'DATA_UNAVAILABLE' && (
            <p>Chưa có bản dữ liệu đã xác nhận. Hãy kiểm tra quyền truy cập mùa và trạng thái đồng bộ.</p>
          )}
          {error.supportedRanges?.map((range) => (
            <p key={range.from}>
              {range.from} – {range.to}
            </p>
          ))}
          {error.retryable && onRetry && (
            <button
              type="button"
              disabled={loading}
              onClick={() => {
                retried.current = true
                onRetry()
              }}
            >
              Thử lại
            </button>
          )}
        </div>
      )}
      {!loading && !error && empty && <p role="status">{empty}</p>}
      {!empty && children}
    </section>
  )
}
