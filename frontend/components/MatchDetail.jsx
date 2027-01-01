import FavoriteButton from './FavoriteButton'
import MatchCard from './MatchCard'
import './match-detail.css'

const indicators = [
  ['possessionPct', 'Kiểm soát bóng', '%'],
  ['shots', 'Tổng số cú sút'],
  ['shotsOnTarget', 'Sút trúng đích'],
  ['corners', 'Phạt góc'],
  ['yellowCards', 'Thẻ vàng'],
  ['redCards', 'Thẻ đỏ'],
]

const labels = {
  GOAL: 'Bàn thắng',
  RED_CARD: 'Thẻ đỏ',
  YELLOW_CARD: 'Thẻ vàng',
  SUBSTITUTION: 'Thay người',
  VAR: 'Xem lại VAR',
  PENALTY_AWARDED: 'Được hưởng phạt đền',
  MISSED_PENALTY: 'Đá hỏng phạt đền',
}

function Stat({ value, unit = '' }) {
  return <td>{value == null ? <span>Chưa có dữ liệu</span> : value + unit}</td>
}

function Comparison({ match }) {
  return (
    <section className="panel comparison">
      <h2>
        Thống kê <small>Toàn trận</small>
      </h2>
      <table aria-label="Thống kê toàn trận">
        <thead>
          <tr>
            <th scope="col">{match.home.name}</th>
            <th scope="col">Chỉ số</th>
            <th scope="col">{match.away.name}</th>
          </tr>
        </thead>
        <tbody>
          {indicators.map(([key, label, unit]) => {
            const home = match.stats.home[key],
              away = match.stats.away[key]
            const total = home != null && away != null ? home + away : 0
            return (
              <tr key={key}>
                <Stat value={home} unit={unit} />
                <th scope="row">
                  {label}
                  {total > 0 && (
                    <span className="split" aria-hidden>
                      <i style={{ width: (home / total) * 100 + '%' }} />
                    </span>
                  )}
                </th>
                <Stat value={away} unit={unit} />
              </tr>
            )
          })}
        </tbody>
      </table>
    </section>
  )
}

function Timeline({ match }) {
  return (
    <section className="panel timeline">
      <h2>Diễn biến</h2>
      {!match.events.length && <p role="status">Chưa có diễn biến</p>}
      <ol>
        {match.events.map((event) => {
          const team = event.teamId === match.home.id ? match.home : match.away
          return (
            <li className="event" key={event.id} data-kind={event.revoked ? 'REVOKED' : event.kind}>
              <b>
                {event.minute}
                {event.addedMinute ? '+' + event.addedMinute : ''}′
              </b>
              <div>
                <strong>{event.revoked ? (event.kind === 'PENALTY_AWARDED' ? 'Hủy phạt đền' : 'Bàn bị hủy') : labels[event.kind]}</strong>
                <small>{team.name}</small>
                {event.player && <span>{event.player.name}</span>}
                {event.relatedPlayer && (
                  <span>
                    {event.kind === 'SUBSTITUTION' ? 'Thay cho ' : 'Kiến tạo bởi '}
                    {event.relatedPlayer.name}
                  </span>
                )}
              </div>
            </li>
          )
        })}
      </ol>
    </section>
  )
}

export default function MatchDetail({ match, mode }) {
  const date = match.kickoffAt
    ? new Date(match.kickoffAt).toLocaleDateString('vi-VN')
    : match.scheduledDate
  return (
    <div className="details">
      <section className="panel scoreboard">
        <h2>
          {match.league.name}
          <small>{[match.round, date].filter(Boolean).join(' · ')}</small>
        </h2>
        <MatchCard match={match} mode={mode} />
        {mode !== 'SIMULATION' && <FavoriteButton kind="matches" id={match.id} />}
      </section>
      <div className="detail-grid">
        <Timeline match={match} />
        <Comparison match={match} />
      </div>
    </div>
  )
}
