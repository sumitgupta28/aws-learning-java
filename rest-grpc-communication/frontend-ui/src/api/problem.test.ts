import { AxiosError, AxiosHeaders, type AxiosResponse } from 'axios'
import { describe, expect, it } from 'vitest'
import { parseProblem } from './problem'

function httpError(status: number, data: unknown): AxiosError {
  const config = { headers: new AxiosHeaders() }
  const response = { status, statusText: '', headers: {}, config, data } as AxiosResponse
  return new AxiosError(`Request failed with status code ${status}`, 'ERR_BAD_RESPONSE', config, {}, response)
}

describe('parseProblem', () => {
  it('reads a ProblemDetail with order-service extensions', () => {
    const problem = parseProblem(
      httpError(503, {
        type: 'about:blank',
        title: 'Payment service unavailable',
        status: 503,
        detail: 'payment-service unavailable after 3 attempts',
        instance: '/api/v1/orders',
        orderId: 'o-1',
        grpcStatus: 'UNAVAILABLE',
        attempts: 3,
        latencyMs: 1234,
      }),
    )
    expect(problem).toEqual({
      title: 'Payment service unavailable',
      detail: 'payment-service unavailable after 3 attempts',
      status: 503,
      instance: '/api/v1/orders',
      orderId: 'o-1',
      grpcStatus: 'UNAVAILABLE',
      attempts: 3,
      latencyMs: 1234,
      errors: [],
      network: false,
    })
  })

  it('reads validation errors', () => {
    const problem = parseProblem(
      httpError(400, { title: 'Bad Request', status: 400, errors: [{ field: 'items', message: 'must not be empty' }] }),
    )
    expect(problem.status).toBe(400)
    expect(problem.errors).toEqual([{ field: 'items', message: 'must not be empty' }])
  })

  it('falls back for non-JSON bodies', () => {
    const problem = parseProblem(httpError(502, '<html>Bad Gateway</html>'))
    expect(problem).toMatchObject({ title: 'Payment service error', status: 502, detail: undefined, network: false })
  })

  it('falls back for network errors', () => {
    const problem = parseProblem(new AxiosError('Network Error', 'ERR_NETWORK'))
    expect(problem).toMatchObject({ title: 'Cannot reach order-service', detail: 'Network Error', network: true })
    expect(problem.status).toBeUndefined()
  })

  it('handles non-axios errors', () => {
    expect(parseProblem(new Error('boom'))).toMatchObject({ title: 'Unexpected error', detail: 'boom' })
  })
})
