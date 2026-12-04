import type { SimulationMode } from '../types'

export const OUTCOMES: { mode: SimulationMode; label: string; explanation: string }[] = [
  { mode: 'APPROVE', label: 'Approve', explanation: 'Payment succeeds; order is CONFIRMED (201).' },
  { mode: 'DECLINE', label: 'Decline', explanation: 'Card declined by payment-service; order FAILED (402).' },
  {
    mode: 'SIMULATE_TIMEOUT',
    label: 'Simulate timeout',
    explanation: 'Server sleeps past the 2 s gRPC deadline: DEADLINE_EXCEEDED (504).',
  },
  {
    mode: 'SIMULATE_UNAVAILABLE',
    label: 'Simulate unavailable',
    explanation: 'gRPC UNAVAILABLE; the client retries 3× then gives up (503).',
  },
]

interface Props {
  value: SimulationMode
  onChange: (mode: SimulationMode) => void
  disabled?: boolean
}

export default function PaymentOutcomeSelector({ value, onChange, disabled }: Props) {
  return (
    <fieldset disabled={disabled}>
      <legend className="text-sm font-medium text-slate-700">Payment outcome</legend>
      <div className="mt-2 space-y-1.5" role="radiogroup" aria-label="Payment outcome">
        {OUTCOMES.map((o) => (
          <label
            key={o.mode}
            className={`flex cursor-pointer gap-2 rounded-lg border p-2 text-sm ${
              value === o.mode ? 'border-indigo-400 bg-indigo-50' : 'border-slate-200 hover:bg-slate-50'
            }`}
          >
            <input
              type="radio"
              name="simulationMode"
              value={o.mode}
              checked={value === o.mode}
              onChange={() => onChange(o.mode)}
              className="mt-0.5 accent-indigo-600"
            />
            <span>
              <span className="font-medium text-slate-800">{o.label}</span>
              <span className="block text-xs text-slate-500">{o.explanation}</span>
            </span>
          </label>
        ))}
      </div>
    </fieldset>
  )
}
