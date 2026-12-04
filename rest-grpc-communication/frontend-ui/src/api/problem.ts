import axios from 'axios'
import type { ApiProblem, FieldError, ProblemDetail } from '../types'

const STATUS_TITLES: Record<number, string> = {
  400: 'Invalid order',
  402: 'Payment declined',
  404: 'Not found',
  502: 'Payment service error',
  503: 'Payment service unavailable',
  504: 'Payment timed out',
}

function asNumber(value: unknown): number | undefined {
  return typeof value === 'number' && Number.isFinite(value) ? value : undefined
}

function asString(value: unknown): string | undefined {
  return typeof value === 'string' && value.length > 0 ? value : undefined
}

function asFieldErrors(value: unknown): FieldError[] {
  if (!Array.isArray(value)) return []
  return value
    .filter((e): e is Record<string, unknown> => typeof e === 'object' && e !== null)
    .map((e) => ({ field: String(e.field ?? ''), message: String(e.message ?? '') }))
}

/**
 * Turns anything thrown by the order client into an ApiProblem. Understands RFC 7807 ProblemDetail bodies
 * (application/problem+json) including the order-service extensions, and falls back gracefully for network
 * errors and non-JSON responses (e.g. an nginx 502 HTML page).
 */
export function parseProblem(err: unknown): ApiProblem {
  if (!axios.isAxiosError(err)) {
    return {
      title: 'Unexpected error',
      detail: err instanceof Error ? err.message : String(err),
      errors: [],
      network: false,
    }
  }
  const response = err.response
  if (!response) {
    return {
      title: 'Cannot reach order-service',
      detail: err.code === 'ECONNABORTED' ? 'The request timed out.' : err.message || 'Network error.',
      errors: [],
      network: true,
    }
  }
  const status = response.status
  const data: unknown = response.data
  if (typeof data !== 'object' || data === null) {
    return {
      title: STATUS_TITLES[status] ?? `Request failed (HTTP ${status})`,
      detail: typeof data === 'string' && data.trim() && !data.trim().startsWith('<') ? data.trim() : undefined,
      status,
      errors: [],
      network: false,
    }
  }
  const problem = data as ProblemDetail & Record<string, unknown>
  return {
    title: asString(problem.title) ?? STATUS_TITLES[status] ?? `Request failed (HTTP ${status})`,
    detail: asString(problem.detail),
    status: asNumber(problem.status) ?? status,
    instance: asString(problem.instance),
    orderId: asString(problem.orderId),
    grpcStatus: asString(problem.grpcStatus),
    attempts: asNumber(problem.attempts),
    latencyMs: asNumber(problem.latencyMs),
    errors: asFieldErrors(problem.errors),
    network: false,
  }
}
