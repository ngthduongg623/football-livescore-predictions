// Create one client per browser session provider. Never share state during SSR.
export function createPrivateApi(send = fetch) {
  let view = null
  let generation = new AbortController()
  let csrf

  function setView(next) {
    generation.abort()
    generation = new AbortController()
    view = next
    csrf = undefined
  }

  async function request(path, method = 'GET', data) {
    if (!/^(auth|favorites|notifications)(\/|\?|$)/.test(path) || path.includes('..')) {
      throw new TypeError('Invalid private route')
    }
    const scoped = /^(favorites|notifications)(\/|\?|$)/.test(path)
    const { signal } = generation
    const owner = view
    const headers = { Accept: 'application/json' }
    const write = method !== 'GET'
    const stale = () => new DOMException('Phiên đã thay đổi', 'AbortError')
    const ensureCurrent = () => {
      if (signal.aborted) throw stale()
    }
    if (write) {
      // Serialize initial CSRF acquisition so concurrent writes use the same cookie.
      csrf ??= request('auth/csrf').then((result) => result.token)
      const pending = csrf
      try {
        headers['X-XSRF-TOKEN'] = await pending
      } catch (error) {
        ensureCurrent()
        throw error
      } finally {
        // Spring may clear the CSRF cookie after an authenticated write.
        if (csrf === pending) csrf = undefined
      }
      ensureCurrent()
      if (scoped && !owner) throw stale()
      if (owner) headers['X-Session-View'] = owner
    }
    if (data !== undefined) headers['Content-Type'] = 'application/json'
    let response, body
    try {
      response = await send('/api/v1/' + path, {
        method, headers, signal, credentials: 'same-origin', cache: 'no-store',
        redirect: 'error', body: data === undefined ? undefined : JSON.stringify(data),
      })
      ensureCurrent()
      if (response.status !== 204) body = await response.json().catch(() => null)
      ensureCurrent()
    } catch (error) {
      if (signal.aborted || error.name === 'AbortError') throw stale()
      throw Object.assign(new Error('Không thể kết nối'), { code: 'NETWORK', retryable: true })
    }
    if (response.status === 403 || path === 'auth/login' || path === 'auth/logout') csrf = undefined
    if (!response.ok) {
      const { status } = response
      if (status === 401 || (status === 409 && body?.error?.code !== 'VERSION_CONFLICT')) setView(null)
      throw Object.assign(new Error(body?.error?.message || 'Yêu cầu thất bại'), {
        status, code: body?.error?.code, retryable: body?.error?.retryable ?? false,
        retryAfter: response.headers.get('Retry-After'),
      })
    }
    if (path === 'auth/logout') setView(null)
    if (response.status === 204) return null
    if (!body?.data) throw new Error('Phản hồi không hợp lệ')
    if (scoped && (!view || body.data.viewId !== view)) throw stale()
    return scoped && body.meta ? { ...body.data, meta: body.meta } : body.data
  }

  return { setView, request, isolated: () => createPrivateApi(send) }
}
