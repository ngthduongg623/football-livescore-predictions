'use client'
import { Suspense } from 'react'
import { useParams, useSearchParams } from 'next/navigation'
import Link from 'next/link'
import ProfileData, {
  playerUrl,
  teamUrl,
  positionName,
  rememberMatch,
} from '../../../components/ProfileData'
import Shell, { Hero } from '../../../components/Shell'
import FavoriteButton from '../../../components/FavoriteButton'
import MatchCard from '../../../components/MatchCard'

function Fixtures({ items, title, from }) {
  return (
    <section className="panel">
      <h2>{title}</h2>
      {!items.length && <p>Chưa có trận đấu.</p>}
      {items.map((m) => (
        <div key={m.id}>
          <div className="fixture-date">
            {m.kickoffAt ? new Date(m.kickoffAt).toLocaleDateString('vi-VN') : m.scheduledDate}
          </div>
          <MatchCard
            match={m}
            href={'/matches/' + m.id + '?from=' + encodeURIComponent(from)}
            onOpen={() => rememberMatch(from, m.id)}
          />
        </div>
      ))}
    </section>
  )
}

function Team() {
  const { teamId } = useParams()
  const params = useSearchParams()
  const seasonId = params.get('seasonId')
  const stageId = params.get('stageId')
  const stage = /^\d+$/.test(stageId) ? '&stageId=' + stageId : ''
  const from = teamUrl(teamId, seasonId) + stage
  return (
    <ProfileData path={'teams/' + encodeURIComponent(teamId)} params={{ seasonId }}>
      {({ team, league, season, squad, squadPartial, form, upcoming, results }) => (
        <div className="profile">
          <Hero title={team.name}>
            <Link href={'/leagues/' + league.id + '?seasonId=' + seasonId + stage}>
              {league.name} · {season} ›
            </Link>
          </Hero>
          <FavoriteButton kind="teams" id={teamId} />
          <section className="panel">
            <h2>Phong độ</h2>
            {form.played ? (
              <>
                <p>
                  {form.played} trận gần nhất · {form.won} thắng · {form.drawn} hòa · {form.lost} thua
                </p>
                <div className="outcomes">
                  {form.matches.map(({ match, outcome }) => (
                    <Link
                      key={match.id}
                      className={outcome}
                      id={'form-' + match.id}
                      onClick={() => rememberMatch(from, match.id, 'form-')}
                      href={'/matches/' + match.id + '?from=' + encodeURIComponent(from)}
                      title={match.home.name + ' – ' + match.away.name}
                    >
                      {{ W: 'Thắng', D: 'Hòa', L: 'Thua' }[outcome]}
                    </Link>
                  ))}
                </div>
              </>
            ) : (
              <p>Chưa có trận hoàn tất để tính phong độ.</p>
            )}
          </section>
          <section className="panel">
            <h2>Đội hình</h2>
            {squadPartial && <p>Đội hình chưa đầy đủ. Chỉ hiển thị cầu thủ đã xác minh từ trận đấu.</p>}
            {squad == null ? (
              <p>Chưa có dữ liệu đội hình cho mùa này.</p>
            ) : !squad.length && <p>Chưa có dữ liệu</p>}
            {squad?.map((p) => (
              <Link
                className="profile-row"
                key={p.id}
                id={'member-' + p.id}
                onClick={() => rememberMatch(from, p.id, 'member-')}
                href={playerUrl(p.id, seasonId, teamId) + stage}
              >
                <b>{p.name}</b>
                <span>{positionName(p.position)} ›</span>
              </Link>
            ))}
          </section>
          <Fixtures title="Lịch sắp tới" items={upcoming} from={from} />
          <Fixtures title="Kết quả" items={results} from={from} />
        </div>
      )}
    </ProfileData>
  )
}
export default function Page() {
  return (
    <Shell>
      <Suspense fallback="Đang tải…">
        <Team />
      </Suspense>
    </Shell>
  )
}
