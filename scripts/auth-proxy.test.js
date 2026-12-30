const test=require('node:test')
const assert=require('node:assert/strict')
const {verifyCounters}=require('./auth-proxy-counters')

test('only actual peer counters are accepted, even with equal totals',()=>{
  const before=new Map([['mail-ipA',4]])
  function result(keys){
    const after=new Map(before)
    for(const scope of ['mail-ip','login-ip']){
      for(const key of keys)after.set(scope+key,(after.get(scope+key)||0)+1)
    }
    return after
  }
  const verify=keys=>verifyCounters(before,result(keys),['A','B'])
  verify(['A','A','B','B'])
  assert.throws(()=>verify(['A','A','A','A']))
  assert.throws(()=>verify(['X','X','X','Y']))
  assert.throws(()=>verify(['X','Y','X','Y']))
  assert.throws(()=>verifyCounters(before,result(['A','A','B','B']),['A','A']))
})
