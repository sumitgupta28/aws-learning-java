import { useRef, useState } from 'react'
import { formatBytes, validateFile } from '../utils/documents'

export default function UploadDropzone({ busy, progress, onUpload }) {
  const inputRef = useRef(null)
  const [dragging, setDragging] = useState(false)
  const [selectedFile, setSelectedFile] = useState(null)
  const [validationError, setValidationError] = useState('')

  const selectFile = (file) => {
    const message = validateFile(file)
    setValidationError(message)
    setSelectedFile(message ? null : file)
  }

  const submit = () => {
    if (!selectedFile || busy) return
    onUpload(selectedFile)
  }

  return (
    <section className="panel p-6 sm:p-8">
      <div className="mb-6">
        <p className="eyebrow">Direct-to-S3 upload</p>
        <h2 className="mt-2 font-['Space_Grotesk'] text-2xl font-semibold text-white">Add a document</h2>
        <p className="mt-2 text-sm leading-6 text-slate-400">
          Files go directly from your browser to the ingest bucket. The API only manages metadata and status.
        </p>
      </div>

      <div
        className={`rounded-2xl border border-dashed px-6 py-10 text-center transition ${
          dragging ? 'border-accent bg-accent/10' : 'border-white/15 bg-slate-950/35'
        }`}
        onDragEnter={(event) => {
          event.preventDefault()
          setDragging(true)
        }}
        onDragOver={(event) => event.preventDefault()}
        onDragLeave={(event) => {
          event.preventDefault()
          setDragging(false)
        }}
        onDrop={(event) => {
          event.preventDefault()
          setDragging(false)
          selectFile(event.dataTransfer.files[0])
        }}
      >
        <div className="mx-auto grid h-14 w-14 place-items-center rounded-2xl bg-accent/10 text-2xl text-accent">
          ↥
        </div>
        <p className="mt-4 font-semibold text-slate-100">Drop a PNG, JPEG, or PDF here</p>
        <p className="mt-1 text-sm text-slate-500">Maximum file size: 25 MB</p>
        <button
          type="button"
          className="button-secondary mt-5"
          disabled={busy}
          onClick={() => inputRef.current?.click()}
        >
          Browse files
        </button>
        <input
          ref={inputRef}
          className="sr-only"
          type="file"
          accept=".png,.jpg,.jpeg,.pdf,image/png,image/jpeg,application/pdf"
          aria-label="Choose document"
          onChange={(event) => selectFile(event.target.files[0])}
        />
      </div>

      {(selectedFile || validationError) && (
        <div className={`mt-4 rounded-xl px-4 py-3 text-sm ${
          validationError
            ? 'border border-rose-400/20 bg-rose-400/10 text-rose-200'
            : 'border border-white/10 bg-white/5 text-slate-300'
        }`}>
          {validationError || (
            <div className="flex items-center justify-between gap-3">
              <span className="min-w-0 truncate font-medium">{selectedFile.name}</span>
              <span className="shrink-0 text-slate-500">{formatBytes(selectedFile.size)}</span>
            </div>
          )}
        </div>
      )}

      {busy && (
        <div className="mt-4" role="progressbar" aria-valuemin="0" aria-valuemax="100" aria-valuenow={progress}>
          <div className="mb-2 flex justify-between text-xs font-semibold text-slate-400">
            <span>Uploading securely</span>
            <span>{progress}%</span>
          </div>
          <div className="h-2 overflow-hidden rounded-full bg-white/5">
            <div className="h-full rounded-full bg-accent transition-all" style={{ width: `${progress}%` }} />
          </div>
        </div>
      )}

      <button
        type="button"
        className="button-primary mt-5 w-full"
        disabled={!selectedFile || busy}
        onClick={submit}
      >
        {busy ? 'Uploading…' : 'Upload for processing'}
        {!busy && <span aria-hidden="true">→</span>}
      </button>
    </section>
  )
}
