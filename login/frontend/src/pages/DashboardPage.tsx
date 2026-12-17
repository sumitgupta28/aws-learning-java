import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import { getProfile } from '../api/auth'
import { apiErrorMessage } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { countryLabel } from '../countries'

function initials(email?: string): string {
  return email?.slice(0, 2).toUpperCase() || 'ME'
}

export function DashboardPage() {
  const { logout } = useAuth()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const profile = useQuery({ queryKey: ['profile'], queryFn: getProfile, retry: false })
  const logoutMutation = useMutation({
    mutationFn: logout,
    onSettled: () => {
      queryClient.clear()
      navigate('/login', { replace: true })
    },
  })

  return (
    <main className="min-h-screen bg-slate-950 text-slate-100">
      <header className="border-b border-slate-800 bg-slate-900/80">
        <div className="mx-auto flex max-w-6xl items-center justify-between gap-4 px-5 py-4 sm:px-8">
          <div className="flex items-center gap-3 font-semibold">
            <span className="grid size-10 place-items-center rounded-xl bg-cyan-400 font-black text-slate-950" aria-hidden="true">I</span>
            Identity Portal
          </div>
          <button className="rounded-xl border border-slate-700 px-4 py-2 text-sm font-semibold text-slate-200 transition hover:border-slate-500 hover:bg-slate-800 disabled:opacity-60" disabled={logoutMutation.isPending} onClick={() => logoutMutation.mutate()}>
            {logoutMutation.isPending ? 'Signing out…' : 'Sign out'}
          </button>
        </div>
      </header>

      <div className="mx-auto max-w-6xl px-5 py-10 sm:px-8 sm:py-16">
        <div className="mb-10">
          <p className="text-sm font-bold uppercase tracking-[0.24em] text-cyan-300">Private workspace</p>
          <h1 className="mt-3 text-3xl font-black tracking-tight sm:text-4xl">Account dashboard</h1>
          <p className="mt-3 text-slate-400">Your authenticated profile is loaded from the protected user endpoint.</p>
        </div>

        {profile.isPending && <div className="rounded-2xl border border-slate-800 bg-slate-900 p-7 text-slate-300" role="status">Loading your profile…</div>}
        {profile.isError && <div className="rounded-2xl border border-rose-500/30 bg-rose-500/10 p-7" role="alert">
          <h2 className="font-bold text-rose-200">We could not load your profile</h2>
          <p className="mt-2 text-sm text-rose-100">{apiErrorMessage(profile.error, 'Please sign out and try again.')}</p>
          <button className="mt-5 rounded-lg bg-slate-100 px-4 py-2 font-semibold text-slate-900" onClick={() => profile.refetch()}>Try again</button>
        </div>}
        {profile.data && <div className="grid gap-6 md:grid-cols-[1.4fr_0.6fr]">
          <section className="rounded-3xl border border-slate-800 bg-slate-900 p-6 sm:p-8" aria-labelledby="profile-heading">
            <div className="flex flex-col gap-6 sm:flex-row sm:items-center">
              <div className="grid size-20 shrink-0 place-items-center rounded-2xl bg-gradient-to-br from-cyan-300 to-indigo-400 text-2xl font-black text-slate-950" aria-hidden="true">{initials(profile.data.email)}</div>
              <div className="min-w-0">
                <p className="text-sm text-slate-400">Signed in as</p>
                <h2 className="mt-1 break-words text-2xl font-bold" id="profile-heading">{profile.data.email}</h2>
                <p className="mt-2 inline-flex rounded-full bg-emerald-400/10 px-3 py-1 text-xs font-bold uppercase tracking-wider text-emerald-300">Active</p>
              </div>
            </div>
            <dl className="mt-8 grid gap-4 border-t border-slate-800 pt-6 sm:grid-cols-2">
              <div><dt className="text-xs font-bold uppercase tracking-widest text-slate-500">User ID</dt><dd className="mt-2 break-all font-mono text-sm text-slate-200">{profile.data.id}</dd></div>
              <div><dt className="text-xs font-bold uppercase tracking-widest text-slate-500">Region</dt><dd className="mt-2 text-sm text-slate-200">{countryLabel(profile.data.regionCode)}</dd></div>
              {profile.data.createdAt && <div><dt className="text-xs font-bold uppercase tracking-widest text-slate-500">Member since</dt><dd className="mt-2 text-sm text-slate-200">{new Date(profile.data.createdAt).toLocaleDateString()}</dd></div>}
            </dl>
          </section>
          <aside className="rounded-3xl border border-cyan-500/20 bg-cyan-400/[0.06] p-6 sm:p-8" aria-labelledby="session-heading">
            <p className="text-xs font-bold uppercase tracking-widest text-cyan-300">Session security</p>
            <h2 className="mt-3 text-xl font-bold" id="session-heading">Protected and renewable</h2>
            <p className="mt-4 text-sm leading-6 text-slate-400">Your access token stays in memory. Expired requests are renewed silently through the secure refresh cookie.</p>
            <div className="mt-6 flex items-center gap-3 rounded-xl bg-slate-950/50 p-4 text-sm text-emerald-300"><span className="size-2 rounded-full bg-emerald-400" aria-hidden="true" /> Session active</div>
          </aside>
        </div>}
      </div>
    </main>
  )
}
