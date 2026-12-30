import { useCallback, useEffect, useState } from 'react'
import { ApiError, apiFetch } from '../../api/apiFetch'
import type { UserProfile } from '../../types'

export type SessionStatus = 'loading' | 'authenticated' | 'signed-out'

export function useSession() {
  const [status, setStatus] = useState<SessionStatus>('loading')
  const [user, setUser] = useState<UserProfile | null>(null)
  const [error, setError] = useState<string | null>(null)

  const reset = useCallback(() => {
    setUser(null)
    setStatus('signed-out')
    setError(null)
  }, [])

  const logout = useCallback(async () => {
    try {
      await apiFetch('/api/logout', { method: 'POST' })
    } finally {
      reset()
      window.location.assign(window.location.origin)
    }
  }, [reset])

  useEffect(() => {
    let active = true
    void apiFetch<UserProfile>('/api/user')
      .then((profile) => {
        if (!active) return
        setUser(profile)
        setStatus('authenticated')
        setError(null)
      })
      .catch((requestError: unknown) => {
        if (!active) return
        if (requestError instanceof ApiError && requestError.status === 401) {
          reset()
          return
        }
        setUser(null)
        setStatus('signed-out')
        setError(errorMessage(requestError))
      })
    window.addEventListener('auth:required', reset)
    return () => {
      active = false
      window.removeEventListener('auth:required', reset)
    }
  }, [reset])

  return { status, user, error, logout }
}

function errorMessage(error: unknown): string {
  return error instanceof Error ? error.message : 'Unable to check the session'
}
