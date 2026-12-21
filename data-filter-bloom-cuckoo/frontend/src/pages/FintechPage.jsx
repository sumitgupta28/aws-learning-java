import { useEffect, useState } from 'react'
import { api, errorMessage } from '../services/api'
import RedisStatePanel from '../components/RedisStatePanel'

const initialPayment = { merchantId: '', cardNumber: '', amount: '' }
const cardNumberOptions = [
  { value: '4242 4242 4242 4242', label: 'Visa - sanctioned demo card' },
  { value: '5555 5555 5555 4444', label: 'Mastercard - sanctioned demo card' },
  { value: '4111 1111 1111 1111', label: 'Visa - clear demo card' },
]

function StatusIcon({ blocked }) {
  return (
    <span className={`grid h-10 w-10 shrink-0 place-items-center rounded-full ${blocked ? 'bg-rose-400/15 text-rose-300' : 'bg-emerald-400/15 text-emerald-300'}`}>
      {blocked ? '×' : '✓'}
    </span>
  )
}

export default function FintechPage() {
  const [form, setForm] = useState(initialPayment)
  const [result, setResult] = useState(null)
  const [submitting, setSubmitting] = useState(false)
  const [sanctions, setSanctions] = useState([])
  const [sanctionValue, setSanctionValue] = useState('')
  const [sanctionType, setSanctionType] = useState('merchantId')
  const [sanctionBusy, setSanctionBusy] = useState(false)
  const [filterStatus, setFilterStatus] = useState(null)
  const [error, setError] = useState('')

  const loadSanctions = async () => {
    try {
      const { data } = await api.get('/fintech/status')
      setFilterStatus(data)
      const items = [
        ...(data.seededItems || data.seeded || []),
        ...(data.addedItems || data.added || []),
      ]
      setSanctions(items)
    } catch (requestError) {
      setError(errorMessage(requestError))
    }
  }

  useEffect(() => { loadSanctions() }, [])

  const submitPayment = async (event) => {
    event.preventDefault()
    setSubmitting(true)
    setError('')
    try {
      const { data } = await api.post('/fintech/screen', {
        merchantId: form.merchantId.trim(),
        cardNumber: form.cardNumber.replace(/[\s-]/g, ''),
      })
      setResult(data)
    } catch (requestError) {
      setError(errorMessage(requestError))
      setResult(null)
    } finally {
      setSubmitting(false)
    }
  }

  const addSanction = async (event) => {
    event.preventDefault()
    if (!sanctionValue.trim()) return
    setSanctionBusy(true)
    setError('')
    try {
      const value = sanctionValue.trim()
      await api.post('/fintech/block', {
        [sanctionType]: sanctionType === 'cardNumber' ? value.replace(/[\s-]/g, '') : value,
      })
      setSanctionValue('')
      await loadSanctions()
    } catch (requestError) {
      setError(errorMessage(requestError))
    } finally {
      setSanctionBusy(false)
    }
  }

  const blocked = result && result.authorized === false
  const removeSanction = async (item) => {
    const separator = item.indexOf(':')
    if (separator < 0) return
    const kind = item.slice(0, separator)
    const value = item.slice(separator + 1)
    setSanctionBusy(true)
    setError('')
    try {
      await api.delete('/fintech/block', {
        data: { [kind === 'card' ? 'cardNumber' : 'merchantId']: value },
      })
      await loadSanctions()
    } catch (requestError) {
      setError(errorMessage(requestError))
    } finally {
      setSanctionBusy(false)
    }
  }

  return (
    <div>
      <section className="mb-10 max-w-3xl">
        <p className="eyebrow mb-3">Bloom filter · Sanctions screening</p>
        <h1 className="text-3xl font-bold tracking-tight sm:text-5xl">Payment security, at speed.</h1>
        <p className="mt-4 max-w-2xl text-base leading-7 text-slate-400">Simulate a card payment and see how a Bloom filter catches sanctioned merchants before authorization.</p>
      </section>

      {error && <div role="alert" className="mb-6 rounded-xl border border-rose-400/20 bg-rose-400/10 px-4 py-3 text-sm text-rose-200">{error}</div>}

      <div className="grid gap-6 lg:grid-cols-[1.15fr_.85fr] xl:grid-cols-[1.1fr_.9fr_.9fr]">
        <section className="panel overflow-hidden">
          <div className="border-b border-white/10 px-6 py-5 sm:px-7"><h2 className="font-bold text-white">Payment simulator</h2><p className="mt-1 text-sm text-slate-500">Enter transaction details to run a sanctions check.</p></div>
          <form onSubmit={submitPayment} className="space-y-5 p-6 sm:p-7">
            <div><label htmlFor="merchant" className="field-label">Merchant ID</label><input id="merchant" className="field" value={form.merchantId} onChange={(e) => setForm({ ...form, merchantId: e.target.value })} placeholder="e.g. Acme Supply Co." required /></div>
            <div>
              <label htmlFor="cardNumber" className="field-label">Card number</label>
              <input id="cardNumber" className="field font-mono tracking-wider" list="payment-card-numbers" inputMode="numeric" autoComplete="cc-number" value={form.cardNumber} onChange={(e) => setForm({ ...form, cardNumber: e.target.value })} placeholder="Select or enter a card number" minLength="13" maxLength="23" required />
              <datalist id="payment-card-numbers">
                {cardNumberOptions.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
              </datalist>
            </div>
            <div><label htmlFor="amount" className="field-label">Amount (USD)</label><input id="amount" className="field" type="number" min="0.01" step="0.01" value={form.amount} onChange={(e) => setForm({ ...form, amount: e.target.value })} placeholder="125.00" required /></div>
            <button className="button-primary w-full" disabled={submitting}>{submitting ? 'Checking sanctions…' : 'Authorize payment'}<span aria-hidden="true">→</span></button>
          </form>
          {result && (
            <div className={`m-6 mt-0 flex gap-4 rounded-xl border p-4 sm:m-7 sm:mt-0 ${blocked ? 'border-rose-400/20 bg-rose-400/10' : 'border-emerald-400/20 bg-emerald-400/10'}`} role="status">
              <StatusIcon blocked={blocked} />
              <div><p className={`font-bold ${blocked ? 'text-rose-200' : 'text-emerald-200'}`}>{blocked ? 'Payment blocked' : 'Payment authorized'}</p><p className="mt-1 text-sm text-slate-400">{result.reason || result.message || (blocked ? 'Merchant matched the sanctions filter.' : 'No sanctions match was found.')}</p>{result.probableMatch != null && <p className="mt-2 text-xs font-semibold uppercase tracking-wider text-slate-500">Probable match: {String(result.probableMatch)}</p>}</div>
            </div>
          )}
        </section>

        <section className="panel p-6 sm:p-7">
          <div className="mb-6 flex items-start justify-between gap-4"><div><h2 className="font-bold">Sanctions filter</h2><p className="mt-1 text-sm text-slate-500">Bloom filter watch list.</p></div><span className="rounded-full bg-emerald-400/10 px-3 py-1 text-xs font-semibold text-emerald-300">● Healthy</span></div>
          <div className="mb-6 grid grid-cols-2 gap-3"><div className="rounded-xl border border-white/10 bg-slate-950/50 p-4"><p className="text-[10px] font-bold uppercase tracking-widest text-slate-500">Entries</p><p className="mt-2 text-2xl font-bold">{filterStatus?.approximateElementCount ?? sanctions.length}</p></div><div className="rounded-xl border border-white/10 bg-slate-950/50 p-4"><p className="text-[10px] font-bold uppercase tracking-widest text-slate-500">Structure</p><p className="mt-2 text-sm font-bold text-cyan-300">Bloom filter</p></div></div>
          <div className="mb-6 max-h-56 overflow-auto rounded-xl border border-white/10">
            {sanctions.length === 0 ? <p className="p-5 text-center text-sm text-slate-500">No sanctioned merchants loaded.</p> : sanctions.map((item, index) => {
              const name = typeof item === 'string'
                ? item
                : item.merchantId || item.cardNumber || item.value || item.name
              return <div key={`${name}-${index}`} className="flex items-center justify-between gap-3 border-b border-white/5 px-4 py-3 last:border-0"><span className="min-w-0 truncate text-sm font-medium text-slate-200">{name}</span><div className="flex shrink-0 items-center gap-2"><span className="text-[10px] font-bold uppercase tracking-wider text-rose-300">Flagged</span><button type="button" className="rounded-md border border-white/10 px-2 py-1 text-xs font-semibold text-slate-300 hover:border-rose-400/30 hover:text-rose-200 disabled:opacity-50" disabled={sanctionBusy} onClick={() => removeSanction(name)} aria-label={`Remove ${name}`}>Remove</button></div></div>
            })}
          </div>
          <form onSubmit={addSanction}>
            <div className="mb-3 flex gap-2">
              <div className="flex-1"><label htmlFor="sanctionType" className="field-label">Identifier type</label><select id="sanctionType" className="field" value={sanctionType} onChange={(event) => {
                setSanctionType(event.target.value)
                setSanctionValue('')
              }}><option value="merchantId">Merchant ID</option><option value="cardNumber">Card number</option></select></div>
              <div className="flex-[2]">
                <label htmlFor="sanctionValue" className="field-label">Add sanctioned identifier</label>
                <input id="sanctionValue" className="field min-w-0" list={sanctionType === 'cardNumber' ? 'sanction-card-numbers' : undefined} inputMode={sanctionType === 'cardNumber' ? 'numeric' : 'text'} autoComplete={sanctionType === 'cardNumber' ? 'cc-number' : 'off'} value={sanctionValue} onChange={(event) => setSanctionValue(event.target.value)} placeholder={sanctionType === 'merchantId' ? 'merchant-123' : 'Select or enter a card number'} required />
                {sanctionType === 'cardNumber' && <datalist id="sanction-card-numbers">
                  {cardNumberOptions.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
                </datalist>}
              </div>
            </div>
            <button className="button-primary w-full" disabled={sanctionBusy}>{sanctionBusy ? 'Adding…' : 'Add to sanctions filter'}</button>
            <p className="mt-3 text-xs leading-5 text-slate-600">Removal rebuilds the Bloom filter from the authoritative Redis block list, avoiding unsafe shared-bit clearing.</p>
          </form>
        </section>

        <div className="lg:col-span-2 xl:col-span-1"><RedisStatePanel path="/fintech/redis" refreshKey={filterStatus} /></div>
      </div>
    </div>
  )
}
