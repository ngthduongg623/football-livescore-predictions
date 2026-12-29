import { it, expect, vi } from 'vitest'
import { render, screen, fireEvent } from '@testing-library/react'
import AuthDialog from '../../components/AuthDialog'

it('keeps context on cancel and does not auto-submit', () => {
  const close = vi.fn(), request = vi.fn()
  const url = location.href
  render(<AuthDialog close={close} api={{request}} onLogin={vi.fn()} />)
  fireEvent.click(screen.getByText('Hủy'))
  expect(close).toHaveBeenCalled()
  expect(request).not.toHaveBeenCalled()
  expect(location.href).toEqual(url)
})

it('offers resend on failed login without saving', async () => {
  const request = vi.fn().mockRejectedValueOnce(new Error('Sai thông tin')).mockResolvedValue({})
  render(<AuthDialog close={vi.fn()} api={{request}} onLogin={vi.fn()} />)
  fireEvent.change(screen.getByLabelText('Email'), {target:{value:'a@example.test'}})
  fireEvent.change(screen.getByLabelText('Mật khẩu'), {target:{value:'sample password'}})
  fireEvent.submit(screen.getByLabelText('Email').form)
  expect(await screen.findByText('Sai thông tin')).toBeTruthy()
  fireEvent.click(screen.getByText('Gửi lại thư xác minh'))
  expect(request.mock.calls.map(call => call[0])).toEqual(['auth/login','auth/verification/resend'])
})
