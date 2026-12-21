import { useCallback, useEffect, useState } from 'react'
import DocumentCard from './components/DocumentCard'
import DocumentDetailModal from './components/DocumentDetailModal'
import UploadDropzone from './components/UploadDropzone'
import { api, errorMessage } from './services/api'
import { uploadToPresignedUrl } from './services/upload'
import { isInFlight } from './utils/documents'

const pollIntervalMs = 3000

export default function App() {
  const [documents, setDocuments] = useState([])
  const [loading, setLoading] = useState(true)
  const [uploading, setUploading] = useState(false)
  const [uploadProgress, setUploadProgress] = useState(0)
  const [polling, setPolling] = useState(true)
  const [detail, setDetail] = useState(null)
  const [detailLoading, setDetailLoading] = useState(false)
  const [deletingId, setDeletingId] = useState('')
  const [error, setError] = useState('')

  const loadDocuments = useCallback(async (quiet = false) => {
    if (!quiet) setLoading(true)
    try {
      const { data } = await api.get('/v1/documents')
      setDocuments(data)
    } catch (requestError) {
      setError(errorMessage(requestError))
    } finally {
      if (!quiet) setLoading(false)
    }
  }, [])

  useEffect(() => {
    loadDocuments()
  }, [loadDocuments])

  useEffect(() => {
    if (!polling || !documents.some(isInFlight)) return undefined
    const timer = window.setInterval(() => loadDocuments(true), pollIntervalMs)
    return () => window.clearInterval(timer)
  }, [documents, loadDocuments, polling])

  const upload = async (file) => {
    setUploading(true)
    setUploadProgress(0)
    setError('')
    try {
      const { data } = await api.post('/v1/documents/upload-url', {
        fileName: file.name,
        contentType: file.type,
        sizeBytes: file.size,
      })
      await uploadToPresignedUrl(data.uploadUrl, file, setUploadProgress)
      setUploadProgress(100)
      await loadDocuments(true)
      setPolling(true)
    } catch (requestError) {
      setError(errorMessage(requestError))
    } finally {
      setUploading(false)
    }
  }

  const openDocument = async (documentId) => {
    setDetailLoading(true)
    setDetail(null)
    setError('')
    try {
      const { data } = await api.get(`/v1/documents/${documentId}`)
      setDetail(data)
    } catch (requestError) {
      setError(errorMessage(requestError))
    } finally {
      setDetailLoading(false)
    }
  }

  const deleteDocument = async (documentId) => {
    if (!window.confirm('Delete this document and all processed objects?')) return
    setDeletingId(documentId)
    setError('')
    try {
      await api.delete(`/v1/documents/${documentId}`)
      setDocuments((current) => current.filter((document) => document.documentId !== documentId))
      setDetail(null)
    } catch (requestError) {
      setError(errorMessage(requestError))
    } finally {
      setDeletingId('')
    }
  }

  const activeCount = documents.filter(isInFlight).length

  return (
    <div className="min-h-screen">
      <header className="border-b border-white/5 bg-ink/65 backdrop-blur-xl">
        <div className="mx-auto flex max-w-7xl items-center justify-between px-5 py-5 sm:px-8">
          <div className="flex items-center gap-3">
            <span className="grid h-10 w-10 place-items-center rounded-xl bg-accent font-['Space_Grotesk'] font-bold text-ink">D</span>
            <div><p className="font-['Space_Grotesk'] font-bold text-white">DocumentFlow</p><p className="text-[10px] uppercase tracking-[0.2em] text-slate-500">Event processing lab</p></div>
          </div>
          <div className="flex items-center gap-3 text-xs text-slate-400">
            <span className="h-2 w-2 rounded-full bg-accent shadow-[0_0_12px_#39d5c4]" />
            AWS SDK · S3 · Lambda
          </div>
        </div>
      </header>

      <main className="mx-auto max-w-7xl px-5 py-10 sm:px-8 sm:py-14">
        <section className="mb-10 max-w-3xl">
          <p className="eyebrow">Async media pipeline</p>
          <h1 className="mt-3 font-['Space_Grotesk'] text-4xl font-semibold tracking-tight text-white sm:text-6xl">
            Upload once.<br /><span className="text-slate-500">Process in the background.</span>
          </h1>
          <p className="mt-5 max-w-2xl text-base leading-7 text-slate-400">
            Direct S3 uploads trigger a Java Lambda for thumbnails and PDF metadata, while DynamoDB keeps the status authoritative.
          </p>
        </section>

        {error && (
          <div className="mb-6 flex items-start justify-between gap-4 rounded-xl border border-rose-400/20 bg-rose-400/10 px-4 py-3 text-sm text-rose-200" role="alert">
            <span>{error}</span>
            <button type="button" onClick={() => setError('')} aria-label="Dismiss error">×</button>
          </div>
        )}

        <div className="grid gap-7 lg:grid-cols-[380px_1fr]">
          <UploadDropzone busy={uploading} progress={uploadProgress} onUpload={upload} />

          <section className="panel p-6 sm:p-8">
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div>
                <p className="eyebrow">Document registry</p>
                <h2 className="mt-2 font-['Space_Grotesk'] text-2xl font-semibold text-white">Processing queue</h2>
              </div>
              <button
                type="button"
                className={`rounded-full border px-3 py-1.5 text-xs font-bold ${
                  polling && activeCount > 0
                    ? 'border-accent/30 bg-accent/10 text-accent'
                    : 'border-white/10 bg-white/5 text-slate-400'
                }`}
                onClick={() => setPolling((value) => !value)}
              >
                ● {polling && activeCount > 0 ? `Polling ${activeCount}` : 'Auto-refresh paused'}
              </button>
            </div>

            <div className="mt-6 grid gap-3 sm:grid-cols-3">
              <div className="rounded-xl border border-white/10 bg-slate-950/30 p-4"><p className="text-xs text-slate-500">Total</p><p className="mt-1 text-2xl font-bold">{documents.length}</p></div>
              <div className="rounded-xl border border-white/10 bg-slate-950/30 p-4"><p className="text-xs text-slate-500">In flight</p><p className="mt-1 text-2xl font-bold text-sky-300">{activeCount}</p></div>
              <div className="rounded-xl border border-white/10 bg-slate-950/30 p-4"><p className="text-xs text-slate-500">Completed</p><p className="mt-1 text-2xl font-bold text-emerald-300">{documents.filter((document) => document.status === 'COMPLETED').length}</p></div>
            </div>

            {loading ? (
              <div className="py-20 text-center text-sm text-slate-500">Loading document state…</div>
            ) : documents.length === 0 ? (
              <div className="py-20 text-center">
                <p className="font-semibold text-slate-300">No documents yet</p>
                <p className="mt-1 text-sm text-slate-500">Upload a file to start the event-driven workflow.</p>
              </div>
            ) : (
              <div className="mt-6 grid gap-4 md:grid-cols-2">
                {documents.map((document) => (
                  <DocumentCard
                    key={document.documentId}
                    document={document}
                    onOpen={openDocument}
                    onDelete={deleteDocument}
                    deleting={deletingId === document.documentId}
                  />
                ))}
              </div>
            )}
          </section>
        </div>
      </main>

      <DocumentDetailModal
        detail={detail}
        loading={detailLoading}
        onClose={() => {
          setDetail(null)
          setDetailLoading(false)
        }}
      />
    </div>
  )
}
