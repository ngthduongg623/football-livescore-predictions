import { test, expect } from '@playwright/test'

test('7 tổ hợp ưu tiên sau lọc', async ({page}) => {
  const viewId='account', meta={mode:'DEMO',confirmedAt:new Date().toISOString()}
  const leagues=['1','2'].map(id=>({id,name:'Giải '+id}))
  const matches=leagues.map(league=>({league,id:league.id,seasonId:'1',home:{id:league.id,name:'Đội '+league.id},
    away:{id:'3',name:'Khách'},status:'FINISHED',score:{home:1,away:0},kickoffAt:meta.confirmedAt}))
  let mask=1
  await page.route('**/api/v1/**',route=>{
    const url=new URL(route.request().url())
    const saved=bit=>mask&bit?[{id:'2'}]:[]
    const data=({'session':{viewId,expiresAt:new Date(Date.now()+60000).toISOString()},leagues,
      favorites:{viewId,matches:saved(1),teams:saved(2),leagues:saved(4)},
      matches:url.searchParams.has('leagueId')?[matches[0]]:matches,
      notifications:{viewId,items:[],unreadCount:0}})[url.pathname.split('/').pop()]
    return route.fulfill({json:{data,meta}})
  })
  for(;mask<=7;mask++){
    await page.goto('/?date=2026-12-28')
    await expect(page.locator('[data-match]').first()).toHaveAttribute('data-match','2')
    await expect(page.locator('[data-match="2"]')).toHaveCount(1)
    await expect(page.locator('[data-priority="2"]')).toHaveCount(mask.toString(2).split('1').length-1)
  }
  await page.getByLabel('Lọc giải đấu').selectOption('1')
  await expect(page.locator('[data-match]')).toHaveCount(1)
})

test('ưu tiên trước phân trang và xóa thứ tự riêng khi đổi phiên', async({page})=>{
  let owner='A'
  const leagues=Array.from({length:21},(_,i)=>({type:'LEAGUE',id:String(i+1),name:'LeagueTest'+(101+i)}))
  await page.route('**/api/v1/**',route=>{
    const url=new URL(route.request().url()),path=url.pathname.split('/').pop()
    const pageNo=Number(url.searchParams.get('page')||1)
    const sorted=owner==='A'&&url.pathname.endsWith('/favorites/search')?[leagues[20],...leagues.slice(0,20)]:leagues
    const data={session:{viewId:owner,expiresAt:new Date(Date.now()+600000).toISOString()},
      favorites:{viewId:owner,teams:[],matches:[],leagues:owner==='A'?[leagues[20]]:[]},
      notifications:{viewId:owner,items:[],unreadCount:0},
      search:{viewId:owner,items:sorted.slice((pageNo-1)*20,pageNo*20),total:21,page:pageNo}}[path]
    return route.fulfill({json:{data,meta:{mode:'DEMO',confirmedAt:new Date().toISOString()}}})
  })
  await page.goto('/search?q=LeagueTest')
  const rows=page.locator('.profile-row')
  await expect(rows.first()).toContainText('Giải yêu thích · LeagueTest121')
  await page.getByText('Trang sau ›').click()
  await expect(rows).toHaveCount(1)
  await expect(rows.first()).toContainText('LeagueTest120')
  owner='B'
  await page.evaluate(()=>dispatchEvent(new StorageEvent('storage',{key:'football-session-change',newValue:'login'})))
  await expect(rows.first()).toContainText('LeagueTest121')
  await expect(rows.first()).not.toContainText('yêu thích')
})
