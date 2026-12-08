import { NavLink, Navigate, Route, Routes } from 'react-router-dom'
import UploaderPage from './pages/UploaderPage'
import ConsumerPage from './pages/ConsumerPage'
import './App.css'

function App() {
  return (
    <div className="app-shell">
      <nav className="nav-bar">
        <div className="brand">AWS CDN Demo</div>
        <div className="nav-links">
          <NavLink to="/uploader">Uploader</NavLink>
          <NavLink to="/consumer">Consumer</NavLink>
        </div>
      </nav>

      <Routes>
        <Route path="/" element={<Navigate to="/uploader" replace />} />
        <Route path="/uploader" element={<UploaderPage />} />
        <Route path="/consumer" element={<ConsumerPage />} />
        <Route path="*" element={<Navigate to="/uploader" replace />} />
      </Routes>
    </div>
  )
}

export default App
