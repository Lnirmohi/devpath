import { describe, expect, it } from 'vitest'
import { signUpSchema } from './signUpSchema'

const ok = { email: 'a@b.co', password: 'x'.repeat(12) }
const valid = (v: Partial<typeof ok>) => signUpSchema.safeParse({ ...ok, ...v }).success

describe('signUpSchema', () => {
  it.each([
    [11, false],
    [12, true],
    [128, true],
    [129, false],
  ])('password of %i characters is valid: %s', (n, expected) => {
    expect(valid({ password: 'x'.repeat(n) })).toBe(expected)
  })

  it.each([
    ['', false],
    ['   ', false],
    ['no-at-sign', false],
    ['two words@x.co', false],
    ['a@b.co', true],
    ['  a@b.co  ', true],
    [`${'a'.repeat(1000)}@b.co`, false],
  ])('email %j is valid: %s', (email, expected) => {
    expect(valid({ email })).toBe(expected)
  })

  it('trims the email', () => {
    expect(signUpSchema.parse({ ...ok, email: '  a@b.co ' }).email).toBe('a@b.co')
  })
})
