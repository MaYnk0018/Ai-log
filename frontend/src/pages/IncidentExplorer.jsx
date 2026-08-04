import { useEffect, useState } from 'react'
import AnomalyList from '../components/AnomalyList'
import { getIncidentByAnomalyId } from '../api/incidents'

export default function IncidentExplorer() {
  const [selected, setSelected] = useState(null)
  const [incident, setIncident] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    const anomalyId = selected?.id ?? selected?.anomalyId
    if (!anomalyId) {
      setIncident(null)
      setError(null)
      return
    }

    getIncidentByAnomalyId(anomalyId)
      .then((data) => {
        setIncident(data)
        setError(null)
      })
      .catch((e) => {
        setIncident(null)
        setError(String(e.message ?? e))
      })
  }, [selected])

  return (
    <div className="grid2">
      <AnomalyList onSelect={setSelected} />
      <div className="card">
        <div className="pageTitle">Incident Card</div>
        {error ? <div className="muted" style={{ color: '#ffb4b4' }}>{error}</div> : null}
        <div style={{ marginTop: 12 }} className="muted">
          Selected anomaly: {selected ? (selected.id ?? selected.anomalyId) : 'none'}
        </div>

        {incident ? (
          <div style={{ display: 'grid', gap: 10, marginTop: 16 }}>
            <div><strong>Incident ID:</strong> {incident.id}</div>
            <div><strong>Hypothesis:</strong> {incident.hypothesis}</div>
            <div><strong>Confidence:</strong> {incident.confidence}</div>
            <div><strong>Affected components:</strong> {incident.affectedComponents?.join(', ') || '—'}</div>
            <div><strong>Suggested actions:</strong> {incident.suggestedActions?.join(', ') || '—'}</div>
            <div><strong>Similar incidents:</strong> {incident.similarIncidentIds?.join(', ') || '—'}</div>
          </div>
        ) : (
          <div className="muted" style={{ marginTop: 16 }}>
            Select an anomaly to load the correlated incident analysis.
          </div>
        )}
      </div>
    </div>
  )
}

