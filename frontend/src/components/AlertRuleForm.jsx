import { useState } from 'react'

export default function AlertRuleForm({ onSubmit }) {
  const [thresholdCount, setThresholdCount] = useState(1)
  const [thresholdWindowS, setThresholdWindowS] = useState(300)
  const [severity, setSeverity] = useState('MEDIUM')
  const [notificationChannel, setNotificationChannel] = useState('WEBHOOK')
  const [notificationTarget, setNotificationTarget] = useState('http://localhost:9999/test')
  const [serviceId, setServiceId] = useState('')

  return (
    <div className="card">
      <div className="pageTitle">Create Alert Rule</div>
      <div className="muted" style={{ fontSize: 13, marginBottom: 12 }}>
        Phase 5 rule evaluator uses thresholdCount + min severity.
      </div>

      <div className="grid2">
        <label>
          <div className="muted" style={{ fontSize: 13 }}>Service ID (optional)</div>
          <input value={serviceId} onChange={(e) => setServiceId(e.target.value)} style={{ width: '100%', padding: 8 }} />
        </label>
        <label>
          <div className="muted" style={{ fontSize: 13 }}>Severity</div>
          <select value={severity} onChange={(e) => setSeverity(e.target.value)} style={{ width: '100%', padding: 8 }}>
            <option>LOW</option>
            <option>MEDIUM</option>
            <option>HIGH</option>
            <option>CRITICAL</option>
          </select>
        </label>
        <label>
          <div className="muted" style={{ fontSize: 13 }}>Threshold Count</div>
          <input type="number" value={thresholdCount} onChange={(e) => setThresholdCount(Number(e.target.value))} style={{ width: '100%', padding: 8 }} />
        </label>
        <label>
          <div className="muted" style={{ fontSize: 13 }}>Window (seconds)</div>
          <input type="number" value={thresholdWindowS} onChange={(e) => setThresholdWindowS(Number(e.target.value))} style={{ width: '100%', padding: 8 }} />
        </label>
        <label>
          <div className="muted" style={{ fontSize: 13 }}>Channel</div>
          <select value={notificationChannel} onChange={(e) => setNotificationChannel(e.target.value)} style={{ width: '100%', padding: 8 }}>
            <option>WEBHOOK</option>
            <option>EMAIL</option>
            <option>SLACK</option>
          </select>
        </label>
        <label>
          <div className="muted" style={{ fontSize: 13 }}>Target (URL or email)</div>
          <input value={notificationTarget} onChange={(e) => setNotificationTarget(e.target.value)} style={{ width: '100%', padding: 8 }} />
        </label>
      </div>

      <div style={{ marginTop: 12 }}>
        <button
          className="btn btnPrimary"
          onClick={() => onSubmit?.({
            serviceId: serviceId.trim() ? serviceId.trim() : null,
            thresholdCount,
            thresholdWindowS,
            severity,
            notificationChannel,
            notificationTarget,
            active: true,
          })}
        >
          Create rule
        </button>
      </div>
    </div>
  )
}

