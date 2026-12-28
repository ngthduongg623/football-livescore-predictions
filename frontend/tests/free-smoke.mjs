import assert from 'node:assert/strict'
import { chromium } from 'playwright'

const browser=await chromium.launch({headless:true})
try {
  const page=await browser.newPage({timezoneId:'Asia/Ho_Chi_Minh',viewport:{width:390,height:820}})
  const root='http://localhost:3000'
  const errors=[]
  page.on('pageerror',error=>errors.push(error.name))
  const api=async path=>{
    const response=await page.request.get(root+'/api/v1/'+path)
    assert.equal(response.status(),200,path)
    const body=await response.json()
    assert.equal(body.meta.mode,'FREE')
    return body.data
  }
  await page.goto(root)
  await page.getByText(/Dữ liệu thật · Free/).waitFor()
  await page.locator('a[data-match]').first().waitFor()
  assert.equal(await page.getByLabel('Ngày thi đấu').inputValue(),'2024-08-17')
  const leagues=await api('leagues')
  assert.equal(leagues.length,5)
  for(const league of leagues){
    assert.deepEqual(league.seasons.map(s=>s.label),['2024/2025','2023/2024'])
    for(const season of league.seasons) {
      for(const stage of season.stages){
        const table=await api('leagues/'+league.id+'/standings?seasonId='+season.id+'&stageId='+stage.id)
        assert.equal(table.rows.length,stage.hasTable?(['Ligue 1','Bundesliga'].includes(league.name)?18:20):0)
      }
    }
  }
  const match=page.locator('a[data-match]').filter({hasText:'Manchester United'}).first()
  await match.click()
  await page.getByText('Sút trúng đích',{exact:true}).first().waitFor()
  await page.goBack()
  await page.getByRole('link',{name:'Premier League'}).first().click()
  await page.getByRole('table').getByRole('link').first().click()
  await page.getByText('Chưa có dữ liệu đội hình cho mùa này.').waitFor()
  await page.getByRole('link',{name:'Mùa 2023/24'}).click()
  await page.locator('a[data-match]').first().waitFor()
  assert.equal(await page.getByLabel('Ngày thi đấu').inputValue(),'2023-08-12')
  await page.goto(root+'/?date=2024-05-28')
  await page.getByRole('link',{name:/Bundesliga.*Vòng trụ hạng/}).click()
  await page.getByText(/Vòng trụ hạng không có bảng xếp hạng/).waitFor()
  assert.deepEqual(errors,[])
  console.log('Free Docker UI passed: 5 leagues, 10 seasons, match, standings, team, history')
} finally {
  await browser.close()
}
