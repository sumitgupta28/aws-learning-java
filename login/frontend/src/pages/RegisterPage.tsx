import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { Link, useNavigate } from 'react-router-dom'
import { register as registerAccount } from '../api/auth'
import { apiErrorMessage } from '../api/client'
import { AuthLayout } from '../components/AuthLayout'
import { CountrySelect } from '../components/CountrySelect'
import { Field } from '../components/Field'
import { getCountryPreference } from '../countries'
import { registerSchema, type RegisterValues } from '../validation/auth'

export function RegisterPage() {
  const navigate = useNavigate()
  const { register, handleSubmit, formState: { errors } } = useForm<RegisterValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: { regionCode: getCountryPreference() },
  })
  const mutation = useMutation({
    mutationFn: ({ email, password, regionCode }: RegisterValues) => registerAccount({ email, password, regionCode }),
    onSuccess: () => navigate('/login', { replace: true, state: { message: 'Account created. Sign in to continue.' } }),
  })

  return <AuthLayout>
    <div className="mb-8">
      <p className="text-sm font-semibold uppercase tracking-widest text-cyan-300">Get started</p>
      <h2 className="mt-2 text-3xl font-bold tracking-tight text-white">Create your account</h2>
      <p className="mt-3 text-slate-400">Use a strong, unique password to protect your identity.</p>
    </div>
    <form className="space-y-5" noValidate onSubmit={handleSubmit(async (values) => {
      try {
        await mutation.mutateAsync(values)
      } catch {
        // The mutation state renders the accessible error message.
      }
    })}>
      <Field label="Email address" type="email" autoComplete="email" registration={register('email')} error={errors.email} placeholder="you@example.com" />
      <Field label="Password" type="password" autoComplete="new-password" registration={register('password')} error={errors.password} hint="12+ characters with uppercase, lowercase, and a number." />
      <Field label="Confirm password" type="password" autoComplete="new-password" registration={register('confirmPassword')} error={errors.confirmPassword} />
      <CountrySelect registration={register('regionCode')} error={errors.regionCode} autoComplete="country" />
      {mutation.error && <p className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-3 text-sm text-rose-200" role="alert">{apiErrorMessage(mutation.error, 'Unable to create your account. Please try again.')}</p>}
      <button className="w-full rounded-xl bg-cyan-400 px-4 py-3 font-bold text-slate-950 transition hover:bg-cyan-300 focus:outline-none focus:ring-2 focus:ring-cyan-300 focus:ring-offset-2 focus:ring-offset-slate-900 disabled:cursor-not-allowed disabled:opacity-60" disabled={mutation.isPending} type="submit">
        {mutation.isPending ? 'Creating account…' : 'Create account'}
      </button>
    </form>
    <p className="mt-7 text-center text-sm text-slate-400">Already registered? <Link className="font-semibold text-cyan-300 hover:text-cyan-200" to="/login">Sign in</Link></p>
  </AuthLayout>
}
