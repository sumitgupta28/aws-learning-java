import { useEffect, useState } from 'react'
import { listFiles } from '../api/files'
import { errorMessage } from '../api/client'
import type { StoredFile } from '../api/types'
import { formatBytes } from '../utils/format'

interface Props {
  refreshKey: number
}

export default function FileList({ refreshKey }: Props) {
  const [files, setFiles] = useState<StoredFile[]>([])
  const [error, setError] = useState<string | null>(null)
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let cancelled = false
    listFiles()
      .then((f) => {
        if (!cancelled) {
          setFiles(f)
          setError(null)
        }
      })
      .catch((err) => !cancelled && setError(errorMessage(err)))
    return () => {
      cancelled = true
    }
  }, [refreshKey, reload])

  return (
    <section className="card">
      <div className="card-header">
        <h2>Files in bucket</h2>
        <button type="button" onClick={() => setReload((r) => r + 1)}>
          Refresh
        </button>
      </div>
      {error && <div className="alert error">{error}</div>}
      {files.length === 0 && !error ? (
        <p className="muted">No files yet.</p>
      ) : (
        <table>
          <thead>
            <tr>
              <th>Method</th>
              <th>Key</th>
              <th>Size</th>
              <th>Uploaded</th>
            </tr>
          </thead>
          <tbody>
            {files.map((f) => (
              <tr key={f.key}>
                <td>
                  <span className="badge">{f.key.split('/')[0]}</span>
                </td>
                <td>
                  <code>{f.key}</code>
                </td>
                <td>{formatBytes(f.size)}</td>
                <td>{new Date(f.lastModified).toLocaleString()}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}
