import { Activity, Radio, RadioTower } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { fetchProfile, saveProfile } from './api'

export default function TrafficSimulator() {
  const [enabled, setEnabled] = useState(false)
  const [successCount, setSuccessCount] = useState(0)
  const [errorCount, setErrorCount] = useState(0)
  const knownUsers = useRef<string[]>([])
  const operationNumber = useRef(0)

  useEffect(() => {
    if (!enabled) return
    let active = true
    let requestInFlight = false

    const request = async () => {
      if (requestInFlight) return
      requestInFlight = true
      try {
        const shouldWrite = operationNumber.current % 2 === 0 || knownUsers.current.length === 0
        if (shouldWrite) {
          const userId = `traffic_${Math.floor(Math.random() * 10_000)}_${Date.now()}`
          await saveProfile({
            userId,
            username: `Traffic User ${operationNumber.current + 1}`,
            email: `${userId}@example.com`,
          })
          knownUsers.current = [userId, ...knownUsers.current].slice(0, 100)
        } else {
          const userId = knownUsers.current[Math.floor(Math.random() * knownUsers.current.length)]
          await fetchProfile(userId)
        }
        if (active) setSuccessCount((count) => count + 1)
      } catch {
        if (active) setErrorCount((count) => count + 1)
      } finally {
        operationNumber.current += 1
        requestInFlight = false
      }
    }

    void request()
    const timer = setInterval(() => void request(), 200)
    return () => {
      active = false
      clearInterval(timer)
    }
  }, [enabled])

  const total = successCount + errorCount
  const successPercent = total === 0 ? 0 : (successCount / total) * 100

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
      <div className="flex items-start justify-between gap-3">
        <div className="flex items-center gap-2">
          <div className={`rounded-lg p-2 ${enabled ? 'bg-emerald-50 text-emerald-600' : 'bg-slate-100 text-slate-500'}`}>
            {enabled ? <RadioTower size={17} /> : <Radio size={17} />}
          </div>
          <div>
            <h2 className="font-semibold text-slate-900">Live traffic simulator</h2>
            <p className="text-xs text-slate-500">Alternates profile writes and reads at up to 5 requests/sec</p>
          </div>
        </div>
        <button
          type="button"
          role="switch"
          aria-checked={enabled}
          aria-label="Simulate live traffic"
          onClick={() => setEnabled((value) => !value)}
          className={`relative h-6 w-11 rounded-full transition-colors ${enabled ? 'bg-emerald-500' : 'bg-slate-300'}`}
        >
          <span className={`absolute top-1 h-4 w-4 rounded-full bg-white transition-transform ${enabled ? 'translate-x-6' : 'translate-x-1'}`} />
        </button>
      </div>
      <div className="mt-5 grid grid-cols-2 gap-3">
        <div className="rounded-lg bg-emerald-50 p-3">
          <p className="text-xs text-emerald-700">Success count</p>
          <p className="mt-1 text-2xl font-semibold tabular-nums text-emerald-800">{successCount.toLocaleString()}</p>
        </div>
        <div className="rounded-lg bg-rose-50 p-3">
          <p className="text-xs text-rose-700">Error count</p>
          <p className="mt-1 text-2xl font-semibold tabular-nums text-rose-800">{errorCount.toLocaleString()}</p>
        </div>
      </div>
      <div className="mt-3 h-1.5 overflow-hidden rounded-full bg-rose-100">
        <div className="h-full bg-emerald-500 transition-all" style={{ width: `${successPercent}%` }} />
      </div>
      <p className="mt-2 flex items-center gap-1 text-[10px] text-slate-500">
        <Activity size={12} />
        {enabled ? 'Traffic active — this continues through ring cutover.' : 'Simulator paused.'}
      </p>
    </section>
  )
}
