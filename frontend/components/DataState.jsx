'use client'

export default function DataState({ loading, error, meta, empty, onRetry, children }) {
  const confirmed = meta?.confirmedAt && new Date(meta.confirmedAt)
  return (
    <section aria-busy={Boolean(loading)}>
      {meta?.mode === 'DEMO' && <strong>Dữ liệu mẫu</strong>}
      {meta?.mode === 'SIMULATION' && <strong>Mô phỏng</strong>}
      {confirmed && (
        <p>Cập nhật lúc <time dateTime={meta.confirmedAt}>
          {confirmed.toLocaleString('vi-VN')}
        </time></p>
      )}
      {meta?.stale && <p role="status">Dữ liệu có thể đã cũ</p>}
      {loading && <p role="status">Đang tải…</p>}
      {error && (
        <div role="alert">
          <p>{error.message}</p>
          {error.supportedRanges?.map(range => (
            <p key={range.from}>{range.from} – {range.to}</p>
          ))}
          {error.retryable && onRetry && (
            <button type="button" disabled={loading} onClick={onRetry}>Thử lại</button>
          )}
        </div>
      )}
      {!loading && !error && empty && <p role="status">{empty}</p>}
      {!empty && children}
    </section>
  )
}
