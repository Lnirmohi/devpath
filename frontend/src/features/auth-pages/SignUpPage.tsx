import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { Eye, EyeOff } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { useForm } from 'react-hook-form'
import { api } from '@/api/client'
import { applyProblem } from '@/api/formErrors'
import { isProblem } from '@/api/problem'
import { ErrorMessage } from '@/components/Status'
import { FormField } from '@/components/FormField'
import { Button } from '@/components/ui/button'
import { PASSWORD_MIN, signUpSchema, type SignUpValues } from './signUpSchema'

const FIELDS = ['email', 'password'] as const
const BUSY = 'The service is busy. Please try again in a moment.'

async function register(body: SignUpValues) {
  const { error, response } = await api.POST('/api/auth/register', { body })
  // The contract documents only the success response. Failures are Problems (ADR-0005), but a
  // gateway error can have an empty body, so success is decided by the status, not by `error`.
  if (!response.ok) throw isProblem(error) ? error : { status: response.status }
}

const statusOf = (error: unknown) =>
  typeof error === 'object' && error !== null && 'status' in error ? error.status : undefined

export function SignUpPage() {
  const [showPassword, setShowPassword] = useState(false)
  const [banner, setBanner] = useState<string | null>(null)
  const doneHeading = useRef<HTMLHeadingElement>(null)
  const {
    register: field,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm<SignUpValues>({ resolver: zodResolver(signUpSchema), mode: 'onSubmit' })

  const mutation = useMutation({
    mutationFn: register,
    onError: (error) => {
      setBanner(statusOf(error) === 503 ? BUSY : applyProblem(error, setError, FIELDS))
    },
  })

  useEffect(() => {
    if (mutation.isSuccess) doneHeading.current?.focus()
  }, [mutation.isSuccess])

  if (mutation.isSuccess) {
    return (
      <>
        <h1 ref={doneHeading} tabIndex={-1} className="text-2xl font-semibold">
          Check your email
        </h1>
        <p className="text-muted-foreground mt-2">
          If this address can be registered, we have sent a link to confirm it. Nothing arrived?
          Check spam, or wait 5 minutes and sign up again with the same details.
        </p>
      </>
    )
  }

  const onSubmit = handleSubmit((values) => {
    if (mutation.isPending) return
    setBanner(null)
    mutation.mutate(values)
  })

  return (
    <>
      <h1 className="text-2xl font-semibold">Create your account</h1>
      <form onSubmit={onSubmit} noValidate className="mt-6 max-w-sm space-y-4">
        <FormField
          label="Email"
          type="email"
          autoComplete="email"
          error={errors.email?.message}
          {...field('email')}
        />
        <FormField
          label="Password"
          type={showPassword ? 'text' : 'password'}
          autoComplete="new-password"
          hint={`At least ${PASSWORD_MIN} characters.`}
          error={errors.password?.message}
          action={
            <Button
              variant="outline"
              className="px-2"
              aria-label="Show password"
              aria-pressed={showPassword}
              onClick={() => setShowPassword((s) => !s)}
            >
              {showPassword ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
            </Button>
          }
          {...field('password')}
        />
        {banner && <ErrorMessage message={banner} />}
        <Button type="submit" disabled={mutation.isPending}>
          {mutation.isPending ? 'Creating account…' : 'Create account'}
        </Button>
      </form>
    </>
  )
}
