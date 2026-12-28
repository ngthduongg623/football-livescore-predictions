'use client'
import { Suspense, useRef } from 'react'
import Link from 'next/link'
import { useParams, useSearchParams, useRouter } from 'next/navigation'
import ProfileData, { playerUrl, teamUrl, positionName } from '../../../components/ProfileData'
import Shell, { Hero } from '../../../components/Shell'

function Player() {
  const { playerId } = useParams()
  const params = useSearchParams()
  const stageId = params.get('stageId')
  const stage = /^\d+$/.test(stageId) ? '&stageId=' + stageId : ''
  const seasonId = params.get('seasonId'),
    teamId = params.get('teamId')
  const router = useRouter()
  const switching = useRef(false)
  return (
    <ProfileData path={'players/' + encodeURIComponent(playerId)} params={{ seasonId, teamId }}>
      {({ player, team, league, season, position, teams, ...stats }) => (
        <div className="profile">
          <Hero title={player.name}>
            <p>
              {positionName(position)} · {league.name} · {season}
            </p>
          </Hero>
          <section className="panel">
            <h2>Thống kê theo đội</h2>
            {teams.length > 1 && (
              <label>
                Đội bóng
                <select
                  value={team.id}
                  ref={(node) => {
                    if (node && switching.current && node.value === teamId && document.activeElement === document.body) {
                      node.focus({ preventScroll: true })
                      switching.current = false
                    }
                  }}
                  onChange={(e) => {
                    switching.current = true
                    router.replace(playerUrl(playerId, seasonId, e.target.value) + stage, {
                      scroll: false,
                    })
                  }}
                >
                  {teams.map((t) => (
                    <option key={t.id} value={t.id}>
                      {t.name}
                    </option>
                  ))}
                </select>
              </label>
            )}
            <Link className="profile-row" href={teamUrl(team.id, seasonId) + stage}>
              <b>{team.name}</b>
              <span>Xem đội ›</span>
            </Link>
            <dl>
              {Object.entries({ appearances: 'Ra sân', goals: 'Bàn thắng', assists: 'Kiến tạo' }).map(
                ([key, label]) => (
                  <div key={key}>
                    <dt>{label}</dt>
                    <dd data-testid={key}>{stats[key] ?? 'Chưa có dữ liệu'}</dd>
                  </div>
                ),
              )}
            </dl>
          </section>
        </div>
      )}
    </ProfileData>
  )
}
export default function Page() {
  return (
    <Shell>
      <Suspense fallback="Đang tải…">
        <Player />
      </Suspense>
    </Shell>
  )
}
