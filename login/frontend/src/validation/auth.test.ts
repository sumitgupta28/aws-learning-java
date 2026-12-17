import { describe, expect, it } from 'vitest'
import { loginSchema, registerSchema } from './auth'

describe('authentication validation', () => {
  it('accepts a valid sign-in payload', () => {
    expect(loginSchema.safeParse({
      email: 'person@example.com',
      password: 'secret',
      regionCode: 'DE',
    }).success).toBe(true)
  })

  it('requires a strong matching registration password', () => {
    const result = registerSchema.safeParse({
      email: 'person@example.com',
      password: 'lowercasepassword',
      confirmPassword: 'different',
      regionCode: 'ZZ',
    })

    expect(result.success).toBe(false)
    if (!result.success) {
      expect(result.error.issues.map((issue) => issue.message)).toEqual(expect.arrayContaining([
        'Include an uppercase letter.',
        'Include a number.',
        'Passwords do not match.',
        'Select a valid country or region.',
      ]))
    }
  })
})
