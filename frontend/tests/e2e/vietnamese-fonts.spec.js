import {test,expect} from '@playwright/test'
const lower='a ă â b c d đ e ê g h i k l m n o ô ơ p q r s t u ư v x y Đội tuyển Việt Nam • Nguyễn Quang Hải • Tỷ số • Giải vô địch aàáảãạ ăằắẳẵặ âầấẩẫậ eèéẻẽẹ êềếểễệ iìíỉĩị oòóỏõọ ôồốổỗộ ơờớởỡợ uùúủũụ ưừứửữự yỳýỷỹỵ đ 0123456789'
for(const fallback of [false,true])test('phông tiếng Việt '+(fallback?'dự phòng':'chính'),async({page},info)=>{
  if(fallback)await page.route('**/fonts/BeVietnamPro*',route=>route.abort())
  await page.goto('/settings')
  await expect(page.getByRole('radio',{name:'Sáng'})).toBeChecked()
  const cdp=await page.context().newCDPSession(page)
  await cdp.send('DOM.enable')
  await cdp.send('CSS.enable')
  await page.evaluate(text=>{
    // Keep the font samples outside the React subtree that updates with the session.
    const main=document.createElement('section')
    document.body.append(main)
    for(const weight of [400,600,700,900])for(const style of ['normal','italic'])for(const form of ['NFC','NFD']){
      const p=document.createElement('p')
      Object.assign(p.style,{fontWeight:String(weight),fontStyle:style,fontSize:'18px',lineHeight:'1.65'})
      p.textContent=(text+' '+text.toUpperCase()).normalize(form)
      p.className='sample'
      main.append(p)
    }
  },lower)
  await page.evaluate(async()=>{document.body.offsetHeight;await document.fonts.ready})
  const {root}=await cdp.send('DOM.getDocument')
  const {nodeIds}=await cdp.send('DOM.querySelectorAll',{nodeId:root.nodeId,selector:'.sample'})
  expect(nodeIds).toHaveLength(16)
  for(const nodeId of nodeIds){
    const {fonts}=await cdp.send('CSS.getPlatformFontsForNode',{nodeId})
    expect(fonts.length).toBeGreaterThan(0)
    for(const font of fonts){
      expect(font.isCustomFont).toBe(true)
      expect(font.familyName).toContain(fallback?'Noto Sans':'Be Vietnam Pro')
    }
  }
  for(const theme of ['light','dark'])for(const width of [320,1280]){
    await page.setViewportSize({width,height:800})
    await page.evaluate(value=>document.documentElement.dataset.theme=value,theme)
    expect(await page.evaluate(()=>document.documentElement.scrollWidth)).toBeLessThanOrEqual(width)
    await page.screenshot({path:info.outputPath(theme+'-'+width+'.png'),fullPage:true})
  }
})

const phrase='Đội tuyển Việt Nam • Nguyễn Quang Hải • Tỷ số • Giải vô địch'
for(const fallback of [false,true])test('câu mẫu trên ba trang '+(fallback?'dự phòng':'chính'),async({page},info)=>{
  test.setTimeout(120000)
  if(fallback)await page.route('**/fonts/BeVietnamPro*',route=>route.abort())
  const viewId='font-check', confirmedAt=new Date().toISOString(), expiresAt=new Date(Date.now()+600000).toISOString()
  await page.route('**/api/v1/**',route=>{
    const path=new URL(route.request().url()).pathname.split('/').pop()
    const item={id:'1',fixtureId:'1',home:'Việt Nam',away:'Nhật Bản',kind:'SCORE',label:'Tỷ số',confirmedAt,expiresAt}
    const data={session:{viewId,expiresAt},favorites:{viewId,teams:[],leagues:[],matches:[]},
      notifications:{viewId,items:[item],unreadCount:1},preferences:{viewId,items:[]},config:{supported:false},
      leagues:[],matches:[]}[path]
    return route.fulfill({json:{data,meta:{mode:'DEMO',confirmedAt}}})
  })
  const cdp=await page.context().newCDPSession(page)
  await cdp.send('DOM.enable')
  await cdp.send('CSS.enable')
  for(const [name,path] of [['schedule','/?date=2026-12-28'],['inbox','/notifications'],['settings','/settings']]){
    await page.goto(path)
    await expect(page.locator('.noticeBell')).toBeVisible()
    if(name==='inbox')await expect(page.locator('[data-inbox]')).toHaveCount(1)
    await page.locator('main h1').first().evaluate(el=>{
      const p=document.createElement('p')
      p.id='font-check'
      p.style.backgroundColor='var(--surface)'
      el.after(p)
    })
    const sample=page.locator('#font-check')
    for(const theme of ['light','dark'])for(const width of [320,1280]){
      await page.setViewportSize({width,height:800})
      await page.evaluate(value=>document.documentElement.dataset.theme=value,theme)
      let reference
      for(const form of ['NFC','NFD']){
        await sample.evaluate(async(el,text)=>{
          el.textContent=text
          el.offsetHeight
          await document.fonts.ready
        },phrase.normalize(form))
        const {root}=await cdp.send('DOM.getDocument')
        const {nodeId}=await cdp.send('DOM.querySelector',{nodeId:root.nodeId,selector:'#font-check'})
        const {fonts}=await cdp.send('CSS.getPlatformFontsForNode',{nodeId})
        expect(fonts.length).toBeGreaterThan(0)
        for(const font of fonts){
          expect(font.isCustomFont).toBe(true)
          expect(font.familyName).toContain(fallback?'Noto Sans':'Be Vietnam Pro')
        }
        expect(await sample.evaluate(el=>el.scrollHeight<=el.clientHeight && el.scrollWidth<=el.clientWidth)).toBe(true)
        const png=await sample.screenshot({animations:'disabled',path:info.outputPath([name,theme,width,form].join('-')+'.png')})
        if(reference){
          const different=await page.evaluate(async images=>{
            const [a,b]=await Promise.all(images.map(async src=>{
              const img=new Image()
              img.src='data:image/png;base64,'+src
              await img.decode()
              const canvas=new OffscreenCanvas(img.width,img.height).getContext('2d')
              canvas.drawImage(img,0,0)
              return canvas.getImageData(0,0,img.width,img.height)
            }))
            if(a.width!==b.width||a.height!==b.height)return -1
            return a.data.reduce((count,v,i)=>count+Number(v!==b.data[i]),0)
          },[reference,png].map(buf=>buf.toString('base64')))
          expect(different,name+' '+theme+' '+width).toBe(0)
        }
        reference=png
      }
    }
  }
})
