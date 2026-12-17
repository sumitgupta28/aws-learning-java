import type { AxiosAdapter } from 'axios'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { api } from './client'
import { login, logout, register } from './auth'

const originalAdapter = api.defaults.adapter

afterEach(() => {
  localStorage.clear()
  api.defaults.adapter = originalAdapter
})

describe('authentication requests', () => {
  it('sends the country in registration and login payloads', async () => {
    const adapter = vi.fn<AxiosAdapter>(async (config) => ({
      data: config.url?.endsWith('/login')
        ? { accessToken: 'token', tokenType: 'Bearer', expiresInSeconds: 900 }
        : undefined,
      status: 200,
      statusText: 'OK',
      headers: {},
      config,
    }))
    api.defaults.adapter = adapter

    await register({ email: 'ada@example.com', password: 'SecurePass123', regionCode: 'AU' })
    await login({ email: 'ada@example.com', password: 'secret', regionCode: 'NZ' })

    expect(JSON.parse(adapter.mock.calls[0][0].data)).toEqual({
      email: 'ada@example.com',
      password: 'SecurePass123',
      regionCode: 'AU',
    })
    expect(JSON.parse(adapter.mock.calls[1][0].data)).toEqual({
      email: 'ada@example.com',
      password: 'secret',
      regionCode: 'NZ',
    })
  })

  it('adds the persisted country to logout requests', async () => {
    localStorage.setItem('login.countryCode', 'JP')
    api.defaults.adapter = vi.fn<AxiosAdapter>(async (config) => ({
      data: undefined,
      status: 204,
      statusText: 'No Content',
      headers: {},
      config,
    }))

    await logout()

    const config = vi.mocked(api.defaults.adapter!).mock.calls[0][0]
    expect(config.headers['X-Region-Code']).toBe('JP')
  })
})
