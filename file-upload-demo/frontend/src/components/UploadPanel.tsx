import { useRef, useState } from 'react'
import { uploadMultipart } from '../api/multipart'
import { uploadChunked } from '../api/chunked'
import { uploadPresigned } from '../api/presigned'
import { uploadPresignedMultipart } from '../api/presignedMultipart'
import { errorMessage } from '../api/client'
import type { Progress, UploadMethod, UploadResult } from '../api/types'
import { formatBytes } from '../utils/format'
import { LIMIT_TEXT, checkSize } from '../utils/limits'
import ProgressBar from './ProgressBar'

const METHODS: { id: UploadMethod; label: string; description: string }[] = [
  {
    id: 'MULTIPART',
    label: 'Multipart',
    description:
      'Single multipart/form-data POST to the backend, which streams the file into S3. Simple; limited by server max request size.',
  },
  {
    id: 'CHUNKED',
    label: 'Chunked',
    description:
      'Browser slices the file and PUTs each chunk separately (with retries). Backend stages chunks, then assembles and stores in S3 on completion.',
  },
  {
    id: 'PRESIGNED',
    label: 'Pre-signed URL',
    description:
      'Backend issues a time-limited S3 URL; the browser PUTs the file directly to S3. Bytes never pass through the backend.',
  },
  {
    id: 'PRESIGNED_MULTIPART',
    label: 'Pre-signed multipart',
    description:
      'S3 multipart upload: backend signs one URL per part, the browser PUTs parts directly to S3 (4 in parallel, with retries), then the backend joins them. Bytes never pass through the backend.',
  },
]

const MB = 1024 * 1024
const CHUNK_SIZES = [1 * MB, 5 * MB, 10 * MB]

interface Props {
  onUploaded: () => void
}

export default function UploadPanel({ onUploaded }: Props) {
  const [method, setMethod] = useState<UploadMethod>('MULTIPART')
  const [file, setFile] = useState<File | null>(null)
  const [chunkSize, setChunkSize] = useState(CHUNK_SIZES[0])
  const [progress, setProgress] = useState<Progress | null>(null)
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState<UploadResult | null>(null)
  const [error, setError] = useState<string | null>(null)
  const inputRef = useRef<HTMLInputElement>(null)

  const selected = METHODS.find((m) => m.id === method)!
  const sizeProblem = file ? checkSize(method, file.size) : null

  async function handleUpload() {
    if (!file) return
    setBusy(true)
    setError(null)
    setResult(null)
    setProgress({ loaded: 0, total: file.size })
    try {
      const res =
        method === 'MULTIPART'
          ? await uploadMultipart(file, setProgress)
          : method === 'CHUNKED'
            ? await uploadChunked(file, chunkSize, setProgress)
            : method === 'PRESIGNED'
              ? await uploadPresigned(file, setProgress)
              : await uploadPresignedMultipart(file, setProgress)
      setResult(res)
      onUploaded()
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  const percent = progress && progress.total > 0 ? (progress.loaded / progress.total) * 100 : 0
  const unit = method === 'PRESIGNED_MULTIPART' ? 'parts done' : 'chunk'
  const progressLabel = progress?.chunk ? `${unit} ${progress.chunk.current}/${progress.chunk.total}` : undefined

  return (
    <section className="card">
      <h2>Upload a file</h2>

      <div className="segmented" role="radiogroup" aria-label="Upload method">
        {METHODS.map((m) => (
          <button
            key={m.id}
            type="button"
            role="radio"
            aria-checked={method === m.id}
            className={method === m.id ? 'segment active' : 'segment'}
            disabled={busy}
            onClick={() => setMethod(m.id)}
          >
            {m.label}
          </button>
        ))}
      </div>
      <p className="description">{selected.description}</p>
      <p className="limit">
        <strong>Size limit:</strong> {LIMIT_TEXT[method]}
      </p>

      <div className="row">
        <input
          ref={inputRef}
          type="file"
          disabled={busy}
          onChange={(e) => {
            setFile(e.target.files?.[0] ?? null)
            setResult(null)
            setError(null)
            setProgress(null)
          }}
        />
        {file && <span className="muted">{formatBytes(file.size)}</span>}
      </div>

      {method === 'CHUNKED' && (
        <div className="row">
          <label>
            Chunk size{' '}
            <select value={chunkSize} disabled={busy} onChange={(e) => setChunkSize(Number(e.target.value))}>
              {CHUNK_SIZES.map((s) => (
                <option key={s} value={s}>
                  {formatBytes(s)}
                </option>
              ))}
            </select>
          </label>
          {file && <span className="muted">{Math.max(1, Math.ceil(file.size / chunkSize))} chunk(s)</span>}
        </div>
      )}

      {sizeProblem && <div className={`alert size-check ${sizeProblem.level}`}>{sizeProblem.message}</div>}

      <button
        className="primary"
        type="button"
        disabled={!file || busy || sizeProblem?.level === 'error'}
        onClick={handleUpload}
      >
        {busy ? 'Uploading…' : `Upload via ${selected.label}`}
      </button>

      {progress && <ProgressBar percent={percent} label={progressLabel} />}

      {result && (
        <div className="alert success">
          Uploaded <code>{result.key}</code> ({formatBytes(result.size)})
        </div>
      )}
      {error && <div className="alert error">Upload failed: {error}</div>}
    </section>
  )
}
