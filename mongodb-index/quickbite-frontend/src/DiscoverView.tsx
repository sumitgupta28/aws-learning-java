import { Loader2, MapPin, Star } from 'lucide-react'
import { useEffect, useState } from 'react'
import { errorMessage, nearby, placeOrder } from './api'
import { LOCATIONS, TAGS } from './constants'
import type { Restaurant, User } from './types'

interface Props {
  user: User | null
  onNeedLogin: () => void
  onOrdered: () => void
}

export default function DiscoverView({ user, onNeedLogin, onOrdered }: Props) {
  const [radiusKm, setRadiusKm] = useState(5)
  const [locationIdx, setLocationIdx] = useState(0)
  const [tag, setTag] = useState('All')
  const [restaurants, setRestaurants] = useState<Restaurant[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    const loc = LOCATIONS[locationIdx]
    let cancelled = false
    setLoading(true)
    setError(null)
    nearby(loc.lng, loc.lat, radiusKm * 1000, tag === 'All' ? null : tag)
      .then((r) => !cancelled && setRestaurants(r))
      .catch((e) => !cancelled && setError(errorMessage(e)))
      .finally(() => !cancelled && setLoading(false))
    return () => {
      cancelled = true
    }
  }, [radiusKm, locationIdx, tag])

  const order = async (r: Restaurant) => {
    if (!user) {
      onNeedLogin()
      return
    }
    try {
      await placeOrder(user.id, r.name, [`${r.cuisine} chef's special`], 15.99)
      setNotice(`Order placed at ${r.name}!`)
      onOrdered()
    } catch (e) {
      setError(errorMessage(e))
    }
  }

  return (
    <div className="space-y-6">
      <div className="grid gap-4 rounded-xl bg-white p-4 shadow-sm sm:grid-cols-2">
        <label className="text-sm">
          <span className="mb-1 block font-medium text-slate-700">Location</span>
          <select
            value={locationIdx}
            onChange={(e) => setLocationIdx(Number(e.target.value))}
            className="w-full rounded-md border border-slate-300 px-2 py-2"
          >
            {LOCATIONS.map((l, i) => (
              <option key={l.name} value={i}>
                {l.name} ({l.lng}, {l.lat})
              </option>
            ))}
          </select>
        </label>
        <label className="text-sm">
          <span className="mb-1 block font-medium text-slate-700">Radius: {radiusKm} km</span>
          <input
            type="range"
            min={1}
            max={15}
            value={radiusKm}
            onChange={(e) => setRadiusKm(Number(e.target.value))}
            className="w-full accent-orange-500"
          />
        </label>
        <div className="flex flex-wrap gap-2 sm:col-span-2">
          {TAGS.map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => setTag(t)}
              className={`rounded-full border px-3 py-1 text-sm ${
                tag === t
                  ? 'border-orange-500 bg-orange-500 text-white'
                  : 'border-slate-300 text-slate-700 hover:border-orange-400'
              }`}
            >
              {t}
            </button>
          ))}
        </div>
      </div>

      {notice && <p className="rounded-md bg-green-50 p-3 text-sm text-green-700">{notice}</p>}
      {error && (
        <p role="alert" className="rounded-md bg-red-50 p-3 text-sm text-red-700">
          {error}
        </p>
      )}

      {loading ? (
        <div className="flex items-center gap-2 text-slate-500">
          <Loader2 className="animate-spin" size={18} /> Finding restaurants…
        </div>
      ) : restaurants.length === 0 ? (
        <p className="rounded-xl bg-white p-10 text-center text-slate-500">
          No restaurants within {radiusKm} km. Try a larger radius or another tag.
        </p>
      ) : (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {restaurants.map((r) => (
            <article key={r.id} className="flex flex-col rounded-xl bg-white p-4 shadow-sm ring-1 ring-slate-200">
              <div className="flex items-start justify-between gap-2">
                <h3 className="font-semibold text-slate-900">{r.name}</h3>
                <span className="flex items-center gap-1 text-sm font-medium text-amber-600">
                  <Star size={14} fill="currentColor" /> {r.rating.toFixed(1)}
                </span>
              </div>
              <p className="text-sm text-slate-500">{r.cuisine}</p>
              <p className="mt-1 flex items-center gap-1 text-sm text-slate-600">
                <MapPin size={14} />
                {r.distanceMeters === null ? '—' : `${(r.distanceMeters / 1000).toFixed(1)} km away`}
              </p>
              <div className="mt-3 flex flex-wrap gap-1">
                {r.tags.map((t) => (
                  <span key={t} className="rounded-full bg-orange-50 px-2 py-0.5 text-xs text-orange-700">
                    {t}
                  </span>
                ))}
              </div>
              <button
                type="button"
                onClick={() => order(r)}
                className="mt-4 rounded-md bg-orange-500 py-2 text-sm font-medium text-white hover:bg-orange-600"
              >
                Order Now
              </button>
            </article>
          ))}
        </div>
      )}
    </div>
  )
}
