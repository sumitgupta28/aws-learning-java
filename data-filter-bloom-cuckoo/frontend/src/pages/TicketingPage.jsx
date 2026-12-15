import { useCallback, useEffect, useMemo, useState } from 'react'
import { api, errorMessage } from '../services/api'
import RedisStatePanel from '../components/RedisStatePanel'

const SEAT_IDS = [...'AAAAAAAAAA', ...'BBBBBBBBBB'].map((row, index) => `${row}${index % 10 + 1}`)

function normalizeSeat(seat) {
  const id = seat.seatId || seat.id || seat.seat
  const status = (seat.status || 'AVAILABLE').toUpperCase()
  return { id, status, countdownSeconds: Number(seat.countdownSeconds ?? 0) }
}

function remainingTime(seat) {
  return `${Math.max(0, seat.countdownSeconds ?? 0)}s`
}

export default function TicketingPage() {
  const [seats, setSeats] = useState([])
  const [loading, setLoading] = useState(true)
  const [pendingSeat, setPendingSeat] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const loadSeats = useCallback(async (quiet = false) => {
    if (!quiet) setLoading(true)
    try {
      const { data } = await api.get('/tickets/seats')
      const values = Array.isArray(data) ? data : data.seats || data.items || []
      setSeats(values.map(normalizeSeat))
      setError('')
    } catch (requestError) {
      setError(errorMessage(requestError))
      if (seats.length === 0) setSeats(SEAT_IDS.map((id) => ({ id, status: 'UNAVAILABLE', countdownSeconds: 0 })))
    } finally {
      setLoading(false)
    }
  }, [seats.length])

  useEffect(() => {
    loadSeats()
    const poll = window.setInterval(() => loadSeats(true), 1000)
    return () => window.clearInterval(poll)
  }, [loadSeats])

  const executeSeatAction = async (action, seatId, message) => {
    setPendingSeat(`${action}:${seatId}`)
    setNotice('')
    setError('')
    try {
      if (action === 'hold' || action === 'double-book') await api.post(`/tickets/hold/${seatId}`)
      if (action === 'confirm') await api.post(`/tickets/confirm/${seatId}`)
      if (action === 'release') await api.delete(`/tickets/release/${seatId}`)
      setNotice(message)
      await loadSeats(true)
    } catch (requestError) {
      setError(errorMessage(requestError))
    } finally {
      setPendingSeat('')
    }
  }

  const seatById = useMemo(() => new Map(seats.map((seat) => [seat.id, seat])), [seats])
  const activeHolds = seats.filter((seat) => seat.status === 'HELD')
  const soldCount = seats.filter((seat) => seat.status === 'SOLD').length
  const heldCount = activeHolds.length
  const availableCount = seats.filter((seat) => seat.status === 'AVAILABLE').length

  return (
    <div>
      <section className="mb-10 flex flex-col justify-between gap-6 md:flex-row md:items-end">
        <div className="max-w-3xl"><p className="eyebrow mb-3">Cuckoo filter · Inventory control</p><h1 className="text-3xl font-bold tracking-tight sm:text-5xl">Reserve the perfect seat.</h1><p className="mt-4 max-w-2xl text-base leading-7 text-slate-400">Click an available seat to hold it for a short time. Live inventory refreshes every second.</p></div>
        <div className="flex items-center gap-2 rounded-full border border-white/10 bg-white/5 px-4 py-2 text-xs font-semibold text-slate-400"><span className="pulse-soft h-2 w-2 rounded-full bg-emerald-400" />Live inventory</div>
      </section>

      {error && <div role="alert" className="mb-6 rounded-xl border border-rose-400/20 bg-rose-400/10 px-4 py-3 text-sm text-rose-200">{error}</div>}
      {notice && <div role="status" className="mb-6 rounded-xl border border-cyan-400/20 bg-cyan-400/10 px-4 py-3 text-sm text-cyan-200">{notice}</div>}

      <div className="grid gap-6 xl:grid-cols-[1fr_300px_320px]">
        <section className="panel overflow-hidden">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-white/10 px-6 py-5 sm:px-8"><div><h2 className="font-bold">Main floor</h2><p className="mt-1 text-sm text-slate-500">20 seats · General admission</p></div><div className="flex gap-4 text-xs text-slate-400"><span><i className="mr-1.5 inline-block h-2 w-2 rounded-full bg-emerald-400" />Available {availableCount}</span><span><i className="mr-1.5 inline-block h-2 w-2 rounded-full bg-amber-400" />Held {heldCount}</span><span><i className="mr-1.5 inline-block h-2 w-2 rounded-full bg-slate-600" />Booked {soldCount}</span></div></div>
          <div className="p-6 sm:p-10">
            <div className="mx-auto mb-10 h-2 max-w-md rounded-[100%] bg-gradient-to-r from-transparent via-cyan-300/70 to-transparent shadow-[0_8px_25px_rgba(34,211,238,.25)]" /><p className="mb-8 text-center text-[10px] font-bold uppercase tracking-[.4em] text-slate-600">Stage</p>
            <div className="mx-auto grid max-w-3xl grid-cols-5 gap-3 sm:grid-cols-10 sm:gap-4">
              {loading && seats.length === 0 ? SEAT_IDS.map((id) => <div key={id} className="aspect-square animate-pulse rounded-xl bg-white/5" />) : SEAT_IDS.map((id) => {
                const seat = seatById.get(id) || { id, status: 'UNAVAILABLE', countdownSeconds: 0 }
                const held = seat.status === 'HELD'
                const available = seat.status === 'AVAILABLE'
                const booked = seat.status === 'SOLD'
                return <button key={id} type="button" disabled={!available || pendingSeat.endsWith(id)} onClick={() => executeSeatAction('hold', id, `Seat ${id} is now on hold.`)} aria-label={`Seat ${id}, ${seat.status.toLowerCase()}`} className={`group relative aspect-square rounded-xl border text-xs font-bold transition ${available ? 'border-emerald-400/30 bg-emerald-400/10 text-emerald-200 hover:-translate-y-1 hover:border-emerald-300 hover:bg-emerald-400/20 hover:shadow-lg hover:shadow-emerald-500/10' : held ? 'border-amber-400/40 bg-amber-400/15 text-amber-200' : booked || seat.status === 'UNAVAILABLE' ? 'cursor-not-allowed border-white/5 bg-slate-800/60 text-slate-600' : 'border-rose-400/20 bg-rose-400/10 text-rose-200'}`}><span>{id}</span>{held && <span className="absolute inset-x-0 bottom-1 text-[9px] font-semibold">{remainingTime(seat)}</span>}{pendingSeat.endsWith(id) && <span className="absolute inset-0 grid place-items-center rounded-xl bg-slate-950/80 text-[9px]">…</span>}</button>
              })}
            </div>
          </div>
        </section>

        <aside className="panel self-start overflow-hidden xl:sticky xl:top-28">
          <div className="border-b border-white/10 px-6 py-5"><h2 className="font-bold">Active holds</h2><p className="mt-1 text-sm text-slate-500">Temporary reservations in this session.</p></div>
          <div className="min-h-32 space-y-3 p-5">
            {activeHolds.length === 0 ? <div className="rounded-xl border border-dashed border-white/10 px-4 py-8 text-center"><p className="text-sm font-semibold text-slate-400">No active holds</p><p className="mt-1 text-xs text-slate-600">Choose an available seat to begin.</p></div> : activeHolds.map((seat) => <div key={seat.id} className="rounded-xl border border-amber-400/15 bg-amber-400/5 p-4"><div className="flex items-center justify-between"><span className="font-bold text-amber-200">Seat {seat.id}</span><span className="rounded-full bg-amber-400/15 px-2 py-1 font-mono text-xs text-amber-200">{remainingTime(seat)}</span></div><div className="mt-4 flex gap-2"><button className="button-primary flex-1 py-2" disabled={Boolean(pendingSeat)} onClick={() => executeSeatAction('confirm', seat.id, `Seat ${seat.id} confirmed.`)}>Confirm</button><button className="button-secondary py-2" disabled={Boolean(pendingSeat)} onClick={() => executeSeatAction('release', seat.id, `Seat ${seat.id} released.`)}>Release</button></div></div>)}
          </div>
          <div className="border-t border-white/10 bg-slate-950/40 p-5"><p className="mb-3 text-[10px] font-bold uppercase tracking-[.2em] text-slate-500">Concurrency test</p><p className="mb-4 text-xs leading-5 text-slate-500">Attempt a second booking while a hold is active to verify the Cuckoo filter guard.</p><select className="field mb-3" aria-label="Seat for double-book test" defaultValue=""><option value="" disabled>Select an active seat</option>{activeHolds.map((seat) => <option key={seat.id} value={seat.id}>{seat.id}</option>)}</select><button className="button-secondary w-full border-rose-400/20 text-rose-200 hover:border-rose-400/40" disabled={!activeHolds.length || Boolean(pendingSeat)} onClick={(event) => { const seatId = event.currentTarget.previousElementSibling.value; if (seatId) executeSeatAction('double-book', seatId, `Double-book attempt sent for ${seatId}.`) }}>Try double booking</button></div>
        </aside>

        <div className="self-start"><RedisStatePanel path="/tickets/redis" pollMs={1000} /></div>
      </div>
    </div>
  )
}
