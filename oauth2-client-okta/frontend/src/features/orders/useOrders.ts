import { useCallback, useEffect, useState } from 'react'
import { ApiError, apiFetch } from '../../api/apiFetch'
import type { CreateOrderRequest, Order } from '../../types'

export function useOrders(enabled: boolean) {
  const [orders, setOrders] = useState<Order[]>([])
  const [loading, setLoading] = useState(false)
  const [loaded, setLoaded] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [createError, setCreateError] = useState<string | null>(null)
  const [success, setSuccess] = useState<string | null>(null)

  const clear = useCallback(() => {
    setOrders([])
    setError(null)
    setCreateError(null)
    setSuccess(null)
    setLoading(false)
    setLoaded(false)
    setSubmitting(false)
  }, [])

  const reload = useCallback(async () => {
    if (!enabled) return

    setLoading(true)
    setError(null)
    try {
      setOrders(await apiFetch<Order[]>('/api/orders'))
    } catch (requestError) {
      if (!(requestError instanceof ApiError && requestError.status === 401)) {
        setError(message(requestError, 'Unable to load orders'))
      }
      setOrders([])
    } finally {
      setLoading(false)
      setLoaded(true)
    }
  }, [enabled])

  const create = useCallback(
    async (request: CreateOrderRequest) => {
      setSubmitting(true)
      setCreateError(null)
      setSuccess(null)
      try {
        const created = await apiFetch<Order>('/api/orders', {
          method: 'POST',
          body: JSON.stringify(request),
        })
        setOrders((current) => [created, ...current])
        setSuccess(`Order ${created.id.slice(0, 8)} created`)
        return true
      } catch (requestError) {
        setCreateError(message(requestError, 'Unable to create order'))
        return false
      } finally {
        setSubmitting(false)
      }
    },
    [],
  )

  useEffect(() => {
    if (!enabled) return

    let active = true
    void apiFetch<Order[]>('/api/orders')
      .then((result) => {
        if (!active) return
        setOrders(result)
        setError(null)
      })
      .catch((requestError: unknown) => {
        if (!active) return
        if (!(requestError instanceof ApiError && requestError.status === 401)) {
          setError(message(requestError, 'Unable to load orders'))
        }
        setOrders([])
      })
      .finally(() => {
        if (active) setLoaded(true)
      })

    return () => {
      active = false
    }
  }, [enabled])

  return {
    orders,
    loading: loading || (enabled && !loaded),
    submitting,
    error,
    createError,
    success,
    create,
    reload,
    clear,
  }
}

function message(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback
}
