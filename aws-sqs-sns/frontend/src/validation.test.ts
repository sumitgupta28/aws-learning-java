import { describe, expect, it } from 'vitest'
import { validate, type RegistrationFormValues } from './validation'

const valid: RegistrationFormValues = {
  fullName: 'Ada Lovelace',
  email: 'ada@example.com',
  password: 'analytical',
  confirmPassword: 'analytical',
}

describe('validate', () => {
  it('accepts a valid form', () => {
    expect(validate(valid)).toEqual({})
  })

  it('requires every field', () => {
    expect(validate({ fullName: ' ', email: '', password: '', confirmPassword: '' })).toEqual({
      fullName: 'Full name is required.',
      email: 'Email is required.',
      password: 'Password is required.',
      confirmPassword: 'Please confirm your password.',
    })
  })

  it.each(['ada', 'ada@', 'ada@example', 'a da@example.com'])('rejects email %s', (email) => {
    expect(validate({ ...valid, email }).email).toBe('Enter a valid email address.')
  })

  it('requires at least 8 password characters', () => {
    expect(validate({ ...valid, password: 'short12', confirmPassword: 'short12' }).password).toBe(
      'Password must be at least 8 characters.',
    )
    expect(validate({ ...valid, password: '12345678', confirmPassword: '12345678' }).password).toBeUndefined()
  })

  it('requires matching passwords', () => {
    expect(validate({ ...valid, confirmPassword: 'analytica1' }).confirmPassword).toBe('Passwords do not match.')
  })
})
