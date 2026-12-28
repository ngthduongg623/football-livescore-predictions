import test from 'node:test'
import assert from 'node:assert/strict'
import { download } from './free.mjs'

test('quota and cached responses survive restart', async () => {
  const cache = new Map()
  let calls = 0
  const run = () => download({
    read: k => cache.get(k), save: (k,v) => cache.set(k,v),
    request: async path => {
      if (path==='status') return {response:{requests:{current:98,limit_day:100}}}
      calls++
      return {response:[{league:{id:39}}],results:1}
    },
  })
  await run()
  assert.equal(calls,2)
  const first=[...cache.keys()]
  await run()
  assert.equal(calls,4)
  assert.equal(cache.size,4)
  assert.ok(first.every(k=>cache.has(k)))
})

test('blocked last player page does not prevent independent imports or publish an incomplete squad',async()=>{
  const stored=new Map()
  const calls=[]
  const request=async path=>{
    calls.push(path)
    if(path==='status') return {response:{requests:{current:0,limit_day:100}}}
    if(path.endsWith('page=57')) return {errors:{plan:'blocked'},response:[],results:0}
    if(path.includes('players?')) return {paging:{total:57},results:20,response:Array(20).fill({})}
    if(path.startsWith('fixtures?')) return {results:1,response:[{fixture:{id:1,status:{short:'FT'}}}]}
    return {results:1,response:[{}]}
  }
  const run=()=>download({read:k=>stored.get(k),save:(k,v)=>stored.set(k,v),request})
  const result=await run()
  assert.equal(result.passed,false)
  assert.equal(result.report.length,10)
  assert.equal(result.report[0].lastPage,'PLAN_RESTRICTION')
  assert.equal(result.players,'NO_COMPLETE_ROSTERS')
  assert.ok(result.report.every(row=>row.fixtures===1 && row.statistics===1))
  stored.set('access',result)
  calls.length=0
  await run()
  assert.deepEqual(calls,['status'])
})
