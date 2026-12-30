import { test, expect } from '@playwright/test'
import { randomUUID } from 'node:crypto'

test.use({ trace:'off', video:'off', screenshot:'off' })
test('account via Mailpit and Shell', async ({page, request, browser}) => {
  test.setTimeout(225000)
  const email = randomUUID()+'@example.test'
  const pass = randomUUID()
  const button = name => page.getByRole('button',{ name, exact:true })
  let opened
  const link = async (path, passive=false) => {
    let token
    await expect.poll(async () => {
      const inbox = await (await request.get('http://127.0.0.1:8025/api/v1/messages')).json()
      for (const message of inbox.messages.filter(m=>m.To.some(to=>to.Address===email))) {
        const body = await (await request.get('http://127.0.0.1:8025/api/v1/message/'+message.ID)).json()
        token = body.Text.split('/auth/'+path+'#token=')[1]?.trim().split(/\s/)[0]
        if (token && token !== opened) return true
      }
      return false
    },{timeout:30000}).toBe(true)
    const tab = await browser.newPage()
    await tab.goto('http://localhost:3000/auth/'+path+'#token='+token)
    await expect.poll(()=>tab.evaluate(()=>location.hash.length)).toBe(0)
    if (passive) {
      opened=token
      await tab.close()
      return
    }
    await tab.getByLabel('Mật khẩu mới').fill(path==='verify'?pass:pass+'new')
    await tab.getByRole('button',{name:'Xác nhận',exact:true}).click()
    await expect(tab.getByRole('status')).toContainText('thành công')
    await tab.close()
  }
  await page.goto('/?date=2026-12-28')
  await button('Yêu thích').click()
  await button('Hủy').click()
  await expect(button('Yêu thích')).toBeFocused()
  const before = page.url()
  await button('Đăng nhập').click()
  await button('Đăng ký').click()
  await page.getByLabel('Email').fill(email)
  await button('Gửi thư xác minh').click()
  await expect(page.getByRole('dialog')).toContainText('kiểm tra')
  const resendAt=Date.now()+61000
  await link('verify',true)
  const dialog=page.getByRole('dialog')
  const rejected=async()=>{
    await dialog.getByLabel('Mật khẩu').fill(randomUUID())
    await dialog.getByRole('button',{name:'Đăng nhập',exact:true}).click()
    await expect(dialog.getByRole('status')).toContainText('không đúng')
    expect((await page.request.get('/api/v1/auth/session')).status()).toBe(401)
  }
  await button('Trở lại đăng nhập').click()
  await rejected()
  await page.waitForTimeout(Math.max(0,resendAt-Date.now()))
  await button('Gửi lại thư xác minh').click()
  await expect(dialog.getByRole('status')).toContainText('kiểm tra')
  const nextMailAt=Date.now()+61000
  await link('verify')
  await button('Hủy').click()
  const login = async password => {
    await button('Đăng nhập').click()
    const form = page.getByRole('dialog')
    await form.getByLabel('Email').fill(email)
    await form.getByLabel('Mật khẩu').fill(password)
    await form.getByRole('button',{name:'Đăng nhập',exact:true}).click()
    await expect(button('Đăng xuất')).toBeVisible()
    expect(page.url()).toBe(before)
  }
  await login(pass)
  await page.reload()
  await button('Đăng xuất').click()
  await button('Đăng nhập').click()
  await button('Quên mật khẩu').click()
  await page.getByLabel('Email').fill(email)
  // Exercise the real delivery cooldown without changing application limits.
  await page.waitForTimeout(Math.max(0, nextMailAt - Date.now()))
  await button('Gửi thư đặt lại').click()
  await link('reset')
  await button('Hủy').click()
  await button('Đăng nhập').click()
  await dialog.getByLabel('Email').fill(email)
  await rejected()
  await button('Hủy').click()
  await login(pass+'new')
})

test('duplicate verified registration with available mail quota',async({page,request})=>{
  test.setTimeout(110000)
  const email=randomUUID()+'@example.test', password=randomUUID()
  const button=name=>page.getByRole('button',{name,exact:true})
  const dialog=page.getByRole('dialog')
  await page.goto('/')
  await button('Đăng nhập').click()
  await button('Đăng ký').click()
  await dialog.getByLabel('Email').fill(email)
  await button('Gửi thư xác minh').click()
  const status=dialog.getByRole('status')
  await expect(status).toContainText('kiểm tra')
  const generic=await status.innerText()
  const ready=Date.now()+61000
  const mailbox='http://127.0.0.1:8025/api/v1/'
  let link
  await expect.poll(async()=>{
    const inbox=await (await request.get(mailbox+'messages')).json()
    const mail=inbox.messages.find(m=>m.To.some(t=>t.Address===email))
    if(!mail)return false
    const body=await (await request.get(mailbox+'message/'+mail.ID)).json()
    link=body.Text.match(/http:\/\/localhost:3000\/auth\/verify#token=[\w-]+/)?.[0]
    return !!link
  },{timeout:25000}).toBe(true)
  await page.goto(link)
  await page.getByLabel('Mật khẩu mới').fill(password)
  await button('Xác nhận').click()
  await expect(page.getByRole('status')).toContainText('thành công')
  await page.goto('/')
  await button('Đăng nhập').click()
  await button('Đăng ký').click()
  await dialog.getByLabel('Email').fill(email)
  await page.waitForTimeout(Math.max(0,ready-Date.now()))
  await button('Gửi thư xác minh').click()
  await expect(status).toHaveText(generic)
  expect((await page.request.get('/api/v1/auth/session')).status()).toBe(401)
  await button('Trở lại đăng nhập').click()
  await dialog.getByLabel('Mật khẩu').fill(password)
  await dialog.getByRole('button',{name:'Đăng nhập',exact:true}).click()
  await expect(button('Đăng xuất')).toBeVisible()
})
