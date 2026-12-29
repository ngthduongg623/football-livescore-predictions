'use client'
import { useEffect, useRef, useState } from 'react'
import { announceChange } from '../lib/sessionGuard'
import { createPrivateApi } from '../lib/privateApi'

export default function CompleteAccount({ reset = false }) {
  const token = useRef(null)
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const [done, setDone] = useState(false)
  useEffect(() => {
    if (token.current !== null) return
    token.current = new URLSearchParams(location.hash.slice(1)).get('token') || ''
    history.replaceState(history.state, '', location.pathname)
    if (!token.current) setMessage('Thiếu liên kết. Hãy yêu cầu thư mới.')
  }, [])
  async function submit(event) {
    event.preventDefault()
    if (!token.current || busy) return
    setBusy(true)
    const password = new FormData(event.currentTarget).get('password')
    try {
      await createPrivateApi().request(reset ? 'auth/reset-password' : 'auth/verify', 'POST',
        { token: token.current, [reset ? 'newPassword' : 'password']: password })
      if (reset) announceChange()
      token.current = ''
      setDone(true)
      setMessage('Đặt mật khẩu thành công. Hãy đăng nhập lại.')
    } catch (error) { setMessage(error.message) }
    finally { setBusy(false) }
  }
  return (
    <main className="accountCard completeAccount">
      <h1>{reset ? 'Đặt lại mật khẩu' : 'Xác minh email'}</h1>
      <p role="status">{message}</p>
      {!done && <form onSubmit={submit}>
        <label>Mật khẩu mới<input required name="password" autoComplete="new-password" type="password" /></label>
        <p>Dùng từ 15 đến 128 ký tự. {reset && 'Tất cả phiên đăng nhập cũ sẽ kết thúc.'}</p>
        <button className="accountPrimary" disabled={busy}>Xác nhận</button>
      </form>}
      <a href="/">Trở về lịch thi đấu</a>
    </main>
  )
}
