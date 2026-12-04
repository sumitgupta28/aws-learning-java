import type { User } from '../types'

interface Props {
  users: User[]
  activeUserId: string
  onChange: (userId: string) => void
}

export default function UserSwitcher({ users, activeUserId, onChange }: Props) {
  return (
    <label className="flex items-center gap-2 text-sm text-slate-200">
      <span>Active user</span>
      <select
        className="rounded-md border border-slate-600 bg-slate-800 px-2 py-1.5 text-white focus:outline-none focus:ring-2 focus:ring-indigo-400"
        value={activeUserId}
        onChange={(e) => onChange(e.target.value)}
      >
        {users.map((u) => (
          <option key={u.userId} value={u.userId}>
            {u.fullName} ({u.tier.toLowerCase()})
          </option>
        ))}
      </select>
    </label>
  )
}
