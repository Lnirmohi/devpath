import { z } from 'zod'

// Limits match the server (RegistrationService, RegisterRequest). The server stays the authority.
export const PASSWORD_MIN = 12
export const PASSWORD_MAX = 128
export const EMAIL_MAX = 1000

export const signUpSchema = z.object({
  email: z
    .string()
    .trim()
    .min(1, 'Enter your email address.')
    .max(EMAIL_MAX, 'That email address is too long.')
    .refine((v) => /^[^\s@]+@[^\s@]+$/.test(v), 'Enter a valid email address.'),
  password: z
    .string()
    .min(PASSWORD_MIN, `Use at least ${PASSWORD_MIN} characters.`)
    .max(PASSWORD_MAX, `Use at most ${PASSWORD_MAX} characters.`),
})

export type SignUpValues = z.infer<typeof signUpSchema>
