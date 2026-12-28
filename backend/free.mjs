import fs from 'node:fs'
import { setTimeout as wait } from 'node:timers/promises'

export async function download({read,save,request}) {
  const previous=read('access')
  const {current,limit_day}= (await request('status')).response.requests
  let left=Math.min(100,limit_day)-current
  if(!Number.isInteger(left)) throw Error('Invalid quota')
  const pairs=[2024,2023].flatMap(year=>[39,140,135,78,61].map(id=>[id,year]))
  const report=pairs.map(([league,season])=>({league,season}))
  async function load(key,path) {
    const old=read(key) // Reuse verified pages.
    if(old) return old
    if(left<=0) return
    let data
    for(let attempt=0;attempt<2 && left>0;attempt++) {
      left--
      try { data=await request(path); break }
      catch(error) {
        if (!/^HTTP 5/.test(error.message) && !['TimeoutError','TypeError'].includes(error.name)) throw error
        console.warn('Source unavailable',key)
      }
    }
    if(!data) return
    if(data.errors?.plan) return {blocked:true}
    if(Object.keys(data.errors??{}).length || !Array.isArray(data.response) ||
        data.response.length!==data.results) throw Error('Provider rejected '+key)
    data.fetchedAt=new Date().toISOString()
    save(key,data)
    return data
  }
  for(const id of new Set(pairs.map(p=>p[0]))) await load('leagues-'+id,'leagues?id='+id)
  for(const resource of ['teams','fixtures','standings']) for(const row of report) {
    const {league,season}=row
    const data=await load(resource+'-'+league+'-'+season,resource+'?league='+league+'&season='+season)
    row[resource]=data?.blocked?'PLAN_RESTRICTION':data?.results??'NOT_CHECKED'
  }
  for(const row of report) {
    const match=read('fixtures-'+row.league+'-'+row.season)?.response?.find(x=>x.fixture?.status?.short==='FT')
    if(!match) continue
    row.fixture=match.fixture.id
    row.date=match.fixture.date
    for(const name of ['events','statistics']) {
      const data=await load(name+'-'+row.fixture,'fixtures/'+name+'?fixture='+row.fixture)
      row[name]=data?.blocked?'PLAN_RESTRICTION':data?.results??'NOT_CHECKED'
    }
  }
  const first=await load('players-39-2024-1','players?league=39&season=2024&page=1')
  if(first?.paging?.total) {
    const page=first.paging.total
    const denied=previous?.report?.[0]?.lastPage==='PLAN_RESTRICTION'
    const last=denied?{blocked:true}:await load('players-39-2024-'+page,'players?league=39&season=2024&page='+page)
    report[0].playerPages=page
    report[0].lastPage=last?.blocked?'PLAN_RESTRICTION':last?.results??'NOT_CHECKED'
  }
  return {mode:'FREE',passed:false,players:'NO_COMPLETE_ROSTERS',report}
}

if(import.meta.main) {
  const dir=process.env.FREE_DIR||'.football-free'
  fs.mkdirSync(dir,{recursive:true})
  const file=k=>dir+'/'+k+'.json'
  const read=k=>fs.existsSync(file(k))?JSON.parse(fs.readFileSync(file(k))):null
  const save=(k,data)=>{
    fs.writeFileSync(file(k)+'.tmp',JSON.stringify(data))
    fs.renameSync(file(k)+'.tmp',file(k))
  }
  const key=process.env.API_FOOTBALL_KEY || fs.readFileSync('/run/secrets/API_FOOTBALL_KEY','utf8').trim()
  if(!key)throw Error('MISSING_KEY')
  let next=0
  async function request(path) {
    await wait(Math.max(0,next-Date.now()))
    next=Date.now()+6300
    const res=await fetch('https://v3.football.api-sports.io/'+path,{
      headers:{'x-apisports-key':key},redirect:'error',signal:AbortSignal.timeout(30000)})
    if(!res.ok)throw Error('HTTP '+res.status)
    const data=await res.json()
    console.log(path,data.results,Object.keys(data.errors??{}),res.headers.get('x-ratelimit-requests-remaining'))
    return data
  }
  const result=await download({read,save,request})
  save('access',result)
  if(result.report.some(r=>!(r.fixtures>0&&r.teams>0&&r.standings>0)))process.exitCode=2
}
