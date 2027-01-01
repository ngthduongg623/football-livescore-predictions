'use client'

import { Suspense, useEffect, useState } from 'react'
import { useParams, useRouter, useSearchParams } from 'next/navigation'
import { createLatestRequest, getData } from '../../../lib/api'
import FavoriteButton from '../../../components/FavoriteButton'
import Shell, { Hero } from '../../../components/Shell'
import DataState from '../../../components/DataState'
import StandingsTable, { stageLabel } from '../../../components/StandingsTable'

function useResults(path, query = '') {
  const [attempt, retry] = useState(0)
  const [result, setResult] = useState({})
  useEffect(() => {
    const load = createLatestRequest(setResult, (error) => setResult({ error }))
    load((signal) => getData(path, Object.fromEntries(new URLSearchParams(query)), signal))
    return load.cancel
  }, [path, query, attempt])
  return {
    ...result,
    loading: !result.data && !result.error,
    onRetry: () => {
      setResult({})
      retry((n) => n + 1)
    },
  }
}

function Results({ league, season, stage, query }) {
  const result = useResults('leagues/' + league.id + '/standings', query)
  return (
    <DataState loading={result.loading} error={result.error} onRetry={result.onRetry}>
      {result.data && (
        <StandingsTable
          league={league}
          season={season}
          stage={stage}
          data={result.data}
          meta={result.meta}
        />
      )}
    </DataState>
  )
}

function Filter({ label, items, value, onChange }) {
  return (
    <label>
      {label}
      <select aria-label={label} value={value} onChange={(e) => onChange(e.target.value)}>
        {items.map((item) => (
          <option key={item.id} value={item.id}>
            {item.groupCode ? stageLabel(item) : (item.label ?? item.name)}
          </option>
        ))}
      </select>
    </label>
  )
}

function Selection({ league, leagues }) {
  const router = useRouter()
  const params = useSearchParams()
  const season =
    league.seasons.find((s) => s.id === params.get('seasonId')) ??
    league.seasons.find((s) => s.current) ??
    league.seasons[0]
  const stages = [...(season?.stages ?? [])].sort(
    (a, b) => Number(b.hasTable) - Number(a.hasTable) || a.groupCode.localeCompare(b.groupCode),
  )
  const stage = stages.find((g) => g.id === params.get('stageId')) ?? stages[0]
  const query = stage ? new URLSearchParams({ seasonId: season.id, stageId: stage.id }).toString() : ''
  useEffect(() => {
    if (query && location.search !== '?' + query) window.history.replaceState(null, '', '?' + query)
  }, [query, params])
  if (!stage) return <p>Chưa có giai đoạn thi đấu.</p>
  return (
    <>
      <div className="rank-filters">
        <Filter
          label="Giải đấu"
          items={leagues}
          value={league.id}
          onChange={(id) => router.push('/leagues/' + id)}
        />
        <Filter
          label="Mùa giải"
          items={league.seasons}
          value={season.id}
          onChange={(id) => window.history.replaceState(null, '', '?seasonId=' + id)}
        />
        <Filter
          label="Bảng đấu"
          items={stages}
          value={stage.id}
          onChange={(id) =>
            window.history.replaceState(null, '', '?seasonId=' + season.id + '&stageId=' + id)
          }
        />
      </div>
      <Results key={league.id + ':' + query} {...{ league, season, stage, query }} />
    </>
  )
}

export default function Page() {
  const { leagueId } = useParams()
  const catalog = useResults('leagues')
  const league = catalog.data?.find((item) => item.id === leagueId)
  return (
    <Shell>
      <Hero title="Bảng xếp hạng" />
      <DataState
        {...catalog}
        meta={{ mode: catalog.meta?.mode }}
        empty={!league && 'Không tìm thấy giải đấu.'}
      >
        <Suspense fallback={<p>Đang tải…</p>}>
          {league && <FavoriteButton kind="leagues" id={league.id} />}
          {league && <Selection league={league} leagues={catalog.data} />}
        </Suspense>
      </DataState>
    </Shell>
  )
}
