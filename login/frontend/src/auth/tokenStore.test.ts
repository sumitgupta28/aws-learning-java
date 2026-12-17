import { afterEach, describe, expect, it, vi } from 'vitest'
import { getAccessToken, setAccessToken, subscribeToToken } from './tokenStore'

afterEach(() => setAccessToken(null))

describe('tokenStore', () => {
  it('keeps access tokens in memory and not browser storage', () => {
    setAccessToken('access-token')

    expect(getAccessToken()).toBe('access-token')
    expect(localStorage.length).toBe(0)
    expect(sessionStorage.length).toBe(0)
  })

  it('notifies subscribers when the token changes', () => {
    const listener = vi.fn()
    const unsubscribe = subscribeToToken(listener)
    setAccessToken('one')
    unsubscribe()
    setAccessToken('two')

    expect(listener).toHaveBeenCalledOnce()
    expect(listener).toHaveBeenCalledWith('one')
  })
})
