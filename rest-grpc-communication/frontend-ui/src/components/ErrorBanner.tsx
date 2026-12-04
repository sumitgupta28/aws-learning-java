import type { ApiProblem } from '../types'

interface Props {
  problem: ApiProblem
  onDismiss: () => void
}

export default function ErrorBanner({ problem, onDismiss }: Props) {
  const extras: [string, string][] = []
  if (problem.status !== undefined) extras.push(['HTTP status', String(problem.status)])
  if (problem.grpcStatus) extras.push(['gRPC status', problem.grpcStatus])
  if (problem.attempts !== undefined) extras.push(['Attempts', String(problem.attempts)])
  if (problem.latencyMs !== undefined) extras.push(['Latency', `${problem.latencyMs} ms`])
  if (problem.orderId) extras.push(['Order ID', problem.orderId])

  return (
    <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-900">
      <div className="flex items-start justify-between gap-4">
        <div>
          <p className="font-semibold">{problem.title}</p>
          {problem.detail && <p className="mt-1">{problem.detail}</p>}
          {problem.network && <p className="mt-1 text-xs">Is order-service running on port 8094?</p>}
        </div>
        <button type="button" onClick={onDismiss} aria-label="Dismiss error" className="text-rose-400 hover:text-rose-700">
          ✕
        </button>
      </div>
      {extras.length > 0 && (
        <dl className="mt-3 flex flex-wrap gap-x-6 gap-y-1 text-xs">
          {extras.map(([k, v]) => (
            <div key={k} className="flex gap-1">
              <dt className="text-rose-700">{k}:</dt>
              <dd className="font-mono font-medium">{v}</dd>
            </div>
          ))}
        </dl>
      )}
      {problem.errors.length > 0 && (
        <ul className="mt-3 list-disc space-y-0.5 pl-5 text-xs">
          {problem.errors.map((e, i) => (
            <li key={`${e.field}-${i}`}>
              <span className="font-mono">{e.field}</span>: {e.message}
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
