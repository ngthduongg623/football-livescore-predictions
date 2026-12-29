import { expect, it } from 'vitest'
import { clientIp } from '../../client-ip.cjs'

it('only accepts one canonical upstream address from the pinned ingress',()=>{
  const request={socket:{remoteAddress:'172.18.0.1'},headers:{'x-real-ip':'192.0.2.15'}}
  expect(clientIp(request,'')).toBe('172.18.0.1')
  expect(clientIp(request,'172.18.0.2')).toBe('172.18.0.1')
  expect(clientIp(request,'172.18.0.1')).toBe('192.0.2.15')
  request.headers['x-real-ip']+=' ,192.0.2.16'
  expect(clientIp(request,'172.18.0.1')).toBe('172.18.0.1')
})
