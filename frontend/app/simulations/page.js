'use client'
import { useEffect, useState } from 'react'
import { useSimulation } from './layout'
import { getData, createLatestRequest } from '../../lib/api'
import { activeMatch } from '../../lib/simulation'
import { rememberPosition, restorePosition } from '../../lib/navigation'
import MatchCard from '../../components/MatchCard'
import DataState from '../../components/DataState'

function Picker({ start }) {
  const [state, setState] = useState({ loading: true })
  const [selected, select] = useState('')
  const [retry, setRetry] = useState(0)
  useEffect(() => {
    const load = createLatestRequest(
      ({ data }) => {
        setState({ data })
        select(data[0]?.scenarioId || '')
      },
      (error) => setState({ error }),
    )
    setState({ loading: true })
    load((signal) => getData('simulations', {}, signal))
    return load.cancel
  }, [retry])
  const scenario = state.data?.find((item) => item.scenarioId === selected)
  return (
    <section className="panel picker">
      <h2>Chọn kịch bản</h2>
      <DataState
        {...state}
        empty={!state.data?.length && 'Chưa có kịch bản'}
        onRetry={() => setRetry((n) => n + 1)}
      >
        {state.data?.map((item) => (
          <label key={item.scenarioId}>
            <input
              type="radio"
              name="scenario"
              checked={selected === item.scenarioId}
              onChange={() => select(item.scenarioId)}
            />
            {item.name} · {item.durationSeconds} giây
          </label>
        ))}
        <button className="primary" disabled={!scenario} onClick={() => start(scenario)}>
          Bắt đầu
        </button>
      </DataState>
    </section>
  )
}

export default function Simulations() {
  const { run, start, live, setLive, listPosition } = useSimulation()
  const ready = !!run?.snapshot
  useEffect(() => {
    if (!ready) return
    // The explicit return link creates a fresh history entry. Both paths share the layout.
    const position = listPosition.current
    const frame = requestAnimationFrame(() => {
      if (position) restorePosition(position)
      else window.scrollTo(0, 0)
    })
    return () => cancelAnimationFrame(frame)
  }, [ready, listPosition, run?.runId])
  if (!run) return <Picker start={start} />
  if (!ready) return null
  const matches = run.snapshot.data.filter((match) => !live || activeMatch(match))
  return (
    <>
      <div className="toolbar">
        <button aria-pressed={!live} onClick={() => setLive(false)}>
          Tất cả
        </button>
        <button aria-pressed={live} onClick={() => setLive(true)}>
          Đang diễn ra
        </button>
      </div>
      <section className="panel">
        <h2>
          Danh sách trận <small>{matches.length} trận</small>
        </h2>
        {!matches.length && <p role="status">Không có trận phù hợp</p>}
        {matches.map((match) => (
          <MatchCard
            match={match}
            key={match.id}
            mode="SIMULATION"
            href={'/simulations/' + match.id}
            onOpen={() => {
              listPosition.current = rememberPosition({}, 'match-' + match.id)
            }}
          />
        ))}
      </section>
    </>
  )
}
