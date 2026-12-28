const playing = new Set(['FIRST_HALF', 'HALF_TIME', 'SECOND_HALF', 'EXTRA_TIME', 'PENALTIES'])
export const activeMatch = (match) => playing.has(match.status)

export function acceptSnapshot(run, snapshot) {
  const meta = snapshot?.meta
  const last = run?.snapshot?.meta
  if (
    !run ||
    last?.finished ||
    meta?.mode !== 'SIMULATION' ||
    !Array.isArray(snapshot.data) ||
    meta.runId !== run.runId ||
    meta.version !== run.version ||
    meta.scenarioId !== run.scenarioId ||
    !Number.isInteger(meta.revision) ||
    meta.revision <= (last?.revision ?? -1) ||
    !Number.isInteger(meta.confirmedSecond) ||
    meta.confirmedSecond < (last?.confirmedSecond ?? 0) ||
    meta.confirmedSecond > run.durationSeconds
  )
    return run
  return { ...run, snapshot, offline: false, error: null }
}

export function warning(run, now) {
  if (!run || run.snapshot?.meta.finished) return ''
  const age = Math.floor((now - run.started) / 1000) - (run.snapshot?.meta.confirmedSecond ?? 0)
  return [run.offline && 'Mất kết nối', age > 120 && 'Dữ liệu trễ'].filter(Boolean).join(' · ')
}
