export interface RegistrationFormValues {
  fullName: string
  email: string
  password: string
  confirmPassword: string
}

export type FieldErrors = Partial<Record<keyof RegistrationFormValues, string>>

export const MIN_PASSWORD_LENGTH = 8

// Pragmatic check (something@something.tld); the server's @Email validation is authoritative.
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export function validateField(
  field: keyof RegistrationFormValues,
  values: RegistrationFormValues,
): string | undefined {
  switch (field) {
    case 'fullName':
      return values.fullName.trim() ? undefined : 'Full name is required.'
    case 'email':
      if (!values.email.trim()) return 'Email is required.'
      return EMAIL_PATTERN.test(values.email.trim()) ? undefined : 'Enter a valid email address.'
    case 'password':
      if (!values.password) return 'Password is required.'
      return values.password.length >= MIN_PASSWORD_LENGTH
        ? undefined
        : `Password must be at least ${MIN_PASSWORD_LENGTH} characters.`
    case 'confirmPassword':
      if (!values.confirmPassword) return 'Please confirm your password.'
      return values.confirmPassword === values.password ? undefined : 'Passwords do not match.'
  }
}

export function validate(values: RegistrationFormValues): FieldErrors {
  const errors: FieldErrors = {}
  for (const field of Object.keys(values) as (keyof RegistrationFormValues)[]) {
    const error = validateField(field, values)
    if (error) errors[field] = error
  }
  return errors
}
