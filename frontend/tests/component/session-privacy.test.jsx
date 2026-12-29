import { vi, it, expect, beforeEach, afterEach } from 'vitest'
import { render, screen, act, cleanup } from '@testing-library/react'
import AuthProvider, { AccountActions } from '../../components/AuthProvider'
import FavoriteButton from '../../components/FavoriteButton'

vi.mock('next/navigation', () => ({usePathname: () => '/teams/1'}))
let request, session
const mark = () => document.querySelector('[aria-pressed=true]')
const tick = ms => act(async () => { await vi.advanceTimersByTimeAsync(ms) })
const event = name => act(() => { window.dispatchEvent(new Event(name)) })

beforeEach(() => {
  vi.useFakeTimers()
  session = {email:'example@test.local',viewId:'a',expiresAt:new Date(Date.now()+1800000).toISOString()}
  request = vi.fn(async url => Response.json({data:url.endsWith('session') ? session :
    {viewId:session.viewId, teams:[{id:'1'}], matches:[]}}))
  vi.stubGlobal('fetch',request)
})
afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.useRealTimers() })
async function mount() {
  render(<AuthProvider><AccountActions/><FavoriteButton kind="teams" id="1"/></AuthProvider>)
  await tick(0)
  expect(mark()).toBeTruthy()
}
it('polls session alone and discards a hung response at the original deadline',async()=>{
  await mount()
  await tick(20000)
  expect(request.mock.calls.map(c=>c[0].split('/').pop())).toEqual(['session','favorites','session'])
  let finish
  request.mockImplementationOnce(()=>new Promise(resolve=>{finish=resolve}))
  await tick(29999)
  expect(mark()).toBeTruthy()
  await tick(1)
  expect(mark()).toBeNull()
  finish(Response.json({data:session}))
  await tick(0)
  expect(mark()).toBeNull()
})
it('expires at the earlier local instant',async()=>{
  session.expiresAt=new Date(Date.now()+5000).toISOString()
  await mount()
  await tick(5000)
  expect(mark()).toBeNull()
})
it.each(['401','network'])('clears private state on %s',async error=>{
  await mount()
  request.mockImplementationOnce(async()=>{
    if(error==='network') throw new TypeError()
    return Response.json({error:{}},{status:401})
  })
  await tick(20000)
  expect(mark()).toBeNull()
  expect(screen.queryByText(session.email)).toBeNull()
})
it('masks history and tab changes while confirming again',async()=>{
  await mount()
  event('pagehide')
  expect(mark()).toBeNull()
  event('pageshow')
  expect(mark()).toBeNull()
  await tick(0)
  expect(mark()).toBeTruthy()
  act(()=>{window.dispatchEvent(new StorageEvent('storage',{key:'football-session-change',newValue:'changed'}))})
  expect(mark()).toBeNull()
  await tick(0)
  expect(mark()).toBeTruthy()
  event('offline')
  expect(mark()).toBeNull()
})
it('never accepts a reply that took more than 30 seconds',async()=>{
  let finish
  request.mockImplementationOnce(()=>new Promise(resolve=>{finish=resolve}))
  render(<AuthProvider><AccountActions/></AuthProvider>)
  await tick(31000)
  finish(Response.json({data:session}))
  await tick(0)
  expect(screen.queryByText(session.email)).toBeNull()
})
