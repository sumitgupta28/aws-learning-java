import { useEffect, useState } from 'react'
import { fetchClusterStatus, getErrorMessage } from './api'
import type { ClusterStatus } from './types'

/** Polls cluster status on a one-second cadence, starting the next request after the previous one finishes. */
export function useClusterStatus() {
  const [cluster, setCluster] = useState<ClusterStatus | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [refreshKey, setRefreshKey] = useState(0)

  useEffect(() => {
    let active = true
    let timer: ReturnType<typeof setTimeout> | undefined
    const controller = new AbortController()

    const poll = async () => {
      try {
        const status = await fetchClusterStatus(controller.signal)
        if (active) {
          setCluster(status)
          setError(null)
        }
      } catch (requestError) {
        if (active && !controller.signal.aborted) {
          setError(getErrorMessage(requestError))
        }
      } finally {
        if (active) timer = setTimeout(poll, 1000)
      }
    }

    void poll()
    return () => {
      active = false
      controller.abort()
      if (timer) clearTimeout(timer)
    }
  }, [refreshKey])

  return { cluster, error, refresh: () => setRefreshKey((key) => key + 1) }
}
