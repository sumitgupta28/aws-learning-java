import { useCallback, useEffect, useRef, useState } from 'react'
import { errorMessage } from '../api/client'

interface Polled<T> {
  data: T | null
  error: string | null
  refresh: () => void
}

/** Calls `fetcher` now and every `intervalMs`, skipping ticks while the browser tab is hidden. */
export function usePolling<T>(fetcher: () => Promise<T>, intervalMs: number): Polled<T> {
  const [data, setData] = useState<T | null>(null)
  const [error, setError] = useState<string | null>(null)
  const fetcherRef = useRef(fetcher)
  fetcherRef.current = fetcher

  const refresh = useCallback(() => {
    fetcherRef
      .current()
      .then((d) => {
        setData(d)
        setError(null)
      })
      .catch((err) => setError(errorMessage(err)))
  }, [])

  useEffect(() => {
    refresh()
    const id = setInterval(() => {
      if (!document.hidden) refresh()
    }, intervalMs)
    return () => clearInterval(id)
  }, [refresh, intervalMs])

  return { data, error, refresh }
}
