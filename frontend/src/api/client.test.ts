import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { useAuthStore } from '@/auth/authStore'
import { server } from '@/mocks/server'
import { api } from './client'

const seen: Headers[] = []
const capture = (path: string) =>
  http.all(`http://localhost:3000${path}`, ({ request }) => {
    seen.push(request.headers)
    return HttpResponse.json({}, { status: 200 })
  })

describe('api client middleware', () => {
  it('sends the CSRF header on cookie endpoints only', async () => {
    seen.length = 0
    server.use(capture('/api/auth/login'), capture('/api/auth/me'))
    await api.POST('/api/auth/login', { body: { email: 'a@b.co', password: 'x' } })
    await api.GET('/api/auth/me')
    expect(seen[0]!.get('X-DevPath-CSRF')).toBe('1')
    expect(seen[1]!.get('X-DevPath-CSRF')).toBeNull()
  })

  it('sends the bearer token only when signed in', async () => {
    seen.length = 0
    server.use(capture('/api/auth/me'))
    await api.GET('/api/auth/me')
    useAuthStore.getState().setAccessToken('t0k3n')
    await api.GET('/api/auth/me')
    expect(seen[0]!.get('Authorization')).toBeNull()
    expect(seen[1]!.get('Authorization')).toBe('Bearer t0k3n')
  })
})
