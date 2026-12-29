import { it, expect, vi } from 'vitest'
import { render, screen, fireEvent } from '@testing-library/react'
import FavoriteButton from '../../components/FavoriteButton'
import { Favorites, createSelections } from '../../lib/favorites'

it('guest gets an invitation, no write', () => {
  const invite = vi.fn()
  render(<Favorites.Provider value={{invite}}><FavoriteButton kind="teams" id="1" /></Favorites.Provider>)
  const button = screen.getByRole('button', {name:'Lưu đội'})
  expect(button.tagName).toBe('BUTTON')
  fireEvent.click(button)
  expect(invite).toHaveBeenCalledOnce()
})
it('ignores stale responses and does not replay an offline write',async () => {
  let finish
  const request = vi.fn().mockImplementationOnce(()=>new Promise(resolve=>{finish=resolve}))
    .mockResolvedValue({viewId:'one',teams:[],matches:[]})
  const publish = vi.fn()
  const state = createSelections({request},'one',publish,vi.fn())
  const pending = state.load()
  await state.load()
  finish({viewId:'one',teams:[{id:'1'}],matches:[]})
  await pending
  expect(publish.mock.lastCall[0].data.teams).toEqual([])
  vi.spyOn(navigator,'onLine','get').mockReturnValue(false)
  await state.change('teams','1',false)
  vi.restoreAllMocks()
  expect(publish.mock.lastCall[0].error).toBeTruthy()
  await state.load()
  expect(request.mock.calls.every(args => !args[1])).toBe(true)
})
it('keeps keyboard semantics and the confirmed mark during loading and error', () => {
  const change = vi.fn()
  const state = { change, data: { teams: [], matches: [{ id: '5' }] } }
  const ui = props => <Favorites.Provider value={{...state, ...props}}>
    <FavoriteButton kind="teams" id="1" />
    <FavoriteButton kind="matches" id="5" />
  </Favorites.Provider>
  const view = render(ui({busy:true}))
  const saved = screen.getByRole('button', {name:/Đã lưu trận/})
  expect(saved).toBeDisabled()
  expect(saved).toHaveAttribute('aria-pressed','true')
  view.rerender(ui({error:'offline'}))
  expect(saved).toBeDisabled()
  view.rerender(ui({}))
  saved.focus()
  expect(saved).toHaveFocus()
  expect(screen.getByRole('button',{name:'Lưu đội'})).toHaveAttribute('aria-pressed','false')
  fireEvent.click(saved)
  expect(change).toHaveBeenCalledWith('matches','5',true)
})
it('requires reconciliation on failed writes',async () => {
  const request=vi.fn().mockResolvedValueOnce({viewId:'one',teams:[],matches:[]}).mockRejectedValue(new Error())
  const publish=vi.fn()
  const state=createSelections({request},'one',publish,vi.fn())
  await state.load()
  await state.change('matches','1',false)
  expect(publish.mock.lastCall[0].error).toBeTruthy()
  await state.change('matches','1',false)
  expect(request).toHaveBeenCalledTimes(2)
})
