import React from 'react'
import { render, screen } from '@testing-library/react'
import { expect, it, vi } from 'vitest'
import { Favorites } from '../../lib/favorites'
import SettingsPage from '../../app/settings/page'

vi.mock('../../components/Shell', () => ({ default: ({ children }) => <main>{children}</main> }))

it('keeps device settings public and clears account settings on logout', () => {
  const page = viewId => <Favorites.Provider value={{viewId, api: { request: async () => ({ items: [] }) }}}><SettingsPage /></Favorites.Provider>
  const { rerender } = render(page(null))
  expect(screen.getByRole('heading', {name:'Cài đặt'})).toBeVisible()
  expect(screen.getByText('Giao diện')).toBeVisible()
  expect(screen.getByText('Thông báo đẩy')).toBeVisible()
  expect(screen.queryByText('Sự kiện yêu thích')).toBeNull()
  rerender(page('member'))
  expect(screen.getByText('Sự kiện yêu thích')).toBeVisible()
  rerender(page(null))
  expect(screen.queryByText('Sự kiện yêu thích')).toBeNull()
})
