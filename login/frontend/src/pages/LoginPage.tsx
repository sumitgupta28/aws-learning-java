import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { apiErrorMessage } from '../api/client'
import { AuthLayout } from '../components/AuthLayout'
import { CountrySelect } from '../components/CountrySelect'
import { Field } from '../components/Field'
import { getCountryPreference } from '../countries'
import { loginSchema, type LoginValues } from '../validation/auth'

export function LoginPage() {
  const { login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const message = (location.state as { message?: string } | null)?.message
  const from = (location.state as { from?: string } | null)?.from ?? '/dashboard'
  const { register, handleSubmit, formState: { errors } } = useForm<LoginValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { regionCode: getCountryPreference() },
  })
  const mutation = useMutation({
    mutationFn: (values: LoginValues) => login(values),
    onSuccess: () => navigate(from, { replace: true }),
  })

  return <AuthLayout>
    <div className="mb-8">
      <p className="text-sm font-semibold uppercase tracking-widest text-cyan-300">Welcome back</p>
      <h2 className="mt-2 text-3xl font-bold tracking-tight text-white">Sign in to your account</h2>
      <p className="mt-3 text-slate-400">Access your secure profile and account dashboard.</p>
    </div>
    {message && <p className="mb-5 rounded-xl border border-emerald-500/30 bg-emerald-500/10 p-3 text-sm text-emerald-200" role="status">{message}</p>}
    <form className="space-y-5" noValidate onSubmit={handleSubmit(async (values) => {
      try {
        await mutation.mutateAsync(values)
      } catch {
        // The mutation state renders the accessible error message.
      }
    })}>
      <Field label="Email address" type="email" autoComplete="email" registration={register('email')} error={errors.email} placeholder="you@example.com" />
      <Field label="Password" type="password" autoComplete="current-password" registration={register('password')} error={errors.password} placeholder="Your password" />
      <CountrySelect registration={register('regionCode')} error={errors.regionCode} autoComplete="country" />
      {mutation.error && <p className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-3 text-sm text-rose-200" role="alert">{apiErrorMessage(mutation.error, 'Sign in failed. Check your credentials and try again.')}</p>}
      <button className="w-full rounded-xl bg-cyan-400 px-4 py-3 font-bold text-slate-950 transition hover:bg-cyan-300 focus:outline-none focus:ring-2 focus:ring-cyan-300 focus:ring-offset-2 focus:ring-offset-slate-900 disabled:cursor-not-allowed disabled:opacity-60" disabled={mutation.isPending} type="submit">
        {mutation.isPending ? 'Signing in…' : 'Sign in'}
      </button>
    </form>
    <p className="mt-7 text-center text-sm text-slate-400">New here? <Link className="font-semibold text-cyan-300 hover:text-cyan-200" to="/register">Create an account</Link></p>
  </AuthLayout>
}
