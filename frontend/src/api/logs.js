import { httpGet, httpPost } from './http'

export function ingestLog(body) {
  return httpPost('/api/logs', body)
}

export function getLogs(params = {}) {
  const qs = new URLSearchParams(params).toString()
  return httpGet(`/api/logs${qs ? `?${qs}` : ''}`)
}

export function getTimeseries(serviceId, window = 60) {
  const qs = new URLSearchParams({ serviceId, window }).toString()
  return httpGet(`/api/logs/timeseries?${qs}`)
}

