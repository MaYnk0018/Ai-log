import { httpGet, httpPost } from './http'

export function getIncidentByAnomalyId(anomalyId) {
  return httpGet(`/api/incidents/by-anomaly/${anomalyId}`)
}

export function submitFeedback(incidentId, rating, notes) {
  return httpPost(`/api/incidents/${incidentId}/feedback`, { rating, notes })
}

