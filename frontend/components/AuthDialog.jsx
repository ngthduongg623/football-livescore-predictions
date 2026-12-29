'use client'
import { useEffect, useRef, useState } from 'react'

const actions = {
  login: ['Đăng nhập', 'login'],
  register: ['Gửi thư xác minh', 'register'],
  forgot: ['Gửi thư đặt lại', 'forgot-password'],
  resend: ['Gửi lại thư xác minh', 'verification/resend'],
}

export default function AuthDialog({ api, close, onLogin, favorite }) {
  const [step, setStep] = useState('login')
  const [message, setMessage] = useState('')
  const [email, setEmail] = useState('')
  const [busy, setBusy] = useState(false)
  const dialog = useRef(null)
  useEffect(() => {
    dialog.current.showModal?.()
  }, [])

  function switchTo(next) {
    setMessage('')
    setStep(next)
  }

  async function submit(action) {
    if (busy) return
    setBusy(true)
    setMessage('')
    const started = Date.now()
    const body = { email }
    if (action === 'login') body.password = dialog.current.querySelector('[name=password]').value
    try {
      const data = await api.request('auth/' + actions[action][1], 'POST', body)
      if (action === 'login') {
        onLogin(data, started)
        close()
      } else {
        setMessage('Nếu đủ điều kiện, hãy kiểm tra email và thư rác. Bạn có thể yêu cầu gửi lại sau 60 giây.')
      }
    } catch (error) {
      setMessage(error.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <dialog className="accountCard" ref={dialog} aria-labelledby="accountTitle"
      onCancel={event => { event.preventDefault(); if (!busy) close() }}>
      <h2 id="accountTitle">{step === 'login' ? 'Đăng nhập' : step === 'register' ? 'Đăng ký' : 'Quên mật khẩu'}</h2>
      {favorite && <p>Đăng nhập để lưu đội và trận yêu thích.</p>}
      {step === 'register' && <p>Mở thư xác minh để tự đặt mật khẩu.</p>}
      <form onSubmit={event => { event.preventDefault(); submit(step) }}>
        <label>Email<input type="email" required autoComplete="email" value={email}
          onChange={event => setEmail(event.target.value)} /></label>
        {step === 'login' && <label>Mật khẩu<input type="password" name="password" required autoComplete="current-password" /></label>}
        <p role="status">{message}</p>
        <button disabled={busy} className="accountPrimary">{actions[step][0]}</button>
      </form>
      <div className="accountOptions">
        {step === 'login' ? <>
          <button disabled={busy} onClick={() => switchTo('register')}>Đăng ký</button>
          <button disabled={busy} onClick={() => switchTo('forgot')}>Quên mật khẩu</button>
        </> : <button disabled={busy} onClick={() => switchTo('login')}>Trở lại đăng nhập</button>}
        {step !== 'forgot' && <button disabled={busy || !email} onClick={() => submit('resend')}>Gửi lại thư xác minh</button>}
        <button disabled={busy} onClick={close}>Hủy</button>
      </div>
    </dialog>
  )
}
