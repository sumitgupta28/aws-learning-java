import { formatBytes, formatTimestamp } from '../utils/documents'

export default function DocumentDetailModal({ detail, loading, onClose }) {
  if (!detail && !loading) return null
  const document = detail?.document

  return (
    <div className="fixed inset-0 z-50 grid place-items-center bg-slate-950/80 p-4 backdrop-blur-sm" role="dialog" aria-modal="true" aria-label="Document details" onMouseDown={(event) => {
      if (event.target === event.currentTarget) onClose()
    }}>
      <div className="max-h-[90vh] w-full max-w-2xl overflow-auto rounded-3xl border border-white/10 bg-[#0b1726] p-6 shadow-2xl sm:p-8">
        <div className="flex items-start justify-between gap-4">
          <div>
            <p className="eyebrow">Document detail</p>
            <h2 className="mt-2 truncate font-['Space_Grotesk'] text-2xl font-semibold">{document?.fileName || 'Loading…'}</h2>
          </div>
          <button type="button" className="button-secondary !px-3 !py-2" onClick={onClose} aria-label="Close details">×</button>
        </div>

        {loading && <p className="py-16 text-center text-sm text-slate-400">Preparing temporary asset links…</p>}

        {!loading && document && (
          <>
            {detail.thumbnailUrl ? (
              <img className="mt-6 max-h-80 w-full rounded-2xl border border-white/10 object-contain bg-slate-950/50" src={detail.thumbnailUrl} alt={`Thumbnail of ${document.fileName}`} />
            ) : (
              <div className="mt-6 rounded-2xl border border-white/10 bg-slate-950/50 px-6 py-12 text-center text-slate-500">
                {document.contentType === 'application/pdf' ? 'PDF processing details' : 'No preview available yet'}
              </div>
            )}

            <dl className="mt-6 grid gap-4 sm:grid-cols-2">
              <div><dt className="text-xs uppercase tracking-wider text-slate-500">Status</dt><dd className="mt-1 font-semibold">{document.status}</dd></div>
              <div><dt className="text-xs uppercase tracking-wider text-slate-500">Size</dt><dd className="mt-1 font-semibold">{formatBytes(document.sizeBytes)}</dd></div>
              <div><dt className="text-xs uppercase tracking-wider text-slate-500">Created</dt><dd className="mt-1 font-semibold">{formatTimestamp(document.createdAt)}</dd></div>
              <div><dt className="text-xs uppercase tracking-wider text-slate-500">Updated</dt><dd className="mt-1 font-semibold">{formatTimestamp(document.updatedAt)}</dd></div>
            </dl>

            {Object.keys(document.metadata || {}).length > 0 && (
              <div className="mt-6 rounded-2xl border border-white/10 bg-white/[0.025] p-4">
                <h3 className="text-sm font-bold text-slate-200">Extracted metadata</h3>
                <dl className="mt-3 space-y-2">
                  {Object.entries(document.metadata).map(([key, value]) => (
                    <div key={key} className="flex justify-between gap-5 text-xs">
                      <dt className="text-slate-500">{key}</dt>
                      <dd className="max-w-[70%] truncate font-mono text-slate-300">{value || '—'}</dd>
                    </div>
                  ))}
                </dl>
              </div>
            )}

            {document.errorMessage && <p className="mt-6 rounded-xl bg-rose-400/10 p-4 text-sm text-rose-200">{document.errorMessage}</p>}

            <div className="mt-7 flex flex-wrap gap-3">
              {detail.originalUrl && <a className="button-secondary" href={detail.originalUrl} target="_blank" rel="noreferrer">Download original</a>}
              {detail.processedUrl && <a className="button-primary" href={detail.processedUrl} target="_blank" rel="noreferrer">Download processed</a>}
            </div>
          </>
        )}
      </div>
    </div>
  )
}
