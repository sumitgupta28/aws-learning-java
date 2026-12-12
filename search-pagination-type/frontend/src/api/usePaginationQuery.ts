import { useEffect, useState } from 'react'
import { fetchPagination } from './client'
import type { ApiEnvelope, QueryResult } from './types'

export function usePaginationQuery<P>(strategy: string, request: string, enabled = true) {
  const [state, setState] = useState<QueryResult | null>(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  useEffect(() => {
    if (!enabled) return
    let active = true
    setLoading(true)
    setError('')
    fetchPagination<P>(strategy, new URLSearchParams(request))
      .then((result) => active && setState(result))
      .catch((caught: unknown) => active && setError(caught instanceof Error ? caught.message : 'Request failed'))
      .finally(() => active && setLoading(false))
    return () => { active = false }
  }, [strategy, request, enabled])

  return {
    result: state,
    envelope: state?.envelope as ApiEnvelope<P> | undefined,
    loading,
    error,
  }
}
