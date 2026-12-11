import { Timer } from 'lucide-react'
import { useState } from 'react'
import { errorMessage, login, register, sendCode, verifyCode } from './api'
import IndexInspector from './IndexInspector'
import type { SendCodeResponse, User } from './types'
import { useCountdown } from './useCountdown'

interface Props {
  user: User | null
  onLogin: (user: User | null) => void
}

const inputCls = 'w-full rounded-md border border-slate-300 px-3 py-2 text-sm focus:border-orange-500 focus:outline-none'

export default function AuthView({ user, onLogin }: Props) {
  const [email, setEmail] = useState('alice@example.com')
  const [name, setName] = useState('')
  const [issued, setIssued] = useState<SendCodeResponse | null>(null)
  const [code, setCode] = useState('')
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const remaining = useCountdown(issued?.expiresAt ?? null)

  const run = async (fn: () => Promise<void>) => {
    setError(null)
    setMessage(null)
    try {
      await fn()
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  const send = () =>
    run(async () => {
      setIssued(await sendCode(email))
      setCode('')
    })

  const verify = () =>
    run(async () => {
      const res = await verifyCode(email, code)
      setMessage(res.user ? `${res.message} — logged in as ${res.user.name}` : `${res.message}, but no account exists`)
      if (res.user) onLogin(res.user)
      setIssued(null)
    })

  const expired = remaining === 0
  const fmt = (s: number) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`

  return (
    <div className="grid gap-6 lg:grid-cols-2">
      <section className="space-y-4 rounded-xl bg-white p-4 shadow-sm">
        <h2 className="font-semibold text-slate-900">Sign in</h2>
        {user && <p className="rounded-md bg-green-50 p-2 text-sm text-green-700">Signed in as {user.name} ({user.email})</p>}
        <input className={inputCls} type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="Email" />

        <div className="flex flex-wrap gap-2">
          <button onClick={() => run(async () => onLogin(await login(email)))} className="rounded-md bg-orange-500 px-3 py-2 text-sm text-white hover:bg-orange-600">
            Login by email
          </button>
          <button onClick={send} className="rounded-md border border-orange-500 px-3 py-2 text-sm text-orange-600 hover:bg-orange-50">
            Send OTP code
          </button>
          {user && (
            <button onClick={() => onLogin(null)} className="rounded-md border border-slate-300 px-3 py-2 text-sm">
              Sign out
            </button>
          )}
        </div>

        {issued && (
          <div className="space-y-3 rounded-md border border-dashed border-orange-300 bg-orange-50 p-3">
            <p className="text-sm text-slate-700">
              Simulated email — your code is <strong className="font-mono text-lg">{issued.code}</strong>
            </p>
            <p className={`flex items-center gap-1 text-sm ${expired ? 'text-red-600' : 'text-slate-700'}`}>
              <Timer size={16} />
              {expired ? 'Code expired (MongoDB TTL index removes it)' : `Expires in ${fmt(remaining ?? 0)}`}
            </p>
            <div className="h-1.5 overflow-hidden rounded bg-orange-100">
              <div
                className="h-full bg-orange-500 transition-all"
                style={{ width: `${((remaining ?? 0) / issued.ttlSeconds) * 100}%` }}
              />
            </div>
            <div className="flex gap-2">
              <input className={inputCls} value={code} maxLength={6} onChange={(e) => setCode(e.target.value)} placeholder="6-digit code" />
              <button onClick={verify} disabled={code.length !== 6} className="rounded-md bg-slate-800 px-3 py-2 text-sm text-white disabled:opacity-40">
                Verify
              </button>
            </div>
          </div>
        )}

        <details className="text-sm">
          <summary className="cursor-pointer text-slate-600">New here? Register</summary>
          <div className="mt-2 flex gap-2">
            <input className={inputCls} value={name} onChange={(e) => setName(e.target.value)} placeholder="Name" />
            <button
              disabled={!name.trim()}
              onClick={() => run(async () => onLogin(await register(email, name)))}
              className="rounded-md bg-slate-800 px-3 py-2 text-white disabled:opacity-40"
            >
              Register
            </button>
          </div>
        </details>

        {message && <p className="rounded-md bg-green-50 p-2 text-sm text-green-700">{message}</p>}
        {error && (
          <p role="alert" className="rounded-md bg-red-50 p-2 text-sm text-red-700">
            {error}
          </p>
        )}
      </section>

      <IndexInspector />
    </div>
  )
}
