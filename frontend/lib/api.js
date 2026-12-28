export async function getData(path, params = {}, signal) {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(params)) {
    if (value != null && value !== '') query.set(key, value)
  }
  const url = '/api/v1/' + path.replace(/^\//, '') + (query.size ? '?' + query : '')
  const response = await fetch(url, { signal, cache: 'no-store' })
  const body = await response.json().catch(() => null)
  if (!response.ok || !body?.meta) {
    const error = body?.error
    throw Object.assign(new Error(error?.message ?? 'Không thể tải dữ liệu'), {
      retryable: error?.retryable ?? true,
      code: error?.code,
      supportedRanges: error?.supportedRanges,
    })
  }
  return body
}

export function createLatestRequest(accept, reject) {
  let current
  async function load(request) {
    current?.abort()
    const controller = new AbortController()
    current = controller
    let data
    try {
      data = await request(controller.signal)
    } catch (error) {
      if (!controller.signal.aborted) {
        reject(error.retryable === undefined
          ? { message: 'Mất kết nối', retryable: true }
          : error)
      }
      return
    }
    if (!controller.signal.aborted) accept(data)
  }
  load.cancel = () => current?.abort()
  return load
}
