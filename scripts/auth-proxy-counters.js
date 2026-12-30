// Keep identifiers and counter keys out of errors and CI logs.
function verifyCounters(before,after,peers){
  if(peers.length!==2 || !peers.every(Boolean) || new Set(peers).size!==2)
    throw Error('Expected two distinct connection sources')
  for(const scope of ['mail-ip','login-ip']){
    const expected=new Set(peers.map(peer=>scope+peer))
    for(const [key,value] of after){
      if(!key.startsWith(scope))continue
      const increase=Number(value)-Number(before.get(key)||0)
      if(increase===0)continue
      if(increase!==2 || !expected.delete(key))throw Error('Unexpected '+scope+' counter change')
    }
    if(expected.size)throw Error('Missing '+scope+' counter')
  }
}
module.exports={verifyCounters}
