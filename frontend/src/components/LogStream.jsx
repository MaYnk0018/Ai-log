import { useEffect, useRef, useState } from 'react'

export default function LogStream() {
  const [logs, setLogs] = useState([])
  const bottomRef = useRef(null)
  const [autoScroll, setAutoScroll] = useState(true)

  useEffect(() => {
    const es = new EventSource('/api/stream/logs')
    es.addEventListener('log', (e) => {
      const log = JSON.parse(e.data)
      setLogs((prev) => [...prev.slice(-199), log])
    })
    es.onerror = () => es.close()
    return () => es.close()
  }, [])

  useEffect(() => {
    if (autoScroll) bottomRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [logs, autoScroll])

  const color = (lvl) => {
    switch (lvl) {
      case 'DEBUG':
        return '#94a3b8'
      case 'INFO':
        return '#60a5fa'
      case 'WARN':
        return '#fbbf24'
      case 'ERROR':
        return '#f87171'
      case 'FATAL':
        return '#ef4444'
      default:
        return '#cbd5e1'
    }
  }

  return (
    <div className="card">
      <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12, alignItems: 'center' }}>
        <div>
          <div className="pageTitle" style={{ marginBottom: 4 }}>Live Log Stream</div>
          <div className="muted" style={{ fontSize: 13 }}>SSE from gateway (`/api/stream/logs`)</div>
        </div>
        <label className="muted" style={{ fontSize: 13 }}>
          <input type="checkbox" checked={autoScroll} onChange={(e) => setAutoScroll(e.target.checked)} />
          {' '}Auto-scroll
        </label>
      </div>
      <div className="logBox" style={{ marginTop: 12 }}>
        {logs.map((l, i) => (
          <div key={i} style={{ marginBottom: 4 }}>
            <span style={{ color: '#64748b' }}>{String(l.timestamp ?? '')}</span>{' '}
            <span style={{ color: color(l.level) }}>[{l.level}]</span>{' '}
            <span style={{ color: '#e2e8f0' }}>{l.message}</span>
          </div>
        ))}
        <div ref={bottomRef} />
      </div>
    </div>
  )
}

