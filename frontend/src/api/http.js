import axios from 'axios'
import { session } from '../session'

/**
 * Every call goes to the API gateway (default http://localhost:9000/api), never to a service directly.
 * The gateway checks the JWT, then routes /api/<service>/... to the service through Nacos.
 */
export const API_BASE = import.meta.env.VITE_API_BASE || 'http://localhost:9000/api'

/** A failed call: `code` is the business code (e.g. 1004 sold out, 429 busy), `status` the HTTP status. */
export class ApiError extends Error {
  constructor(message, code, status) {
    super(message)
    this.code = code
    this.status = status
  }
}

const DEFAULT_MESSAGES = {
  0: 'Cannot reach the server. Is the API gateway running on port 9000?',
  401: 'Please log in again',
  403: 'You are not allowed to do this',
  404: 'Not found',
  429: 'The store is busy, please try again in a moment',
  500: 'Server error, please try again',
  502: 'A service is not answering, please try again later',
  503: 'Service temporarily unavailable, please try again later',
  504: 'A service took too long to answer, please try again',
}

let onUnauthorized = () => {}

/** Called on HTTP 401 from the gateway (missing, invalid or expired token). Set in main.js. */
export function setUnauthorizedHandler(handler) {
  onUnauthorized = handler
}

const http = axios.create({ baseURL: API_BASE, timeout: 10000 })

http.interceptors.request.use((config) => {
  if (session.token) {
    config.headers.Authorization = `Bearer ${session.token}`
  }
  return config
})

http.interceptors.response.use(
  // Services answer HTTP 200 with {code, message, data}; a code other than 200 is a business error.
  (response) => {
    const body = response.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 200) return body.data
      throw new ApiError(body.message || DEFAULT_MESSAGES[body.code] || 'Request failed', body.code, response.status)
    }
    return body
  },
  // Real HTTP errors: 401 from the gateway's JWT filter, 429 from a Sentinel URL rule, 404 for unrouted
  // paths, 5xx when a service is down. Their body may or may not be our {code, message} shape.
  (error) => {
    if (!error.response) {
      throw new ApiError(DEFAULT_MESSAGES[0], 0, 0)
    }
    const { status, data } = error.response
    if (status === 401) {
      onUnauthorized()
    }
    const ours = data && typeof data === 'object' && 'code' in data && 'message' in data
    const code = ours ? data.code : status
    const message = (ours && data.message) || DEFAULT_MESSAGES[status] || `Request failed (HTTP ${status})`
    throw new ApiError(message, code, status)
  },
)

export default http
