'use client'
import { createContext, useContext, useEffect, useState, useRef } from 'react'
import { useRouter } from 'next/navigation'
import Shell, { Hero } from '../../components/Shell'
import { getData } from '../../lib/api'
import { acceptSnapshot, warning } from '../../lib/simulation'

const Simulation = createContext(null)
export const useSimulation = () => useContext(Simulation)

export default function SimulationLayout({ children }) {
  const router = useRouter()
  const [back, setBack] = useState('/')
  const [run, setRun] = useState(null)
  const [live, setLive] = useState(false)
  const [expired, setExpired] = useState(false)
  const [now, setNow] = useState(0)
  const retry = useRef(null)
  const listPosition = useRef(null)
  const activeRun = useRef(null)
  const meta = run?.snapshot?.meta
  const finished = meta?.finished
  const { runId, scenarioId, version, started, durationSeconds } = run ?? {}
  useEffect(() => {
    const from = new URLSearchParams(location.search).get('from')
    if (from?.startsWith('/?')) setBack(from)
  }, [])

  function start({ scenarioId, version, durationSeconds, name }) {
    const started = Date.now()
    setNow(started)
    setExpired(false)
    const runId = crypto.randomUUID()
    activeRun.current = runId
    listPosition.current = null
    setRun({ scenarioId, version, durationSeconds, name, started, runId })
    setLive(false)
  }

  useEffect(() => {
    if (!runId || finished) return
    const requests = new Set()
    let latestRequest = 0
    let closed = false
    function update(patch) {
      setRun((last) =>
        last?.runId === runId && !last.snapshot?.meta.finished ? { ...last, ...patch } : last,
      )
    }
    function offline() {
      for (const request of requests) request.abort()
      update({ offline: true })
    }
    async function poll() {
      if (!navigator.onLine) return offline()
      const requestId = ++latestRequest
      const controller = new AbortController()
      requests.add(controller)
      const elapsedSeconds = Math.min(
        durationSeconds,
        Math.max(0, Math.floor((Date.now() - started) / 1000)),
      )
      try {
        const data = await getData(
          'simulations/' + scenarioId + '/snapshot',
          { version, runId, elapsedSeconds },
          controller.signal,
        )
        if (!closed && !controller.signal.aborted) setRun((last) => acceptSnapshot(last, data))
      } catch (error) {
        // A late failure cannot invalidate a newer poll or a restarted scenario.
        if (
          closed ||
          controller.signal.aborted ||
          requestId !== latestRequest ||
          activeRun.current !== runId
        )
          return
        if (error.code === 'SCENARIO_VERSION') {
          setExpired(true)
          setRun(null)
          router.replace('/simulations')
        } else if (error.code) update({ error: error.message })
        else update({ offline: true })
      } finally {
        requests.delete(controller)
      }
    }
    retry.current = poll
    poll()
    const timer = setInterval(poll, 10000)
    const clock = setInterval(() => setNow(Date.now()), 1000)
    window.addEventListener('offline', offline)
    window.addEventListener('online', poll)
    return () => {
      closed = true
      clearInterval(timer)
      clearInterval(clock)
      for (const request of requests) request.abort()
      window.removeEventListener('offline', offline)
      window.removeEventListener('online', poll)
    }
  }, [runId, scenarioId, version, started, durationSeconds, finished, router])

  const alert = warning(run, now)
  return (
    <Shell sim back={back}>
      <Hero title="Mô phỏng">
        <p>{run ? run.name : 'Chọn kịch bản để theo dõi diễn biến từng trận.'}</p>
        {run && (
          <button className="primary" onClick={() => start(run)}>
            Chạy lại
          </button>
        )}
      </Hero>
      <Simulation.Provider value={{ run, start, live, setLive, listPosition }}>
        {expired && <p role="alert">Phiên bản đã thay đổi. Hãy chọn lại kịch bản.</p>}
        <div data-run={runId} data-revision={meta?.revision}>
          {meta && (
            <p className="stamp">
              {finished ? 'Đã kết thúc' : 'Mô phỏng'} · Cập nhật lúc{' '}
              {new Date(started + meta.confirmedSecond * 1000).toLocaleTimeString('vi-VN')}
            </p>
          )}
          {(alert || run?.error) && (
            <div role="alert">
              {alert || run.error} <button onClick={() => retry.current?.()}>Thử lại</button>
            </div>
          )}
          {run && !meta && !alert && !run.error && <p role="status">Đang tải…</p>}
          {children}
        </div>
      </Simulation.Provider>
    </Shell>
  )
}
