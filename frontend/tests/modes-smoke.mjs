// Run from the repository root, after the isolated Demo suite. Cookies stay in memory.
import { chromium } from 'playwright'
import { randomUUID } from 'node:crypto'
import { spawnSync } from 'node:child_process'
import { readFileSync, readdirSync } from 'node:fs'
import { createHash } from 'node:crypto'
import assert from 'node:assert/strict'
const origin='http://localhost:3000',api=origin+'/api/v1/'
const out='backend/target/fav002test/'
const digest=dir=>readdirSync(dir).sort().map(name=>name+' '+createHash('sha256').update(readFileSync(dir+'/'+name)).digest('hex'))
const archive=digest('.football-free')
assert.deepEqual(archive,digest(out+'archive'))
function run(cmd,args,allowed=[0]){
  const r=spawnSync(cmd,args,{windowsHide:true,encoding:'utf8',timeout:180000})
  if(!allowed.includes(r.status))throw new Error('Failed '+cmd+' at '+args.at(-1)+' status '+r.status)
  return r.stdout
}
function check(mode,flag){
  console.log(run('powershell.exe',['-NoProfile','-File','scripts/test-compose-auth.ps1','-Mode',mode,flag]).trim())
}
async function mode(name){
  check(name,'-IsolationOnly')
  const args=['compose','-p','fav002test','-f','compose.yaml','-f','compose.'+name+'.yaml','-f','compose.test.yaml']
  run('docker',[...args,'up','-d','--wait','--no-build'])
  check(name,'-Runtime')
  assert.equal((await (await fetch(api+'health')).json()).mode.toLowerCase(),name)
  const free=name==='free'
  const report=out+'reports/'+(free?'free-coverage':'coverage-report')+'.json'
  const result=run('docker',[...args,'run','--rm','--no-deps','-e','SPRING_PROFILES_ACTIVE='+(free?'free,coverage':'coverage'),
    '-e','JWT_PRIVATE_KEY_PATH=/missing','-e','SPRING_MAIL_HOST=disabled.invalid','backend'],[1])
  assert(!result.includes('Tomcat started'))
  const summary=JSON.parse(readFileSync(report))
  assert.equal(summary.rows.length,10)
  assert.equal(summary.passed,false)
  if(free)assert.equal(new Set(summary.rows.map(r=>r.leagueId+'-'+r.season)).size,10)
  if(!free)assert(summary.rows.every(r=>r.error==='MISSING_KEY'))
  console.log(name,'coverage without web',free?'10 historical pairs, not Real acceptance':'10 MISSING_KEY expected')
}
async function post(ctx,path,data){
  const token=(await (await ctx.request.get(api+'auth/csrf')).json()).data.token
  return ctx.request.post(api+'auth/'+path,{data,headers:{Origin:origin,'X-XSRF-TOKEN':token}})
}
async function create(ctx){
  const email=randomUUID()+'@example.test', password=randomUUID()
  assert.equal((await post(ctx,'register',{email})).status(),202)
  for(let i=0;i<25;i++){
    await new Promise(r=>setTimeout(r,1000))
    const url='http://127.0.0.1:8025/api/v1/'
    const inbox=await (await fetch(url+'messages')).json()
    const mail=inbox.messages.find(m=>m.To.some(t=>t.Address===email))
    if(!mail)continue
    const body=await (await fetch(url+'message/'+mail.ID)).json()
    const token=body.Text.split('#token=')[1].trim().split(/\s/)[0]
    assert.equal((await post(ctx,'verify',{token,password})).status(),204)
    return {email,password}
  }
  throw new Error('Mailpit timeout')
}
const browser=await chromium.launch()
try{
  check('demo','-Runtime')
  const demo=await browser.newContext()
  assert.equal((await post(demo,'login',await create(demo))).status(),200)
  const cookies=await demo.cookies(api)
  const selector=cookies.find(c=>c.name==='football_demo_view')
  const original=cookies.find(c=>c.name==='football_demo_'+selector.value)
  assert(original)
  for(const name of ['real','free']){
    await mode(name)
    assert.equal((await demo.request.get(api+'favorites')).status(),401)
    const other=await browser.newContext()
    await other.addCookies([{...selector,name:'football_'+name+'_view'},
      {...original,name:'football_'+name+'_'+selector.value}])
    assert.equal((await other.request.get(api+'favorites')).status(),401)
    await other.close()
    console.log(name,'rejects demo cookie even under target name')
    if(name==='real'){
      const p=await demo.newPage()
      const resp=await p.request.get(api+'leagues')
      assert.equal(resp.status(),503)
      assert((await resp.json()).error.retryable)
      await p.goto(origin)
      const retry=p.getByRole('button',{name:'Thử lại'})
      const next=p.waitForResponse(r=>r.url()===api+'leagues')
      await retry.click()
      assert.equal((await next).status(),503)
      await p.close()
      console.log('Real empty retry OK')
    }
  }
  const contexts=await Promise.all([1,2].map(()=>browser.newContext({timezoneId:'Asia/Ho_Chi_Minh'})))
  const user=await create(contexts[0])
  const pages=[]
  for(const c of contexts){
    assert.equal((await post(c,'login',user)).status(),200)
    pages.push(await c.newPage())
  }
  const date='2024-08-17'
  const game=(await (await contexts[0].request.get(api+'matches?date='+date+'&tz=Asia%2FHo_Chi_Minh')).json()).data[0]
  for(const [kind,id,url] of [['matches',game.id,origin+'/?date='+date],
    ['teams',game.home.id,origin+'/teams/'+game.home.id+'?seasonId='+game.seasonId]]){
    const selector='[data-favorite="'+kind+'-'+id+'"]'
    for(const [p,q] of [pages,[...pages].reverse()]){
      await p.goto(url)
      for(const value of [true,false]){
        await p.locator(selector).first().click()
        await p.locator(selector+'[aria-pressed="'+value+'"]').first().waitFor()
        await q.goto(url)
        await q.locator(selector+'[aria-pressed="'+value+'"]').first().waitFor()
      }
    }
  }
  console.log('Free favorites 8/8')
  assert.deepEqual(archive,digest('.football-free'))
  assert.deepEqual(archive,digest(out+'archive'))
  console.log('Archives unchanged',archive.length)
} finally { await browser.close() }
