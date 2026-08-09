import { httpDelete, httpGet, httpPatch, httpPost } from './http'

export function getAlertRules() {
  return httpGet('/api/alerts/alert-rules')
}

export function getAlertEvents() {
  return httpGet('/api/alerts/alert-events')
}

export function createRule(rule) {
  return httpPost('/api/alerts/alert-rules', rule)
}

export function toggleRule(id) {
  return httpPatch(`/api/alerts/alert-rules/${id}/toggle`)
}

export function deleteRule(id) {
  return httpDelete(`/api/alerts/alert-rules/${id}`)
}

