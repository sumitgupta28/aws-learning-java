import { BFF_URL } from '../../config'
import type { UserProfile } from '../../types'
import type { SessionStatus } from './useSession'

interface UserPanelProps {
  status: SessionStatus
  user: UserProfile | null
  error: string | null
  onLogout: () => Promise<void>
}

export function UserPanel({ status, user, error, onLogout }: UserPanelProps) {
  if (status === 'authenticated' && user) {
    return (
      <div className="flex items-center gap-3">
        <div className="hidden text-right sm:block">
          <p className="text-sm font-medium text-slate-100">{user.name}</p>
          <p className="text-xs text-slate-400">{user.email ?? user.subject}</p>
        </div>
        <button
          className="rounded-full border border-slate-700 px-4 py-2 text-sm font-semibold text-slate-200 transition hover:border-cyan-400 hover:text-cyan-300"
          type="button"
          onClick={() => void onLogout()}
        >
          Log out
        </button>
      </div>
    )
  }

  return (
    <div className="flex flex-col items-end gap-2">
      {error ? <p className="max-w-xs text-right text-xs text-rose-300">{error}</p> : null}
      <a
        className="rounded-full bg-cyan-400 px-5 py-2.5 text-sm font-bold text-slate-950 transition hover:bg-cyan-300"
        href={`${BFF_URL}/oauth2/authorization/okta`}
      >
        Sign in with Okta
      </a>
    </div>
  )
}
