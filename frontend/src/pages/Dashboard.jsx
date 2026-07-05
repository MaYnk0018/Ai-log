import { useState } from 'react'
import LogStream from '../components/LogStream'
import AnomalyList from '../components/AnomalyList'

export default function Dashboard() {
  const [selected, setSelected] = useState(null)

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <LogStream />
      <AnomalyList onSelect={setSelected} />
      {selected ? (
        <div className="card">
          <div className="pageTitle">Selected Anomaly</div>
          <div className="muted" style={{ fontSize: 13 }}>
            anomalyId: {selected.id ?? selected.anomalyId}
          </div>
        </div>
      ) : null}
    </div>
  )
}

