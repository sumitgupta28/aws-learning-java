import { useCallback, useEffect, useState } from 'react'

const API = 'http://localhost:8080/api/images'
interface ImageRecord { id: string; title: string; key: string; cdnUrl: string }

export default function ConsumerPage() {
  const [images, setImages] = useState<ImageRecord[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const loadImages = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const response = await fetch(API)
      if (!response.ok) throw new Error(`Could not load images (${response.status})`)
      setImages(await response.json() as ImageRecord[])
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'Could not load images')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => { void loadImages() }, [loadImages])

  return (
    <main className="gallery-page">
      <header className="gallery-header">
        <div><p className="eyebrow">CONSUMER APPLICATION</p><h1>Media gallery</h1></div>
        <button onClick={() => void loadImages()} disabled={loading}>{loading ? 'Refreshing…' : 'Refresh'}</button>
      </header>
      {error && <div className="error">{error}</div>}
      {!loading && images.length === 0 && <div className="empty">No registered images yet. Upload one from the Uploader route.</div>}
      <section className="gallery">
        {images.map((image) => (
          <article className="gallery-card" key={image.id}>
            <div className="image-wrap">
              <img
                src={image.cdnUrl}
                alt={image.title}
                onError={(event) => {
                  event.currentTarget.style.display = 'none'
                  event.currentTarget.parentElement?.setAttribute('data-error', 'Image unavailable')
                }}
              />
              <span className="image-error">Image unavailable</span>
            </div>
            <div className="card-copy">
              <h2>{image.title}</h2><span>CDN URL</span>
              <a href={image.cdnUrl} target="_blank" rel="noreferrer">{image.cdnUrl}</a>
              <code>{image.key}</code>
            </div>
          </article>
        ))}
      </section>
    </main>
  )
}
