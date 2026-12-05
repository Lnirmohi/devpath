import { describe, expect, it } from 'vitest'
import { toUserMessage } from './problem'

const problem = { title: 'Bad Request', status: 400, code: 'BAD_REQUEST', requestId: 'abc-12345' }

describe('toUserMessage', () => {
  it('prefers the detail and includes the reference', () => {
    expect(toUserMessage({ ...problem, detail: 'Some fields are invalid.' })).toBe(
      'Some fields are invalid. (reference abc-12345)',
    )
  })

  it('falls back to the title', () => {
    expect(toUserMessage(problem)).toBe('Bad Request (reference abc-12345)')
  })

  it.each([undefined, null, '', 'oops', 42, [], {}, new TypeError('Failed to fetch')])(
    'hides unrecognised failures: %s',
    (value) => {
      expect(toUserMessage(value)).toBe('Something went wrong. Please try again.')
    },
  )
})
