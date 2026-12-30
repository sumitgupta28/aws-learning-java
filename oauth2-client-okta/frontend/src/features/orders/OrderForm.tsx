import { useState, type FormEvent } from 'react'
import type { CreateOrderRequest } from '../../types'

interface OrderFormProps {
  submitting: boolean
  error: string | null
  success: string | null
  onCreate: (request: CreateOrderRequest) => Promise<boolean>
}

export function OrderForm({ submitting, error, success, onCreate }: OrderFormProps) {
  const [item, setItem] = useState('')
  const [quantity, setQuantity] = useState(1)

  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    const normalizedItem = item.trim()
    if (!normalizedItem) return

    const created = await onCreate({ item: normalizedItem, quantity })
    if (created) {
      setItem('')
      setQuantity(1)
    }
  }

  return (
    <section className="h-fit rounded-3xl border border-slate-800 bg-slate-900/80 p-6 sm:p-8">
      <p className="text-sm font-semibold uppercase tracking-[0.18em] text-cyan-400">
        New order
      </p>
      <h2 className="mt-2 text-2xl font-semibold text-white">Add an item</h2>
      <p className="mt-2 text-sm leading-6 text-slate-400">
        The resource server assigns its ID and derives ownership from your validated JWT.
      </p>

      <form className="mt-7 grid gap-5" onSubmit={(event) => void submit(event)}>
        <label className="grid gap-2 text-sm font-medium text-slate-200">
          Item
          <input
            className="rounded-xl border border-slate-700 bg-slate-950 px-4 py-3 text-slate-100 placeholder:text-slate-600"
            maxLength={120}
            name="item"
            placeholder="Wireless keyboard"
            required
            value={item}
            onChange={(event) => setItem(event.target.value)}
          />
        </label>

        <label className="grid gap-2 text-sm font-medium text-slate-200">
          Quantity
          <input
            className="rounded-xl border border-slate-700 bg-slate-950 px-4 py-3 text-slate-100"
            max={100}
            min={1}
            name="quantity"
            type="number"
            value={quantity}
            onChange={(event) => setQuantity(event.target.valueAsNumber)}
          />
        </label>

        {error ? (
          <p className="rounded-xl border border-rose-900 bg-rose-950/50 px-4 py-3 text-sm text-rose-200" role="alert">
            {error}
          </p>
        ) : null}
        {success ? (
          <p className="rounded-xl border border-emerald-900 bg-emerald-950/50 px-4 py-3 text-sm text-emerald-200" role="status">
            {success}
          </p>
        ) : null}

        <button
          className="rounded-xl bg-cyan-400 px-5 py-3 font-bold text-slate-950 transition hover:bg-cyan-300 disabled:cursor-not-allowed disabled:opacity-50"
          disabled={submitting || !item.trim() || !Number.isFinite(quantity)}
          type="submit"
        >
          {submitting ? 'Creating…' : 'Create order'}
        </button>
      </form>
    </section>
  )
}
