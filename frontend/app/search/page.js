'use client'
import { Suspense, useContext } from 'react'
import { Favorites, usePriority } from '../../lib/favorites'
import Link from 'next/link'
import { rememberPosition } from '../../lib/navigation'
import { useSearchParams, useRouter } from 'next/navigation'
import Shell, { Hero } from '../../components/Shell'
import ProfileData, { playerUrl, teamUrl, positionName } from '../../components/ProfileData'

function Item({ item, selected }) {
  const { id, type, name, team, position, seasonId, leagueName, season } = item
  const href =
    type === 'LEAGUE'
      ? '/leagues/' + id
      : type === 'TEAM'
        ? teamUrl(id, seasonId)
        : playerUrl(id, seasonId, team.id)
  const context = [{ LEAGUE: 'Giải đấu', TEAM: 'Đội bóng', PLAYER: 'Cầu thủ' }[type]]
  if (type === 'PLAYER') context.push(positionName(position), team.name)
  if (season) context.push(leagueName, season)
  return (
    <Link
      className="profile-row"
      href={href}
      id={'item-' + href}
      onClick={() => rememberPosition({}, 'item-' + href)}
    >
      <b>{selected && (type === 'TEAM' ? '★ Đội yêu thích · ' : '★ Giải yêu thích · ')}{name}</b>
      <span>{context.join(' · ')} ›</span>
    </Link>
  )
}

function Search() {
  const { saved } = usePriority()
  const { viewId, api, data } = useContext(Favorites) ?? {}
  const selectionKey = JSON.stringify([viewId, data?.teams?.map(t=>t.id), data?.leagues?.map(l=>l.id)])
  const selected = item => item.type === 'TEAM' ? saved('teams', item.id) : item.type === 'LEAGUE' && saved('leagues', item.id)
  const params = useSearchParams()
  const router = useRouter()
  const q = params.get('q')?.trim() || ''
  const page = params.get('page') || '1'
  const url = (term, n) => '/search?' + new URLSearchParams({ q: term, page: n })
  return (
    <div className="profile">
      <Hero title="Tìm kiếm">
        <form
          role="search"
          onSubmit={(e) => {
            e.preventDefault()
            const term = new FormData(e.currentTarget).get('q').trim()
            router.push(term ? url(term, 1) : '/search')
          }}
        >
          <input
            key={q}
            type="search"
            aria-label="Tên giải, đội hoặc cầu thủ"
            placeholder="Giải, đội hoặc cầu thủ"
            name="q"
            defaultValue={q}
            maxLength={100}
            required
          />
          <button className="primary">Tìm</button>
        </form>
      </Hero>
      {q && (
        <ProfileData key={selectionKey} path={viewId ? "favorites/search" : "search"} privateApi={viewId ? api : null} params={{ q, page }}>
          {({ items, total, page, missingPlayerSeasons = [] }) => (
            <section className="panel">
              {missingPlayerSeasons.length > 0 && (
                <p role="status">Chưa có dữ liệu cầu thủ cho {missingPlayerSeasons.join(', ')}.</p>
              )}
              <h2>
                {total} kết quả · Trang {page}
              </h2>
              {!items.length && <p>Không tìm thấy kết quả trên trang này.</p>}
              {items.map((item) => (
                <Item selected={selected(item)} key={[item.type, item.id, item.team?.id, item.seasonId].join(':')} item={item} />
              ))}
              {(page > 1 || page * 20 < total) && (
                <div className="pages">
                  {page > 1 && <Link href={url(q, page - 1)}>‹ Trang trước</Link>}
                  {page * 20 < total && <Link href={url(q, page + 1)}>Trang sau ›</Link>}
                </div>
              )}
            </section>
          )}
        </ProfileData>
      )}
    </div>
  )
}
export default function Page() {
  return (
    <Shell>
      <Suspense fallback="Đang tải…">
        <Search />
      </Suspense>
    </Shell>
  )
}
