import { useState, type FormEvent } from 'react'

const API = 'http://localhost:8080'
interface PresignedResponse { uploadUrl: string; key: string }
interface ImageRecord { id: string; title: string; key: string; cdnUrl: string }

export default function UploaderPage() {
  const [title, setTitle] = useState('')
  const [file, setFile] = useState<File>()
  const [status, setStatus] = useState<'idle' | 'uploading' | 'success' | 'error'>('idle')
  const [message, setMessage] = useState('')
  const [cdnUrl, setCdnUrl] = useState('')

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (!title.trim() || !file) {
      setStatus('error')
      setMessage('Enter a title and select an image.')
      return
    }

    setStatus('uploading')
    setMessage('Requesting presigned upload URL…')
    try {
      const presignedResponse = await fetch(`${API}/api/presigned-upload`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ filename: file.name, contentType: file.type || 'application/octet-stream' }),
      })
      if (!presignedResponse.ok) throw new Error('Could not create presigned URL')
      const presigned = await presignedResponse.json() as PresignedResponse

      setMessage('Uploading image directly to S3…')
      const uploadResponse = await fetch(presigned.uploadUrl, {
        method: 'PUT',
        headers: {
          'Content-Type': file.type || 'application/octet-stream',
          'Cache-Control': 'public, max-age=31536000, immutable',
        },
        body: file,
      })
      if (!uploadResponse.ok) throw new Error(`S3 upload failed (${uploadResponse.status})`)

      setMessage('Registering uploaded image…')
      const registerResponse = await fetch(`${API}/api/images`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ key: presigned.key, title: title.trim() }),
      })
      if (!registerResponse.ok) throw new Error('Could not register image')
      const image = await registerResponse.json() as ImageRecord

      setCdnUrl(image.cdnUrl)
      setStatus('success')
      setMessage('Upload complete. Open the Consumer route to view the image.')
    } catch (error) {
      setStatus('error')
      const detail = error instanceof Error ? error.message : 'Upload failed'
      setMessage(`Upload failed during: ${message}. ${detail}`)
    }
  }

  return (
    <main className="page uploader-page">
      <section className="card uploader-card">
        <p className="eyebrow">S3 PRESIGNED UPLOAD</p>
        <h1>Upload media</h1>
        <p className="intro">Send an image directly to S3, then register it for CDN delivery.</p>
        <form onSubmit={submit}>
          <label>Image title
            <input value={title} onChange={(event) => setTitle(event.target.value)} placeholder="Summer campaign" />
          </label>
          <label>Image file
            <input type="file" accept="image/*" onChange={(event) => setFile(event.target.files?.[0])} />
          </label>
          {file && <div className="preview"><img src={URL.createObjectURL(file)} alt="Selected preview" /></div>}
          <button type="submit" disabled={status === 'uploading'}>{status === 'uploading' ? 'Uploading…' : 'Upload image'}</button>
        </form>
        {message && <div className={`status ${status}`}><span>{status === 'success' ? '✓' : status === 'error' ? '!' : '↗'}</span>{message}</div>}
        {cdnUrl && <div className="result"><span>CDN URL</span><a href={cdnUrl} target="_blank" rel="noreferrer">{cdnUrl}</a></div>}
      </section>
    </main>
  )
}
