import { httpGet, httpPost } from './http'

// Your ai-analysis-service currently doesn't expose these endpoints yet.
// This function is here so Phase 6 UI is ready once endpoints exist.
export function getIncidentByAnomalyId(anomalyId) {
  return httpGet(`/api/incidents/incidents/by-anomaly/${anomalyId}`)
}

export function submitFeedback(incidentId, rating, notes) {
  return httpPost(`/api/incidents/incidents/${incidentId}/feedback`, { rating, notes })
}

