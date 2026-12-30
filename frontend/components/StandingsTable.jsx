import './standings.css'
import Link from 'next/link'
import { useEffect } from 'react'
import { rememberPosition, restorePosition } from '../lib/navigation'

let pendingTable

const columns = [
  ['played', 'Trận', 'Số trận'],
  ['won', 'T', 'Thắng'],
  ['drawn', 'H', 'Hòa'],
  ['lost', 'B', 'Thua'],
  ['goalsFor', 'BT', 'Bàn thắng'],
  ['goalsAgainst', 'BB', 'Bàn thua'],
  ['goalDifference', 'HS', 'Hiệu số'],
  ['points', 'Điểm', 'Điểm'],
]

export function stageLabel(stage) {
  if (stage.name === 'Relegation Round') return 'Vòng trụ hạng'
  if (stage.name === 'Regular Season') return 'Mùa chính'
  return ['ALL', 'KO'].includes(stage.groupCode) ? stage.name : 'Bảng ' + stage.groupCode
}

function Moment({ value }) {
  return <time dateTime={value}>{new Date(value).toLocaleString('vi-VN')}</time>
}

export default function StandingsTable({ league, season, stage, data, meta }) {
  useEffect(() => {
    const key = location.pathname + location.search
    const saved = pendingTable?.key === key ? pendingTable : history.state?.tablePosition
    if (!saved || saved.key !== key) return
    const frame = requestAnimationFrame(() => {
      restorePosition(saved.position)
      if (pendingTable === saved) pendingTable = null
    })
    return () => cancelAnimationFrame(frame)
  }, [league.id, season.id, stage.id])

  function rememberTeam(id) {
    const position = rememberPosition({}, 'rank-' + id)
    pendingTable = { key: location.pathname + location.search, position }
    history.replaceState({ ...history.state, tablePosition: pendingTable }, '', location.href)
  }
  const title = [league.name, season.label, stageLabel(stage)].join(' · ')
  return (
    <section className="panel ranking">
      <h2>{title}</h2>
      {meta.stale && <p role="status">Dữ liệu có thể đã cũ. Đang hiển thị bảng đã xác nhận gần nhất.</p>}
      {!data.hasTable ? (
        <p role="status">{stageLabel(stage)} không có bảng xếp hạng.</p>
      ) : (
        <>
          <div className="rank-scroll" role="region" aria-label="Bảng xếp hạng" tabIndex={0}>
            <table aria-label={title}>
              <thead>
                <tr>
                  <th scope="col">Hạng</th>
                  <th scope="col">Đội</th>
                  {columns.map(([key, short, label]) => (
                    <th scope="col" key={key} title={label} aria-label={label}>
                      {short}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {data.rows.map((row) => (
                  <tr key={row.team.id}>
                    <td>
                      <span>{row.rank}</span>
                    </td>
                    <th scope="row">
                      {row.team.active === false ? (
                        <span>{row.team.name} · Không còn tham dự</span>
                      ) : (
                        <Link
                          id={'rank-' + row.team.id}
                          href={
                            '/teams/' + row.team.id + '?seasonId=' + season.id + '&stageId=' + stage.id
                          }
                          onClick={() => rememberTeam(row.team.id)}
                        >
                          {row.team.name}
                        </Link>
                      )}
                    </th>
                    {columns.map(([key]) => (
                      <td key={key}>
                        {key === 'goalDifference' && row[key] > 0 ? '+' : ''}
                        {row[key] ?? 'Chưa có dữ liệu'}
                      </td>
                    ))}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="rank-times">
            <span>
              Công bố lúc <Moment value={data.publishedAt} />
            </span>
            <span>
              Xác nhận lúc <Moment value={data.confirmedAt} />
            </span>
          </div>
          <p className="rank-key">
            T · Thắng　 H · Hòa　 B · Thua　 BT · Bàn thắng　 BB · Bàn thua　 HS · Hiệu số
          </p>
        </>
      )}
    </section>
  )
}
