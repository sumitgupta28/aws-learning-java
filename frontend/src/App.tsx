import { useState } from 'react'
import UploadPanel from './components/UploadPanel'
import FileList from './components/FileList'

export default function App() {
  // Bumped after each successful upload so the file list reloads.
  const [refreshKey, setRefreshKey] = useState(0)

  return (
    <div className="app">
      <header className="app-header">
        <h1>File Upload Demo</h1>
        <nav className="tabs">
          <button className="tab active" type="button">Upload</button>
        </nav>
      </header>
      <main>
        <UploadPanel onUploaded={() => setRefreshKey((k) => k + 1)} />
        <FileList refreshKey={refreshKey} />
      </main>
    </div>
  )
}
