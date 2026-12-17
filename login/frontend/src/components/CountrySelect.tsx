import type { SelectHTMLAttributes } from 'react'
import type { FieldError, UseFormRegisterReturn } from 'react-hook-form'
import { countryName, ISO_COUNTRY_CODES, setCountryPreference } from '../countries'

interface CountrySelectProps extends Omit<SelectHTMLAttributes<HTMLSelectElement>, 'name' | 'onChange'> {
  registration: UseFormRegisterReturn
  error?: FieldError
}

export function CountrySelect({ registration, error, id, ...props }: CountrySelectProps) {
  const selectId = id ?? registration.name
  const descriptionId = `${selectId}-description`

  return (
    <div className="space-y-2">
      <label className="block text-sm font-semibold text-slate-200" htmlFor={selectId}>
        Country or region
      </label>
      <select
        {...registration}
        {...props}
        id={selectId}
        aria-describedby={descriptionId}
        aria-invalid={Boolean(error)}
        className="w-full rounded-xl border border-slate-700 bg-slate-950/70 px-4 py-3 text-slate-50 outline-none transition focus:border-cyan-400 focus:ring-2 focus:ring-cyan-400/30 aria-[invalid=true]:border-rose-400"
        onChange={(event) => {
          void registration.onChange(event)
          setCountryPreference(event.target.value)
        }}
      >
        {ISO_COUNTRY_CODES.map((code) => (
          <option key={code} value={code}>{countryName(code)}</option>
        ))}
      </select>
      <p id={descriptionId} className={error ? 'text-sm text-rose-300' : 'text-sm text-slate-400'}>
        {error?.message ?? 'This preference selects the region used for authentication requests.'}
      </p>
    </div>
  )
}
