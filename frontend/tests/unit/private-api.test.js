import { it, expect, vi } from 'vitest'
import { createPrivateApi } from '../../lib/privateApi'

const csrf = () => Response.json({ data: { token: 'csrf' } })
it('renews csrf and binds writes to the displayed session', async () => {
  const send = vi.fn().mockImplementation(async url =>
    url.endsWith('csrf') ? csrf() : new Response(null, { status: 204 }))
  const api = createPrivateApi(send)
  api.setView('one')
  await expect(api.request('favorites/teams/1', 'PUT')).resolves.toBeNull()
  await api.request('favorites/teams/1', 'DELETE')
  expect(send.mock.calls.slice(0,4).map(([url])=>url.split('/').pop())).toEqual(['csrf','1','csrf','1'])
  await api.request('auth/logout', 'POST')
  await api.request('auth/login', 'POST', {})
  expect(send.mock.calls[1][1].headers).toMatchObject({'X-XSRF-TOKEN':'csrf','X-Session-View':'one'})
  expect(send.mock.calls.filter(([url]) => url.endsWith('csrf')).length).toBeGreaterThanOrEqual(2)
})
it.each([401,403,409,429,503])('handles %i',async status => {
  const api = createPrivateApi(async () => Response.json({error:{code:'ERR'}},{status}))
  await expect(api.request('favorites')).rejects.toMatchObject({status,code:'ERR'})
})
it('rejects failed and stale reads', async () => {
  const api = createPrivateApi(async () => Response.json({data:{viewId:'old'}}))
  api.setView('new')
  await expect(api.request('favorites')).rejects.toMatchObject({name:'AbortError'})
  const broken = createPrivateApi(async () => { throw new TypeError() })
  await expect(broken.request('favorites')).rejects.toMatchObject({code:'NETWORK'})
})
it('aborts pending work on account change',async () => {
  let signal
  const api = createPrivateApi(async (_, options) => {
    signal = options.signal
    return Response.json({data:{}})
  })
  const pending = api.request('auth/session')
  api.setView('next')
  expect(signal.aborted).toBe(true)
  await expect(pending).rejects.toMatchObject({name:'AbortError'})
})
