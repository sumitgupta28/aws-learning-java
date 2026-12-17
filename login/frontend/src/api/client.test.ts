import axios, { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { getAccessToken, setAccessToken } from '../auth/tokenStore'
import { api, refreshClient } from './client'

const originalApiAdapter = api.defaults.adapter
const originalRefreshAdapter = refreshClient.defaults.adapter

function response<T>(data: T, status: number, config: Parameters<AxiosAdapter>[0]): AxiosResponse<T> {
  return { data, status, statusText: status === 200 ? 'OK' : 'Unauthorized', headers: {}, config }
}

afterEach(() => {
  localStorage.clear()
  setAccessToken(null)
  api.defaults.adapter = originalApiAdapter
  refreshClient.defaults.adapter = originalRefreshAdapter
})

describe('API client', () => {
  it('refreshes once and retries a protected request with the new bearer token', async () => {
    let profileAttempts = 0
    api.defaults.adapter = vi.fn(async (config) => {
      profileAttempts += 1
      if (!config.headers.Authorization) {
        const unauthorized = response({ title: 'Unauthorized' }, 401, config)
        throw new AxiosError('Unauthorized', axios.AxiosError.ERR_BAD_REQUEST, config, undefined, unauthorized)
      }
      expect(config.headers.Authorization).toBe('Bearer renewed-token')
      return response({ email: 'ada@example.com' }, 200, config)
    })
    localStorage.setItem('login.countryCode', 'GB')
    refreshClient.defaults.adapter = vi.fn(async (config) => {
      expect(config.headers['X-Region-Code']).toBe('GB')
      return response({ accessToken: 'renewed-token', tokenType: 'Bearer', expiresInSeconds: 900 }, 200, config)
    })

    const result = await api.get('/api/v1/users/me')

    expect(result.data.email).toBe('ada@example.com')
    expect(profileAttempts).toBe(2)
    expect(refreshClient.defaults.adapter).toHaveBeenCalledOnce()
    expect(getAccessToken()).toBe('renewed-token')
  })
})
