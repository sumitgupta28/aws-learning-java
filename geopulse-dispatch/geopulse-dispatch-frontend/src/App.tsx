import { useEffect, useMemo, useState } from 'react'
import { Circle, MapContainer, Marker, Popup, TileLayer } from 'react-leaflet'
import { Bar, BarChart, CartesianGrid, Legend, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'

const API = 'http://localhost:8098'

interface IndexDefinition {
  indexName: string
  indexType: string
  tableName: string
  ddl: string
  enabled: boolean
  sizeBytes: number
  realWorldAnalogy: string
  targetQueryPreset: string
}
interface QueryPreset { id: string; title: string; description: string; indexType: string }
interface ExplainResponse {
  preset: string
  sql: string
  planningTimeMs: number
  executionTimeMs: number
  sharedHitBlocks: number
  sharedReadBlocks: number
  heapFetches: number
  scanTypes: string[]
  plan: Record<string, unknown>
  rawExplainJson: string
}
interface VenueResponse { id: number; name: string; category: string; city: string; longitude: number; latitude: number; distanceMeters: number }

function App() {
  const [indexes, setIndexes] = useState<IndexDefinition[]>([])
  const [presets, setPresets] = useState<QueryPreset[]>([])
  const [selectedPreset, setSelectedPreset] = useState('time-range')
  const [result, setResult] = useState<ExplainResponse>()
  const [venues, setVenues] = useState<VenueResponse[]>([])
  const [message, setMessage] = useState('')
  const [history, setHistory] = useState<Array<{ run: number; time: number; reads: number }>>([])
  const [mapCenter] = useState<[number, number]>([30.2672, -97.7431])

  async function loadIndexes() {
    const response = await fetch(`${API}/api/indexes`)
    if (response.ok) setIndexes(await response.json())
  }

  useEffect(() => {
    void loadIndexes()
    fetch(`${API}/api/query-presets`).then((response) => response.json()).then(setPresets)
  }, [])

  async function toggleIndex(index: IndexDefinition) {
    setMessage(index.enabled ? `Disabling ${index.indexName}…` : `Creating ${index.indexName}…`)
    const response = await fetch(`${API}/api/indexes/${index.indexName}${index.enabled ? '' : '/enable'}`, {
      method: index.enabled ? 'DELETE' : 'POST',
    })
    const action = await response.json()
    setMessage(action.message)
    await loadIndexes()
  }

  async function clusterEvents() {
    setMessage('Clustering dispatch_events…')
    const response = await fetch(`${API}/api/indexes/cluster-events`, { method: 'POST' })
    const action = await response.json()
    setMessage(action.message)
    await loadIndexes()
  }

  async function runExplain(preset = selectedPreset) {
    setMessage(`Running ${preset}…`)
    const response = await fetch(`${API}/api/explain`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ preset, parameters: {} }),
    })
    if (!response.ok) {
      setMessage(await response.text())
      return
    }
    const data = await response.json() as ExplainResponse
    setResult(data)
    setHistory((current) => [...current, {
      run: current.length + 1,
      time: Number(data.executionTimeMs.toFixed(2)),
      reads: data.sharedHitBlocks + data.sharedReadBlocks,
    }])
    setMessage(`Execution completed in ${data.executionTimeMs.toFixed(2)} ms`)
  }

  async function loadRadius() {
    const response = await fetch(`${API}/api/venues/radius?longitude=-97.7431&latitude=30.2672&meters=10000&limit=100`)
    if (response.ok) setVenues(await response.json())
  }

  useEffect(() => { void loadRadius() }, [])

  const storageData = useMemo(() => indexes
    .filter((index) => index.enabled)
    .map((index) => ({ name: index.indexName.replace('idx_orders_', '').replace('idx_venues_', '').replace('idx_dispatch_', ''), mb: index.sizeBytes / 1024 / 1024 })), [indexes])

  return (
    <main className="min-h-screen bg-[#07101f] text-slate-100">
      <header className="border-b border-cyan-400/10 bg-[#0a1526] px-6 py-5">
        <div className="mx-auto max-w-[1500px]">
          <p className="text-xs font-bold uppercase tracking-[0.25em] text-cyan-400">Database Index Laboratory</p>
          <h1 className="mt-1 text-3xl font-semibold tracking-tight">GeoPulse Dispatch</h1>
        </div>
      </header>

      <div className="mx-auto grid max-w-[1500px] grid-cols-12 gap-5 p-5">
        <aside className="col-span-12 lg:col-span-3">
          <section className="rounded-2xl border border-slate-700/60 bg-[#0d1929] p-4">
            <div className="mb-4 flex items-center justify-between">
              <h2 className="font-semibold">Index catalog</h2>
              <button onClick={() => void clusterEvents()} className="rounded-md bg-violet-500 px-3 py-1.5 text-xs font-bold">CLUSTER</button>
            </div>
            <div className="space-y-2">
              {indexes.map((index) => (
                <button key={index.indexName} onClick={() => void toggleIndex(index)} className="w-full rounded-xl border border-slate-700/60 bg-slate-950/30 p-3 text-left hover:border-cyan-400/50">
                  <div className="flex items-center justify-between"><b className="text-sm">{index.indexName}</b><span className={`h-2.5 w-2.5 rounded-full ${index.enabled ? 'bg-emerald-400' : 'bg-slate-600'}`} /></div>
                  <p className="mt-1 text-xs text-slate-400">{index.indexType} · {index.tableName}</p>
                  {index.enabled && <p className="mt-1 text-xs text-cyan-300">{(index.sizeBytes / 1024 / 1024).toFixed(2)} MB</p>}
                </button>
              ))}
            </div>
          </section>
        </aside>

        <section className="col-span-12 space-y-5 lg:col-span-9">
          <div className="grid grid-cols-1 gap-5 xl:grid-cols-3">
            <section className="rounded-2xl border border-slate-700/60 bg-[#0d1929] p-4 xl:col-span-2">
              <h2 className="font-semibold">Query benchmark</h2>
              <div className="mt-3 flex flex-wrap gap-2">
                {presets.map((preset) => (
                  <button key={preset.id} onClick={() => setSelectedPreset(preset.id)} className={`rounded-lg border px-3 py-2 text-xs ${selectedPreset === preset.id ? 'border-cyan-400 bg-cyan-400/10 text-cyan-200' : 'border-slate-700 text-slate-400'}`}>{preset.title}</button>
                ))}
              </div>
              <button onClick={() => void runExplain(selectedPreset)} className="mt-4 w-full rounded-lg bg-cyan-400 py-2.5 font-bold text-slate-950">Run EXPLAIN ANALYZE</button>
              {message && <p className="mt-3 text-xs text-slate-400">{message}</p>}
            </section>

            <section className="rounded-2xl border border-slate-700/60 bg-[#0d1929] p-4">
              <h2 className="font-semibold">Last execution</h2>
              {result ? (
                <div className="mt-4 grid grid-cols-2 gap-3 text-center">
                  <div className="rounded-xl bg-slate-950/40 p-3"><b className="text-xl text-cyan-300">{result.executionTimeMs.toFixed(2)}</b><p className="text-xs text-slate-500">ms execution</p></div>
                  <div className="rounded-xl bg-slate-950/40 p-3"><b className="text-xl text-violet-300">{result.heapFetches}</b><p className="text-xs text-slate-500">heap fetches</p></div>
                  <div className="rounded-xl bg-slate-950/40 p-3"><b className="text-lg">{result.sharedHitBlocks}</b><p className="text-xs text-slate-500">buffer hits</p></div>
                  <div className="rounded-xl bg-slate-950/40 p-3"><b className="text-lg">{result.sharedReadBlocks}</b><p className="text-xs text-slate-500">disk reads</p></div>
                </div>
              ) : <p className="mt-5 text-sm text-slate-500">Run a preset to collect telemetry.</p>}
            </section>
          </div>

          <div className="grid grid-cols-1 gap-5 xl:grid-cols-2">
            <section className="rounded-2xl border border-slate-700/60 bg-[#0d1929] p-4">
              <h2 className="font-semibold">Execution history</h2>
              <div className="mt-3 h-64">
                <ResponsiveContainer width="100%" height="100%"><LineChart data={history}><CartesianGrid stroke="#334155" /><XAxis dataKey="run" /><YAxis /><Tooltip /><Legend /><Line type="monotone" dataKey="time" stroke="#22d3ee" name="ms" /><Line type="monotone" dataKey="reads" stroke="#a78bfa" name="buffer I/O" /></LineChart></ResponsiveContainer>
              </div>
            </section>

            <section className="rounded-2xl border border-slate-700/60 bg-[#0d1929] p-4">
              <h2 className="font-semibold">Index storage footprint</h2>
              <div className="mt-3 h-64">
                <ResponsiveContainer width="100%" height="100%"><BarChart data={storageData}><CartesianGrid stroke="#334155" /><XAxis dataKey="name" hide /><YAxis /><Tooltip /><Bar dataKey="mb" fill="#38bdf8" name="MB" /></BarChart></ResponsiveContainer>
              </div>
            </section>
          </div>

          <section className="rounded-2xl border border-slate-700/60 bg-[#0d1929] p-4">
            <div className="mb-3 flex items-center justify-between"><h2 className="font-semibold">Geospatial radius</h2><button onClick={() => void loadRadius()} className="rounded-md border border-slate-600 px-3 py-1 text-xs">Refresh venues</button></div>
            <div className="h-[360px] overflow-hidden rounded-xl">
              <MapContainer center={mapCenter} zoom={10} style={{ height: '100%', width: '100%' }}>
                <TileLayer attribution="&copy; OpenStreetMap" url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png" />
                <Circle center={mapCenter} radius={10000} pathOptions={{ color: '#22d3ee', fillColor: '#22d3ee', fillOpacity: 0.08 }} />
                {venues.map((venue) => <Marker key={venue.id} position={[venue.latitude, venue.longitude]}><Popup><b>{venue.name}</b><br />{venue.category}<br />{venue.distanceMeters.toFixed(0)} m</Popup></Marker>)}
              </MapContainer>
            </div>
          </section>

          {result && <section className="rounded-2xl border border-slate-700/60 bg-[#0d1929] p-4"><h2 className="font-semibold">Execution plan</h2><p className="mt-2 text-xs text-cyan-300">Scans: {result.scanTypes.join(', ')}</p><pre className="mt-3 max-h-80 overflow-auto rounded-xl bg-slate-950 p-4 text-xs text-slate-300">{JSON.stringify(result.plan, null, 2)}</pre></section>}
        </section>
      </div>
    </main>
  )
}

export default App
