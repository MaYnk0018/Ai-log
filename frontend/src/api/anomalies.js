import { httpGet } from './http'

export function getAnomalies(params = {}) {
  const qs = new URLSearchParams(params).toString()
  return httpGet(`/api/anomalies${qs ? `?${qs}` : ''}`)
}

