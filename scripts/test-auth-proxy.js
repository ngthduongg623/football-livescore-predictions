// Run only in the isolated Demo compose network.
const {execFileSync}=require('node:child_process')
const {verifyCounters}=require('./auth-proxy-counters')
const docker=(args,input)=>execFileSync('docker',args,{encoding:'utf8',input}).trim()
const compose=['compose','-p','fav002test','-f','compose.yaml','-f','compose.test.yaml']
const sql=input=>docker([...compose,'exec','-T','db','sh','-c',
  'exec psql -XAtq -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d football_demo'],input)
const probe=async host=>{
  const local=host==='127.0.0.1'
  const peer=local ? host : Object.values(require('node:os').networkInterfaces()).flat()
    .find(i=>!i.internal && i.family==='IPv4').address
  const api='http://'+host+':3000/api/v1/'
  if((await (await fetch(api+'health')).json()).mode.toLowerCase()!=='demo')throw Error('Expected Demo')
  for(const route of ['forgot-password','login']){
    for(const supplied of ['192.0.2.1',local?'192.0.2.1':'192.0.2.2']){
      const csrf=await fetch(api+'auth/csrf')
      const token=(await csrf.json()).data.token
      const response=await fetch(api+'auth/'+route,{method:'POST',headers:{
        Cookie:csrf.headers.get('set-cookie').split(';')[0],Origin:'http://localhost:3000',
        'Content-Type':'application/json','X-XSRF-TOKEN':token,
        'X-Forwarded-For':supplied,'X-Football-Client-IP':supplied},
        body:JSON.stringify({email:crypto.randomUUID()+'@example.test',
          ...(route==='login'?{password:crypto.randomUUID()}:{})})})
      if(response.status!==(route==='login'?401:202))throw Error('Unexpected status '+response.status)
    }
  }
  process.stdout.write(require('node:crypto').createHash('sha256').update(peer).digest('hex'))
}
function counters(){
  return new Map(sql("select scope||encode(key_hash,'hex'),count from auth_limit where scope in ('mail-ip','login-ip')").split('\n').map(line=>line.split('|')))
}
const before=counters()
const first=docker([...compose,'exec','-T','frontend','node','-'],'('+probe+')("127.0.0.1")')
const second=docker(['run','--rm','-i','--network','fav002test_default','fav002test-frontend','node','-'],'('+probe+')("frontend")')
verifyCounters(before,counters(),[first,second])
console.log('Two independent client IPs, two requests each per scope, supplied headers ignored')
