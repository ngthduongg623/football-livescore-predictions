'use client'
import { useContext } from 'react'
import { Favorites } from '../lib/favorites'

export default function FavoriteButton({ kind, id }) {
  const state = useContext(Favorites)
  if (!state) return null
  const name = kind === 'teams' ? 'đội' : kind === 'leagues' ? 'giải' : 'trận'
  const saved = state.data?.[kind]?.some(item => item.id === String(id))
  return (
    <button type="button" data-favorite={kind + '-' + id} aria-pressed={saved}
      disabled={Boolean(state.busy || state.error)}
      onClick={state.change ? () => state.change(kind, id, saved) : state.invite}>
      {saved ? '★ Đã lưu ' + name + ' · Bỏ lưu' : state.change && saved == null
        ? (state.error ? 'Chưa rõ trạng thái lưu' : 'Đang tải…') : 'Lưu ' + name}
    </button>
  )
}
