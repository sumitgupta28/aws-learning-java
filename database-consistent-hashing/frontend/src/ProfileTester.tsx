import { ArrowDownToLine, ArrowUpFromLine, Search, UserRound } from 'lucide-react'
import { useState } from 'react'
import { fetchProfile, getErrorMessage, saveProfile } from './api'
import type { ProfileResponse } from './types'

interface Props {
  onTrafficUser: (userId: string) => void
}

export default function ProfileTester({ onTrafficUser }: Props) {
  const [userId, setUserId] = useState('user_42')
  const [username, setUsername] = useState('Ada Lovelace')
  const [email, setEmail] = useState('ada@example.com')
  const [profile, setProfile] = useState<ProfileResponse | null>(null)
  const [busy, setBusy] = useState<'save' | 'find' | null>(null)
  const [error, setError] = useState<string | null>(null)

  const run = async (operation: 'save' | 'find') => {
    setBusy(operation)
    setError(null)
    try {
      const result =
        operation === 'save'
          ? await saveProfile({ userId: userId.trim(), username: username.trim(), email: email.trim() })
          : await fetchProfile(userId.trim())
      setProfile(result)
      onTrafficUser(result.userId)
    } catch (requestError) {
      setProfile(null)
      setError(getErrorMessage(requestError))
    } finally {
      setBusy(null)
    }
  }

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
      <div className="mb-4 flex items-center gap-2">
        <div className="rounded-lg bg-indigo-50 p-2 text-indigo-600">
          <UserRound size={17} />
        </div>
        <div>
          <h2 className="font-semibold text-slate-900">Profile routing tester</h2>
          <p className="text-xs text-slate-500">See the hash and shard selected for a profile</p>
        </div>
      </div>
      <div className="grid gap-2 sm:grid-cols-2">
        <label className="text-xs font-medium text-slate-600 sm:col-span-2">
          User ID
          <input
            value={userId}
            onChange={(event) => setUserId(event.target.value)}
            className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 font-mono text-sm font-normal text-slate-800 focus:border-indigo-500 focus:outline-none"
            placeholder="user_42"
          />
        </label>
        <label className="text-xs font-medium text-slate-600">
          Username
          <input
            value={username}
            onChange={(event) => setUsername(event.target.value)}
            className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm font-normal text-slate-800 focus:border-indigo-500 focus:outline-none"
          />
        </label>
        <label className="text-xs font-medium text-slate-600">
          Email
          <input
            type="email"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm font-normal text-slate-800 focus:border-indigo-500 focus:outline-none"
          />
        </label>
      </div>
      <div className="mt-3 flex gap-2">
        <button
          type="button"
          disabled={!userId.trim() || !username.trim() || !email.trim() || busy !== null}
          onClick={() => void run('save')}
          className="inline-flex items-center gap-1.5 rounded-md bg-indigo-600 px-3 py-2 text-xs font-medium text-white hover:bg-indigo-700 disabled:opacity-40"
        >
          <ArrowUpFromLine size={14} /> {busy === 'save' ? 'Saving…' : 'Create / Update'}
        </button>
        <button
          type="button"
          disabled={!userId.trim() || busy !== null}
          onClick={() => void run('find')}
          className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 px-3 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-40"
        >
          <Search size={14} /> {busy === 'find' ? 'Looking up…' : 'Look up'}
        </button>
      </div>
      {error && (
        <p role="alert" className="mt-3 rounded-md bg-rose-50 p-2 text-xs text-rose-700">
          {error}
        </p>
      )}
      {profile && (
        <div className="mt-4 rounded-lg border border-emerald-200 bg-emerald-50 p-3">
          <div className="flex items-center justify-between gap-2">
            <p className="text-xs font-semibold text-emerald-900">Request served successfully</p>
            <span className="rounded-full bg-emerald-200 px-2 py-0.5 text-[10px] font-semibold text-emerald-900">
              {profile.servedByShard}
            </span>
          </div>
          <div className="mt-2 grid grid-cols-3 gap-2 text-xs">
            <div>
              <p className="text-emerald-700">Hash value</p>
              <p className="break-all font-mono font-medium text-emerald-950">{profile.hashValue}</p>
            </div>
            <div>
              <p className="text-emerald-700">Response time</p>
              <p className="font-mono font-medium text-emerald-950">{profile.latencyMs} ms</p>
            </div>
            <div>
              <p className="text-emerald-700">Profile</p>
              <p className="truncate font-medium text-emerald-950">{profile.username}</p>
            </div>
          </div>
          <p className="mt-2 flex items-center gap-1 text-[10px] text-emerald-700">
            <ArrowDownToLine size={12} /> {profile.userId} · {profile.email}
          </p>
        </div>
      )}
    </section>
  )
}
