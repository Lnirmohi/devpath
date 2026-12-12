import createClient, { type Middleware } from 'openapi-fetch'
import { useAuthStore } from '@/auth/authStore'
import type { paths } from './schema'

// Cookie endpoints need this header and an allowed Origin (ADR-0018).
const COOKIE_ENDPOINTS = ['/api/auth/login', '/api/auth/refresh', '/api/auth/logout']

export const authMiddleware: Middleware = {
  onRequest({ request, schemaPath }) {
    if (COOKIE_ENDPOINTS.includes(schemaPath)) {
      request.headers.set('X-DevPath-CSRF', '1')
    }
    const token = useAuthStore.getState().accessToken
    if (token && !request.headers.has('Authorization')) {
      request.headers.set('Authorization', `Bearer ${token}`)
    }
    return request
  },
}

export const api = createClient<paths>({
  baseUrl: globalThis.location.origin,
  // Looked up per call so tests can intercept fetch after this module loads.
  fetch: (request) => globalThis.fetch(request),
})
api.use(authMiddleware)
