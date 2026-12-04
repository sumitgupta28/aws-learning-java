import { useState, type ChangeEvent, type FormEvent } from 'react'
import { registerUser, RegistrationError, type RegisterUserResponse } from '../api/registration'
import { validate, validateField, type FieldErrors, type RegistrationFormValues } from '../validation'

const EMPTY: RegistrationFormValues = { fullName: '', email: '', password: '', confirmPassword: '' }

type FieldName = keyof RegistrationFormValues

const FIELDS: { name: FieldName; label: string; type: string; autoComplete: string }[] = [
  { name: 'fullName', label: 'Full Name', type: 'text', autoComplete: 'name' },
  { name: 'email', label: 'Email', type: 'email', autoComplete: 'email' },
  { name: 'password', label: 'Password', type: 'password', autoComplete: 'new-password' },
  { name: 'confirmPassword', label: 'Confirm Password', type: 'password', autoComplete: 'new-password' },
]

export default function RegistrationForm() {
  const [values, setValues] = useState<RegistrationFormValues>(EMPTY)
  const [errors, setErrors] = useState<FieldErrors>({})
  const [touched, setTouched] = useState<Partial<Record<FieldName, boolean>>>({})
  const [submitting, setSubmitting] = useState(false)
  const [result, setResult] = useState<RegisterUserResponse | null>(null)
  const [submitError, setSubmitError] = useState<RegistrationError | null>(null)

  function handleChange(event: ChangeEvent<HTMLInputElement>) {
    const name = event.target.name as FieldName
    const next = { ...values, [name]: event.target.value }
    setValues(next)
    if (touched[name]) {
      setErrors((current) => ({ ...current, [name]: validateField(name, next) }))
    }
    // Keep the confirmation error in sync when the password changes.
    if (name === 'password' && touched.confirmPassword) {
      setErrors((current) => ({ ...current, confirmPassword: validateField('confirmPassword', next) }))
    }
  }

  function handleBlur(name: FieldName) {
    setTouched((current) => ({ ...current, [name]: true }))
    setErrors((current) => ({ ...current, [name]: validateField(name, values) }))
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const validationErrors = validate(values)
    setErrors(validationErrors)
    setTouched({ fullName: true, email: true, password: true, confirmPassword: true })
    if (Object.keys(validationErrors).length > 0) return

    setSubmitting(true)
    setSubmitError(null)
    setResult(null)
    try {
      const response = await registerUser({
        fullName: values.fullName.trim(),
        email: values.email.trim(),
        password: values.password,
      })
      setResult(response)
      setValues(EMPTY)
      setTouched({})
      setErrors({})
    } catch (error) {
      const registrationError =
        error instanceof RegistrationError ? error : new RegistrationError('Something went wrong. Please try again.')
      setSubmitError(registrationError)
      if (Object.keys(registrationError.fieldErrors).length > 0) {
        setErrors((current) => ({ ...current, ...registrationError.fieldErrors }))
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form noValidate onSubmit={handleSubmit} className="space-y-5" aria-busy={submitting}>
      {result && (
        <div role="status" className="rounded-lg border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-900">
          <p className="font-semibold">Registration received!</p>
          <p className="mt-1">
            Check <span className="font-medium">{result.email}</span> for a welcome email.
          </p>
          <dl className="mt-3 grid grid-cols-[auto_1fr] gap-x-3 gap-y-1">
            <dt className="text-emerald-700">User ID</dt>
            <dd className="break-all font-mono" data-testid="user-id">
              {result.userId}
            </dd>
            <dt className="text-emerald-700">Status</dt>
            <dd>
              <span className="rounded-full bg-amber-100 px-2 py-0.5 text-xs font-semibold text-amber-800">
                {result.status}
              </span>
            </dd>
          </dl>
        </div>
      )}

      {submitError && (
        <div role="alert" className="rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <p className="font-semibold">{submitError.status === 409 ? 'Email already registered' : 'Registration failed'}</p>
          <p className="mt-1">{submitError.message}</p>
        </div>
      )}

      {FIELDS.map(({ name, label, type, autoComplete }) => {
        const error = touched[name] ? errors[name] : undefined
        const errorId = `${name}-error`
        return (
          <div key={name}>
            <label htmlFor={name} className="block text-sm font-medium text-slate-700">
              {label}
            </label>
            <input
              id={name}
              name={name}
              type={type}
              autoComplete={autoComplete}
              value={values[name]}
              onChange={handleChange}
              onBlur={() => handleBlur(name)}
              disabled={submitting}
              aria-invalid={error ? true : undefined}
              aria-describedby={error ? errorId : undefined}
              className={`mt-1 block w-full rounded-lg border px-3 py-2 text-slate-900 shadow-sm outline-none transition focus:ring-2 disabled:bg-slate-100 ${
                error
                  ? 'border-red-400 focus:border-red-500 focus:ring-red-200'
                  : 'border-slate-300 focus:border-indigo-500 focus:ring-indigo-200'
              }`}
            />
            {error && (
              <p id={errorId} className="mt-1 text-sm text-red-600">
                {error}
              </p>
            )}
          </div>
        )
      })}

      <button
        type="submit"
        disabled={submitting}
        className="flex w-full items-center justify-center gap-2 rounded-lg bg-indigo-600 px-4 py-2.5 font-semibold text-white shadow-sm transition hover:bg-indigo-500 focus:outline-none focus:ring-2 focus:ring-indigo-300 disabled:cursor-not-allowed disabled:opacity-70"
      >
        {submitting && (
          <svg className="h-5 w-5 animate-spin" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <circle className="opacity-25" cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="4" />
            <path className="opacity-75" fill="currentColor" d="M4 12a8 8 0 018-8v4a4 4 0 00-4 4H4z" />
          </svg>
        )}
        {submitting ? 'Creating account…' : 'Create account'}
      </button>
    </form>
  )
}
