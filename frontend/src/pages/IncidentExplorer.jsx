import { useState } from 'react'
import AnomalyList from '../components/AnomalyList'

export default function IncidentExplorer() {
  const [selected, setSelected] = useState(null)

  return (
    <div className="grid2">
      <AnomalyList onSelect={setSelected} />
      <div className="card">
        <div className="pageTitle">Incident Card</div>
        <div className="muted" style={{ fontSize: 13 }}>
          Phase 6 UI expects Phase 4 endpoints like `GET /api/incidents/by-anomaly/{id}`.
          You can add those next to make this page fully live.
        </div>
        <div style={{ marginTop: 12 }} className="muted">
          Selected anomaly: {selected ? (selected.id ?? selected.anomalyId) : 'none'}
        </div>
      </div>
    </div>
  )
}

