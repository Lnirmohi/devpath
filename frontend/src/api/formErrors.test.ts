import { describe, expect, it, vi } from 'vitest'
import { applyProblem } from './formErrors'

const base = { title: 'Bad Request', status: 400, code: 'VALIDATION', requestId: 'r-1' }
type F = { email: string; password: string }

describe('applyProblem', () => {
  it('puts violations on their fields and returns no banner', () => {
    const setError = vi.fn()
    const banner = applyProblem<F>(
      { ...base, errors: [{ field: 'email', message: 'Enter a valid email.' }] },
      setError,
      ['email', 'password'],
    )
    expect(setError).toHaveBeenCalledWith('email', {
      type: 'server',
      message: 'Enter a valid email.',
    })
    expect(banner).toBeNull()
  })

  it('returns a banner for violations on unknown fields', () => {
    const banner = applyProblem<F>(
      { ...base, errors: [{ field: 'other', message: 'x' }] },
      vi.fn(),
      ['email', 'password'],
    )
    expect(banner).toContain('reference r-1')
  })

  it('returns the generic message for non-problem failures', () => {
    expect(applyProblem<F>(new TypeError('Failed to fetch'), vi.fn(), ['email'])).toBe(
      'Something went wrong. Please try again.',
    )
  })
})
