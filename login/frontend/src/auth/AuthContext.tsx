import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { login as loginRequest, logout as logoutRequest } from '../api/auth'
import { refreshSession } from '../api/client'
import type { Credentials } from '../api/types'
import { getAccessToken, setAccessToken, subscribeToToken } from './tokenStore'

type AuthStatus = 'loading' | 'authenticated' | 'anonymous'

interface AuthContextValue {
  status: AuthStatus
  isAuthenticated: boolean
  login: (credentials: Credentials) => Promise<void>
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>(getAccessToken() ? 'authenticated' : 'loading')

  useEffect(() => {
    return subscribeToToken((token) => {
      setStatus(token ? 'authenticated' : 'anonymous')
    })
  }, [])

  useEffect(() => {
    let active = true
    if (!getAccessToken()) {
      refreshSession()
        .then(() => active && setStatus('authenticated'))
        .catch(() => active && setStatus('anonymous'))
    }
    return () => {
      active = false
    }
  }, [])

  const value = useMemo<AuthContextValue>(() => ({
    status,
    isAuthenticated: status === 'authenticated',
    async login(credentials) {
      const response = await loginRequest(credentials)
      setAccessToken(response.accessToken)
    },
    async logout() {
      try {
        await logoutRequest()
      } finally {
        setAccessToken(null)
      }
    },
  }), [status])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext)
  if (!context) throw new Error('useAuth must be used inside AuthProvider')
  return context
}
