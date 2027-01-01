import {test,expect} from '@playwright/test'
test('đọc tất cả giữ mã thử lại và cách ly phiên',async({page,context})=>{
  const viewId='account',meta={stale:true,confirmedAt:new Date().toISOString()}
  const ids=[]
  let member=true,count=25
  await context.route('**/api/v1/**',route=>{
    const req=route.request(),path=new URL(req.url()).pathname.split('/').pop()
    if(path==='session'&&!member)return route.fulfill({status:401,json:{}})
    if(path==='read-all'){
      ids.push(req.postDataJSON().operationId)
      if(ids.length===1)return route.fulfill({status:503,json:{error:{message:'Lỗi ghi'}}})
      count=1
      return route.fulfill({status:204})
    }
    const items=Array.from({length:count},(_,i)=>({id:String(i),kind:'SCORE',fixtureId:'1',home:'X',away:'Y',league:'G',
      season:'2026',confirmedAt:meta.confirmedAt,expiresAt:new Date(Date.now()+60000).toISOString()}))
    const data=({session:{viewId,expiresAt:new Date(Date.now()+60000).toISOString()},csrf:{token:'abc'},
      favorites:{viewId,teams:[],leagues:[],matches:[]},notifications:{viewId,items,unreadCount:count}})[path]
    return route.fulfill({json:{data,meta}})
  })
  await page.goto('/notifications')
  await expect(page.getByText(/Dữ liệu trễ/).first()).toBeVisible()
  await expect(page.locator('[data-inbox]')).toHaveCount(25)
  count=26
  await page.getByRole('button',{name:'Đánh dấu tất cả đã đọc'}).click()
  await page.getByRole('button',{name:'Thử lại'}).click()
  await expect(page.locator('[data-inbox]')).toHaveCount(1)
  expect(ids[0]).toBeTruthy()
  expect(ids[1]).toBe(ids[0])
  const other=await context.newPage()
  await other.goto('/settings')
  member=false
  await other.evaluate(()=>localStorage.setItem('football-session-change','logout'))
  await expect(page.locator('[data-inbox]')).toHaveCount(0)
})

test('20 lần đồng bộ lịch, chi tiết, chuông và hộp tin', async ({browser}) => {
  test.setTimeout(90000)
  let n=0, stale=false
  const viewId='account', start=Date.now()
  const league={id:'1',name:'G'}
  const pages=await Promise.all(['/?date=2026-12-28','/matches/1','/notifications'].map(async path=>{
    const page=await browser.newPage()
    await page.clock.install({time:start})
    await page.route('**/api/v1/**',route=>{
      const confirmedAt=new Date(start+n*10000).toISOString()
      const expiresAt=new Date(start+3600000).toISOString()
      const score={home:n,away:0}
      const match={id:'1',seasonId:'1',league,home:{id:'1',name:'X'},away:{id:'2',name:'Y'},
        status:'FIRST_HALF',score,kickoffAt:new Date(start).toISOString(),events:[],stats:{home:{},away:{}}}
      const items=Array.from({length:n},(_,i)=>({id:String(n-i),fixtureId:'1',home:'X',away:'Y',league:'G',
        confirmedAt,expiresAt,kind:'SCORE',change:{home:n-i,away:0}}))
      const data={session:{viewId,expiresAt},favorites:{viewId,matches:[],teams:[],leagues:[]},leagues:[league],
        matches:[match],1:match,notifications:{viewId,items,unreadCount:n}}[new URL(route.request().url()).pathname.split('/').pop()]
      return route.fulfill({json:{data,meta:{mode:'REAL',confirmedAt,stale}}})
    })
    await page.goto(path)
    await expect(page.locator('.noticeBell')).toBeVisible()
    return page
  }))
  const tick=ms=>Promise.all(pages.map(p=>p.clock.fastForward(ms)))
  try {
    for(n=1;n<=20;n++){
      await tick(10001)
      await Promise.all(pages.map(p=>expect(p.locator('.noticeBell b')).toHaveText(String(n))))
      for(const p of pages.slice(0,2)) await expect(p.locator('[data-score]')).toHaveText(n+'–0')
      await expect(pages[2].locator('[data-inbox]').first()).toContainText(n+'–0')
    }
    n=20
    stale=true
    for(let i=0;i<13;i++){
      await tick(10001)
      await pages[2].waitForTimeout(60)
    }
    await expect(pages[2].getByText(/Dữ liệu trễ/)).toBeVisible()
    await expect(pages[2].locator('[data-inbox]')).toHaveCount(20)
    stale=false
    n=34
    await tick(10001)
    await expect(pages[2].getByText(/Dữ liệu trễ/)).toHaveCount(0)
  } finally { await Promise.all(pages.map(p=>p.close())) }
})

test('ẩn tin và bộ đếm đúng hạn khi trang vẫn mở',async({page})=>{
  const start=Date.now(),viewId='owner'
  await page.clock.install({time:start})
  await page.clock.pauseAt(start+1000)
  let expired=false
  const expiresAt=new Date(start+6000).toISOString()
  await page.route('**/api/v1/**',r=>{
    const items=expired?[]:[{id:'1',home:'X',away:'Y',expiresAt,confirmedAt:new Date(start).toISOString()}]
    const data={session:{viewId,expiresAt:new Date(start+60000).toISOString()},favorites:{viewId,matches:[],leagues:[],teams:[]},
      notifications:{viewId,items,unreadCount:items.length,nextUnreadExpiry:expired?null:expiresAt}}[new URL(r.request().url()).pathname.split('/').pop()]
    return r.fulfill({json:{data,meta:{}}})
  })
  await page.goto('/notifications')
  await expect(page.locator('.noticeBell b')).toHaveText('1')
  await page.clock.fastForward(4999)
  await expect(page.locator('[data-inbox]')).toHaveCount(1)
  expired=true
  await page.clock.fastForward(1)
  await expect(page.locator('[data-inbox]')).toHaveCount(0)
  await expect(page.locator('.noticeBell b')).toHaveCount(0)
})

test('mở tin trang hai, đọc một lần và quay về đúng vị trí',async({page})=>{
  const viewId='account', confirmedAt=new Date().toISOString(),expiresAt=new Date(Date.now()+3600000).toISOString()
  let reads=0
  await page.route('**/api/v1/**',r=>{
    const url=new URL(r.request().url()),path=url.pathname.split('/').pop()
    if(path==='read'){
      expect(url.pathname).toBe('/api/v1/notifications/23/read')
      reads++
      return r.fulfill({status:204})
    }
    if(!['session','csrf','favorites','notifications'].includes(path))return r.continue()
    const start=url.searchParams.has('before')?20:0
    const size=Math.min(25-start,Number(url.searchParams.get('limit') || 20))
    const items=Array.from({length:size},(_,i)=>({id:String(start+i),fixtureId:'1',home:'X',away:'Y',
      confirmedAt,expiresAt,readAt:reads && start+i===23?confirmedAt:null}))
    const data={session:{viewId,expiresAt},csrf:{token:'token'},favorites:{viewId,teams:[],matches:[],leagues:[]},
      notifications:{viewId,items,nextCursor:start?null:'19',unreadCount:25-reads}}[path]
    return r.fulfill({json:{data,meta:{confirmedAt}}})
  })
  await page.goto('/notifications')
  await expect(page.locator('[data-inbox]')).toHaveCount(20)
  await page.getByRole('button',{name:'Tải thêm'}).click()
  await expect(page.locator('[data-inbox]')).toHaveCount(25)
  await page.locator('#notice-23').click()
  await page.getByRole('link',{name:'Trở về thông báo'}).first().click()
  await expect(page.locator('#notice-23')).toBeFocused()
  await expect(page.locator('.noticeBell b')).toHaveText('24')
  expect(reads).toBe(1)
})

test('hết hạn ngoại tuyến ngoài trang không lặp yêu cầu, kết nối lại đồng bộ chuông',async({page})=>{
  await page.clock.install()
  const viewId='offline', now=Date.now(), later=new Date(now+600000).toISOString()
  let count=21, requests=0
  await page.route('**/api/v1/**',route=>{
    const path=new URL(route.request().url()).pathname.split('/').pop()
    if(path==='notifications')requests++
    const item={id:'1',kind:'SCORE',fixtureId:'1',home:'X',away:'Y',league:'G',season:'2026',
      confirmedAt:new Date(now).toISOString(),expiresAt:later}
    const data={session:{viewId,expiresAt:later},favorites:{viewId,teams:[],matches:[],leagues:[]},
      notifications:{viewId,items:[item],unreadCount:count,nextUnreadExpiry:count===21?new Date(now+5000).toISOString():later}}[path]
    return route.fulfill({json:{data,meta:{serverTime:new Date(now).toISOString()}}})
  })
  await page.goto('/notifications')
  await expect(page.locator('.noticeBell b')).toHaveText('21')
  await page.evaluate(()=>{Object.defineProperty(navigator,'onLine',{value:false,configurable:true})})
  const before=requests
  await page.clock.runFor(7000)
  await expect(page.locator('.noticeBell b')).toHaveCount(0)
  await expect(page.locator('.noticeBell')).toBeVisible()
  expect(requests).toBe(before)
  count=20
  await page.evaluate(()=>{delete navigator.onLine;dispatchEvent(new Event('online'))})
  await expect(page.locator('.noticeBell b')).toHaveText('20')
})
