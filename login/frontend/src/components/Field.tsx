import type { InputHTMLAttributes } from 'react'
import type { FieldError, UseFormRegisterReturn } from 'react-hook-form'

interface FieldProps extends InputHTMLAttributes<HTMLInputElement> {
  label: string
  registration: UseFormRegisterReturn
  error?: FieldError
  hint?: string
}

export function Field({ label, registration, error, hint, id, ...props }: FieldProps) {
  const inputId = id ?? registration.name
  const descriptionId = error || hint ? `${inputId}-description` : undefined

  return (
    <div className="space-y-2">
      <label className="block text-sm font-semibold text-slate-200" htmlFor={inputId}>
        {label}
      </label>
      <input
        {...registration}
        {...props}
        id={inputId}
        aria-describedby={descriptionId}
        aria-invalid={Boolean(error)}
        className="w-full rounded-xl border border-slate-700 bg-slate-950/70 px-4 py-3 text-slate-50 outline-none transition placeholder:text-slate-600 focus:border-cyan-400 focus:ring-2 focus:ring-cyan-400/30 aria-[invalid=true]:border-rose-400"
      />
      {(error || hint) && (
        <p id={descriptionId} className={error ? 'text-sm text-rose-300' : 'text-sm text-slate-400'}>
          {error?.message ?? hint}
        </p>
      )}
    </div>
  )
}
