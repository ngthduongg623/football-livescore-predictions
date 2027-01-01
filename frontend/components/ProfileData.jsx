'use client'
import { useEffect, useState } from 'react'
import { getData, createLatestRequest } from '../lib/api'
import DataState from './DataState'
import { rememberPosition, restorePosition } from '../lib/navigation'

// The explicit return link from a match creates a new history entry.
let pendingTeam
export function rememberMatch(url, id, prefix = 'match-') {
  pendingTeam = { url, position: rememberPosition({}, prefix + id) }
}

export default function ProfileData({ path, params, privateApi, children }) {
  const query = new URLSearchParams(params).toString()
  return (
    <Request key={path + '?' + query} path={path} query={query} privateApi={privateApi}>
      {children}
    </Request>
  )
}

function Request({ path, query, privateApi, children }) {
  const [state, setState] = useState({ loading: true })
  const [attempt, retry] = useState(0)
  useEffect(() => {
    const load = createLatestRequest(setState, (error) => setState({ error }))
    load(async signal => {
      if (!privateApi) return getData(path, Object.fromEntries(new URLSearchParams(query)), signal)
      const {meta, ...data} = await privateApi.request(path + '?' + query)
      return {meta, data}
    })
    return load.cancel
  }, [path, query, attempt, privateApi])
  useEffect(() => {
    if (!state.data) return
    const returning = pendingTeam?.url === location.pathname + location.search
    const position = returning ? pendingTeam.position : history.state?.footballPosition
    if (!position) return
    const frame = requestAnimationFrame(() => {
      restorePosition(position)
      if (returning) pendingTeam = null
    })
    return () => cancelAnimationFrame(frame)
  }, [state.data])
  return (
    <DataState
      {...state}
      onRetry={() => {
        setState({ loading: true })
        retry((n) => n + 1)
      }}
    >
      {state.data && children(state.data)}
    </DataState>
  )
}

export function playerUrl(id, season, team) {
  return '/players/' + id + '?seasonId=' + season + '&teamId=' + team
}

export function teamUrl(id, season) {
  return '/teams/' + id + '?seasonId=' + season
}

export function positionName(value) {
  return (
    { Forward: 'Tiền đạo', Midfielder: 'Tiền vệ', Defender: 'Hậu vệ', Goalkeeper: 'Thủ môn' }[value] ??
    value ??
    'Chưa có dữ liệu'
  )
}
