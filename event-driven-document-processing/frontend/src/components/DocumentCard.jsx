import { formatBytes, formatTimestamp } from '../utils/documents'

const statusStyles = {
  PENDING: 'bg-amber-400/10 text-amber-300 border-amber-400/20',
  PROCESSING: 'bg-sky-400/10 text-sky-300 border-sky-400/20',
  COMPLETED: 'bg-emerald-400/10 text-emerald-300 border-emerald-400/20',
  FAILED: 'bg-rose-400/10 text-rose-300 border-rose-400/20',
}

export default function DocumentCard({ document, onOpen, onDelete, deleting }) {
  return (
    <article className="group rounded-2xl border border-white/10 bg-white/[0.025] p-5 transition hover:-translate-y-0.5 hover:border-white/20">
      <div className="flex items-start justify-between gap-4">
        <div className="grid h-11 w-11 shrink-0 place-items-center rounded-xl bg-white/5 text-lg">
          {document.contentType === 'application/pdf' ? 'PDF' : 'IMG'}
        </div>
        <span className={`rounded-full border px-2.5 py-1 text-[10px] font-bold tracking-wider ${statusStyles[document.status]}`}>
          {document.status}
        </span>
      </div>

      <button
        type="button"
        className="mt-5 block w-full text-left"
        onClick={() => onOpen(document.documentId)}
      >
        <span className="block truncate font-semibold text-slate-100 group-hover:text-accent">
          {document.fileName}
        </span>
        <span className="mt-1 block text-xs text-slate-500">
          {formatBytes(document.sizeBytes)} · {formatTimestamp(document.createdAt)}
        </span>
      </button>

      {document.errorMessage && (
        <p className="mt-4 line-clamp-2 rounded-lg bg-rose-400/10 px-3 py-2 text-xs leading-5 text-rose-200">
          {document.errorMessage}
        </p>
      )}

      {document.status === 'COMPLETED' && Object.keys(document.metadata || {}).length > 0 && (
        <div className="mt-4 flex flex-wrap gap-2">
          {Object.entries(document.metadata).slice(0, 3).map(([key, value]) => (
            <span key={key} className="rounded-lg bg-white/5 px-2 py-1 text-[10px] text-slate-400">
              {key}: {value || '—'}
            </span>
          ))}
        </div>
      )}

      <div className="mt-5 flex gap-2 border-t border-white/5 pt-4">
        <button type="button" className="button-secondary flex-1 text-sm" onClick={() => onOpen(document.documentId)}>
          View
        </button>
        <button
          type="button"
          className="rounded-xl border border-rose-400/15 px-3 text-sm font-semibold text-rose-300 hover:bg-rose-400/10 disabled:opacity-50"
          disabled={deleting}
          onClick={() => onDelete(document.documentId)}
          aria-label={`Delete ${document.fileName}`}
        >
          Delete
        </button>
      </div>
    </article>
  )
}
