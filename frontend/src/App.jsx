import { NavLink, Route, Routes } from 'react-router-dom'

import Dashboard from './pages/Dashboard'
import IncidentExplorer from './pages/IncidentExplorer'
import AlertConfig from './pages/AlertConfig'

function App() {
  return (
    <div className="appShell">
      <aside className="sidebar">
        <div className="brand">LogMind</div>
        <nav className="nav">
          <NavLink to="/" end>Dashboard</NavLink>
          <NavLink to="/incidents">Incident Explorer</NavLink>
          <NavLink to="/alerts">Alert Config</NavLink>
        </nav>
        <div className="muted" style={{ fontSize: 12, marginTop: 16 }}>
          API base: <code>/api</code> via gateway :3000
        </div>
      </aside>
      <main className="main">
        <Routes>
          <Route path="/" element={<Dashboard />} />
          <Route path="/incidents" element={<IncidentExplorer />} />
          <Route path="/alerts" element={<AlertConfig />} />
        </Routes>
      </main>
    </div>
  )
}

export default App
