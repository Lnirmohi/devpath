import type { components } from './schema'

export type Problem = components['schemas']['Problem']

const FALLBACK = 'Something went wrong. Please try again.'

export function isProblem(value: unknown): value is Problem {
  if (typeof value !== 'object' || value === null) return false
  const candidate = value as Record<string, unknown>
  return (
    typeof candidate.title === 'string' &&
    typeof candidate.status === 'number' &&
    typeof candidate.code === 'string' &&
    typeof candidate.requestId === 'string'
  )
}

/** Turns any failure into text that is safe to show, with the request ID for support. */
export function toUserMessage(error: unknown): string {
  if (!isProblem(error)) return FALLBACK
  return `${error.detail || error.title} (reference ${error.requestId})`
}
