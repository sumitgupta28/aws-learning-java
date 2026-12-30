import { beforeEach, describe, expect, it, vi } from 'vitest'
import { apiFetch } from './apiFetch'

beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=test-xsrf; path=/'
  vi.restoreAllMocks()
})

describe('apiFetch', () => {
  it('includes credentials and CSRF on mutations', async () => {
    const fetchMock = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValue(new Response(JSON.stringify({ ok: true }), { status: 200 }))

    await apiFetch('/api/orders', {
      method: 'POST',
      body: JSON.stringify({ item: 'Keyboard', quantity: 1 }),
    })

    const init = fetchMock.mock.calls[0][1]
    const headers = init?.headers as Headers
    expect(init?.credentials).toBe('include')
    expect(headers.get('X-XSRF-TOKEN')).toBe('test-xsrf')
    expect(headers.get('Content-Type')).toBe('application/json')
  })

  it('does not attach CSRF on reads', async () => {
    const fetchMock = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValue(new Response(JSON.stringify([]), { status: 200 }))

    await apiFetch('/api/orders')

    const headers = fetchMock.mock.calls[0][1]?.headers as Headers
    expect(headers.has('X-XSRF-TOKEN')).toBe(false)
  })

  it('dispatches auth-required and throws on 401', async () => {
    const handler = vi.fn()
    window.addEventListener('auth:required', handler)
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ message: 'Please sign in again' }), {
        status: 401,
      }),
    )

    await expect(apiFetch('/api/user')).rejects.toMatchObject({
      status: 401,
      message: 'Please sign in again',
    })
    expect(handler).toHaveBeenCalledOnce()
    window.removeEventListener('auth:required', handler)
  })
})
