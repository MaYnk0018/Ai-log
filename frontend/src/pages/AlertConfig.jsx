import { useEffect, useState } from 'react'
import { createRule, deleteRule, getAlertRules, toggleRule } from '../api/alerts'
import AlertRuleForm from '../components/AlertRuleForm'

export default function AlertConfig() {
  const [rules, setRules] = useState([])
  const [error, setError] = useState(null)

  const refresh = () =>
    getAlertRules()
      .then(setRules)
      .catch((e) => setError(String(e.message ?? e)))

  useEffect(() => {
    refresh()
  }, [])

  return (
    <div style={{ display: 'grid', gap: 16 }}>
      <AlertRuleForm
        onSubmit={(rule) =>
          createRule(rule)
            .then(() => refresh())
            .catch((e) => setError(String(e.message ?? e)))
        }
      />

      <div className="card">
        <div className="pageTitle">Alert Rules</div>
        {error ? <div className="muted">Error: {error}</div> : null}
        <table className="table" style={{ marginTop: 8 }}>
          <thead>
            <tr>
              <th>ID</th>
              <th>Service</th>
              <th>Min severity</th>
              <th>Count</th>
              <th>Channel</th>
              <th>Target</th>
              <th>Active</th>
              <th />
            </tr>
          </thead>
          <tbody>
            {rules.map((r) => (
              <tr key={r.id}>
                <td className="muted">{r.id.slice(0, 8)}…</td>
                <td className="muted">{r.serviceId ?? 'ALL'}</td>
                <td><span className="pill">{r.severity}</span></td>
                <td className="muted">{r.thresholdCount}</td>
                <td className="muted">{r.notificationChannel}</td>
                <td className="muted" style={{ maxWidth: 260, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>{r.notificationTarget}</td>
                <td className="muted">{String(r.active)}</td>
                <td style={{ display: 'flex', gap: 8 }}>
                  <button className="btn" onClick={() => toggleRule(r.id).then(refresh)}>Toggle</button>
                  <button className="btn" onClick={() => deleteRule(r.id).then(refresh)}>Delete</button>
                </td>
              </tr>
            ))}
            {rules.length === 0 ? (
              <tr>
                <td colSpan={8} className="muted">No rules yet.</td>
              </tr>
            ) : null}
          </tbody>
        </table>
      </div>
    </div>
  )
}

