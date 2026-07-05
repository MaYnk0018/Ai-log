import { useEffect, useState } from 'react'
import { getAnomalies } from '../api/anomalies'

export default function AnomalyList({ onSelect }) {
  const [rows, setRows] = useState([])
  const [error, setError] = useState(null)

  useEffect(() => {
    getAnomalies({ page: 0, size: 20 })
      .then((data) => {
        // your backend may return Page or a raw array; handle both
        const items = Array.isArray(data) ? data : (data.content ?? [])
        setRows(items)
      })
      .catch((e) => setError(String(e.message ?? e)))
  }, [])

  return (
    <div className="card">
      <div className="pageTitle">Recent Anomalies</div>
      {error ? <div className="muted">Failed to load anomalies: {error}</div> : null}
      <table className="table" style={{ marginTop: 8 }}>
        <thead>
          <tr>
            <th>Detected</th>
            <th>Service</th>
            <th>Severity</th>
            <th>Z</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((a) => (
            <tr key={a.id ?? a.anomalyId} style={{ cursor: 'pointer' }} onClick={() => onSelect?.(a)}>
              <td className="muted">{String(a.detectedAt ?? '')}</td>
              <td>{a.serviceId}</td>
              <td><span className="pill">{a.severity}</span></td>
              <td className="muted">{(a.zScore ?? '').toString()}</td>
            </tr>
          ))}
          {rows.length === 0 ? (
            <tr>
              <td colSpan={4} className="muted">No anomalies yet.</td>
            </tr>
          ) : null}
        </tbody>
      </table>
    </div>
  )
}

