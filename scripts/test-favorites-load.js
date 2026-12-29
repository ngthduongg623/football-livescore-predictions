// Run only against the isolated Free copy. No credentials are written to disk.
const {execFileSync}=require('node:child_process')
const {randomUUID}=require('node:crypto')
const assert=require('node:assert/strict')
const os=require('node:os')
const root='http://localhost:3000', api=root+'/api/v1/'
const run='load-'+randomUUID()
const email=i=>run+'-'+i+'@example.test'
const password=randomUUID()
const compose=['compose','-p','fav002test','-f','compose.yaml','-f','compose.free.yaml','-f','compose.test.yaml']
function docker(args,input){
  return execFileSync('docker',args,{input,encoding:'utf8',stdio:['pipe','pipe','pipe']}).trim()
}
function sql(input){
  return docker([...compose,'exec','-T','db','sh','-c','exec psql -XAtq -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d football'],
    'set search_path=free_archive;\n'+input)
}
function client(){
  const cookies=new Map()
  let view
  async function call(path,method='GET',body){
    const headers={Origin:root}
    if(method!=='GET'){
      headers['X-XSRF-TOKEN']=(await call('auth/csrf')).token
      if(view)headers['X-Session-View']=view
    }
    headers.Cookie=Array.from(cookies,([k,v])=>k+'='+v).join('; ')
    if(body)headers['Content-Type']='application/json'
    const r=await fetch(api+path,{method,headers,body:JSON.stringify(body),redirect:'error',signal:AbortSignal.timeout(15000)})
    for(const line of r.headers.getSetCookie()){
      const [name,value]=line.split(';')[0].split('=')
      if(value)cookies.set(name,value)
      else cookies.delete(name)
    }
    if(!r.ok)throw new Error(method+' '+path.split('/')[0]+' HTTP '+r.status)
    if(r.status===204)return
    const {data}=await r.json()
    if(path==='auth/login')view=data.viewId
    else if(path.startsWith('favorites'))assert.equal(data.viewId,view)
    return data
  }
  return call
}
async function main(){
  const db=docker([...compose,'ps','-q','db'])
  const mounts=JSON.parse(docker(['inspect','--format','{{json .Mounts}}',db]))
  assert(mounts.some(m=>m.Destination==='/var/lib/postgresql'&&m.Name==='fav002test_pg19'))
  for(const service of ['backend','frontend','mailpit'])assert(docker([...compose,'ps','-q',service]))
  assert.equal((await (await fetch(api+'health')).json()).mode.toUpperCase(),'FREE')
  const register=client()
  await register('auth/register','POST',{email:email(0)})
  let token
  for(let i=0;i<30&&!token;i++){
    await new Promise(r=>setTimeout(r,1000))
    const url='http://127.0.0.1:8025/api/v1/'
    const inbox=await (await fetch(url+'messages')).json()
    const mail=inbox.messages.find(m=>m.To.some(t=>t.Address===email(0)))
    if(mail)token=(await (await fetch(url+'message/'+mail.ID)).json()).Text.split('#token=')[1]?.trim().split(/\s/)[0]
  }
  assert(token)
  await register('auth/verify','POST',{token,password})
  const group="select id from user_account where email_key like '"+run+"-%@example.test'"
  const data=sql(`
    begin;
    insert into user_account(email_key,verified_at,password_hash)
      select '${run}-'||n||'@example.test',now(),password_hash from user_account cross join generate_series(1,99)n
      where email_key='${email(0)}' and verified_at is not null;
    insert into favorite_team(account_id,team_id)
      select a.id,t.id from (${group}) a cross join (select id from team order by id limit 20)t;
    insert into favorite_fixture(account_id,fixture_id)
      select a.id,f.id from (${group}) a cross join (select id from fixture order by id limit 100)f;
    commit;
    select (select id from team order by id offset 20 limit 1),(select id from fixture order by id offset 100 limit 1);`)
  const [team,match]=data.split('|')
  assert(team&&match)
  const counts=()=>sql(`select count(*) from (${group}) a where
     (select count(*) from favorite_team where account_id=a.id)=20 and
     (select count(*) from favorite_fixture where account_id=a.id)=100 and
     not exists(select from favorite_team where account_id=a.id and team_id=${team}) and
     not exists(select from favorite_fixture where account_id=a.id and fixture_id=${match})`)
  assert.equal(counts(),'100')
  const clients=Array.from({length:100},client)
  const workers=Array.from({length:20},(_,i)=>i)
  for(let i=0;i<100;i+=20)await Promise.all(workers.map(j=>clients[i+j]('auth/login','POST',{email:email(i+j),password})))
  const routes=[['GET','matches?date=2024-08-17&tz=Asia%2FHo_Chi_Minh'],['PUT','teams/'+team],['PUT','matches/'+match],
    ['DELETE','teams/'+team],['DELETE','matches/'+match]]
  // Compute expectations independently, before any timed operation.
  const ids=(table,limit)=>sql('select id from '+table+' order by id limit '+limit).split('\n').sort()
  const teams=ids('team',20), matches=ids('fixture',100)
  const dayPath=routes[0][1]
  const schedule=await clients[0](dayPath)
  const byId=(a,b)=>a.id.localeCompare(b.id)
  const expected=schedule.map(row=>({
    id:row.id, savedDirectly:matches.includes(row.id),
    savedTeamIds:[row.home.id,row.away.id].filter(id=>teams.includes(id)).sort()
  })).filter(row=>row.savedDirectly||row.savedTeamIds.length).sort(byId)
  assert(expected.length>0 && expected.length===new Set(expected.map(row=>row.id)).size)
  async function checkAccount(call){
    const summary=await call('favorites')
    assert.deepEqual(summary.teams.map(row=>row.id).sort(),teams)
    assert.deepEqual(summary.matches.map(row=>row.id).sort(),matches)
    const day=await call('favorites/'+dayPath)
    assert.deepEqual(day.matches.map(({id,savedDirectly,savedTeamIds})=>({
      id,savedDirectly,savedTeamIds:savedTeamIds.slice().sort()
    })).sort(byId),expected)
  }
  await checkAccount(clients[0])
  console.log('Expected unique matches on 2024-08-17',expected.length)
  const metrics=routes.map(()=>[])
  async function phase(ms,measure){
    const end=performance.now()+ms
    await Promise.all(workers.map(async i=>{
      let round=0
      while(performance.now()<end){
        const call=clients[i+20*(round++%5)]
        for(let j=0;j<routes.length;j++){
          const [method,path]=routes[j]
          const t=performance.now()
          const result=await call('favorites/'+path,method)
          if(measure)metrics[j].push(performance.now()-t)
          if(!j)assert(Array.isArray(result.matches))
        }
      }
    }))
  }
  console.log('Host',os.cpus()[0].model,os.cpus().length,Math.round(os.totalmem()/2**30),'GiB',process.version)
  console.log('Docker CPU and bytes',docker(['info','--format','{{.NCPU}} {{.MemTotal}}']))
  await phase(15000,false)
  console.log('Measurement started',new Date().toISOString())
  await phase(300000,true)
  console.log('Measurement ended',new Date().toISOString())
  assert.equal(counts(),'100')
  for(let i=0;i<100;i+=20)await Promise.all(workers.map(async j=>{
    await checkAccount(clients[i+j])
  }))
  for(const [i,times] of metrics.entries()){
    times.sort((a,b)=>a-b)
    const p95=times[Math.ceil(.95*times.length)-1]
    console.log(routes[i][0],routes[i][1].split(/[/?]/)[0],times.length,'p95 ms',p95.toFixed(2))
    if(p95>=500)process.exitCode=2
  }
  console.log('100 accounts verified by exact IDs, daily union and sources')
}
main().catch(e=>{console.error(e.status!==undefined?'Docker/SQL failed':e.name==='AssertionError'?'Load invariant failed':e.message.slice(0,80));process.exitCode=1})
