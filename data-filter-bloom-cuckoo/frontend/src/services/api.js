import axios from 'axios'

const configuredBaseUrl = import.meta.env.VITE_API_BASE_URL?.replace(/\/$/, '')
const apiBaseUrl = configuredBaseUrl
  ? `${configuredBaseUrl.replace(/\/api$/, '')}/api`
  : '/api'

export const api = axios.create({
  baseURL: apiBaseUrl,
  timeout: 10000,
  headers: { 'Content-Type': 'application/json' },
})

export function errorMessage(error) {
  return error.response?.data?.message
    || error.response?.data?.detail
    || error.response?.data?.error
    || error.response?.data?.title
    || error.message
    || 'The request failed. Please try again.'
}
