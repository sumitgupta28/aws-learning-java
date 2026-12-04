import { AxiosError, AxiosHeaders } from 'axios'
import { describe, expect, it } from 'vitest'
import { toRegistrationError } from './registration'

function axiosError(status: number | undefined, data: unknown = {}) {
  const response =
    status === undefined
      ? undefined
      : { status, data, statusText: '', headers: {}, config: { headers: new AxiosHeaders() } }
  return new AxiosError('failed', undefined, undefined, undefined, response)
}

describe('toRegistrationError', () => {
  it('maps 409 to a duplicate-email message', () => {
    const error = toRegistrationError(axiosError(409, { title: 'Email already registered' }))
    expect(error.status).toBe(409)
    expect(error.message).toContain('already exists')
  })

  it('keeps server field errors for 400', () => {
    const error = toRegistrationError(
      axiosError(400, { detail: 'Request validation failed.', errors: { email: 'must be a well-formed email address' } }),
    )
    expect(error.fieldErrors).toEqual({ email: 'must be a well-formed email address' })
  })

  it('explains network failures', () => {
    expect(toRegistrationError(axiosError(undefined)).message).toContain('Cannot reach')
  })

  it('uses the ProblemDetail detail for other statuses', () => {
    expect(toRegistrationError(axiosError(502, { detail: 'queue down' })).message).toBe('queue down')
  })
})
