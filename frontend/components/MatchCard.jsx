import { usePriority } from '../lib/favorites'
import FavoriteButton from './FavoriteButton'
import Link from 'next/link'
import { time } from '../lib/time'

const statuses = {
  SCHEDULED: 'Sắp diễn ra',
  POSTPONED: 'Hoãn',
  CANCELLED: 'Đã hủy',
  SUSPENDED: 'Tạm dừng',
  FIRST_HALF: 'Hiệp 1',
  HALF_TIME: 'Nghỉ giữa hiệp',
  SECOND_HALF: 'Hiệp 2',
  EXTRA_TIME: 'Hiệp phụ',
  PENALTIES: 'Luân lưu',
  FINISHED: 'Kết thúc',
}

function Team({ team }) {
  const initials = team.name
    .split(/\s+/)
    .map((word) => word[0])
    .slice(0, 3)
    .join('')
    .toUpperCase()
  const hue = [...team.name].reduce((sum, c) => sum + c.codePointAt(0), 0) % 360
  return (
    <span className="team">
      {team.name}
      <span aria-hidden className="crest" style={{ '--hue': hue }}>
        {initials}
      </span>
    </span>
  )
}

export default function MatchCard({ match, mode, href, onOpen }) {
  const { home, away, kickoffAt, status, score, penalties, minute } = match
  const sim = mode === 'SIMULATION'
  const { labels } = usePriority()
  const Row = href ? Link : 'article'
  return (
    <>{!sim && labels(match).map(label => <small key={label} data-priority={match.id}>★ {label} </small>)}<Row className="match" data-match={match.id} id={'match-' + match.id} href={href} onClick={onOpen}>
      <div className="status">
        {sim && <small>Mô phỏng</small>}
        {kickoffAt && <time dateTime={kickoffAt}>{time(kickoffAt)}</time>}
        <span>{statuses[status]}</span>
        {sim && minute != null && <b data-minute>{minute}′</b>}
      </div>
      <div className="pair">
        <Team team={home} />
        <div className="result" aria-live={sim ? 'polite' : undefined} aria-atomic={sim || undefined}>
          {sim && <span className="visually-hidden">Mô phỏng, {home.name} gặp {away.name}, tỷ số </span>}
          {score ? (
            <b data-score>
              {score.home}–{score.away}
            </b>
          ) : (
            <span>{kickoffAt ? 'vs' : 'Chưa rõ giờ'}</span>
          )}
          {penalties && (status === 'FINISHED' || status === 'PENALTIES') && (
            <small>
              Luân lưu {penalties.home}–{penalties.away}
            </small>
          )}
        </div>
        <Team team={away} />
      </div>
      {href && (
        <span className="arrow" aria-hidden>
          ›
        </span>
      )}
    </Row>
    {!sim && href && <FavoriteButton kind="matches" id={match.id} />}
    </>
  )
}
