import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { describe, expect, it } from 'vitest'
import { server } from '@/mocks/server'
import { SignUpPage } from './SignUpPage'

const URL = 'http://localhost:3000/api/auth/register'
const problem = (status: number, extra = {}) =>
  HttpResponse.json(
    { title: 'Bad Request', status, code: 'VALIDATION', requestId: 'req-9', ...extra },
    { status, headers: { 'Content-Type': 'application/problem+json' } },
  )

function setup() {
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { mutations: { retry: false } } })}
    >
      <SignUpPage />
    </QueryClientProvider>,
  )
  return userEvent.setup()
}

async function fill(user: ReturnType<typeof userEvent.setup>, email: string, password: string) {
  if (email) await user.type(screen.getByLabelText('Email'), email)
  if (password) await user.type(screen.getByLabelText('Password'), password)
  await user.click(screen.getByRole('button', { name: 'Create account' }))
}

describe('SignUpPage', () => {
  it('shows field errors without calling the server when the form is empty', async () => {
    let calls = 0
    server.use(http.post(URL, () => (calls++, new HttpResponse(null, { status: 202 }))))
    const user = setup()
    await fill(user, '', '')
    expect(await screen.findByText('Enter your email address.')).toBeInTheDocument()
    expect(screen.getByText('Use at least 12 characters.')).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true')
    expect(calls).toBe(0)
  })

  it('shows the same "Check your email" screen on success and moves focus to it', async () => {
    server.use(http.post(URL, () => new HttpResponse(null, { status: 202 })))
    const user = setup()
    await fill(user, 'a@b.co', 'correct horse battery')
    const heading = await screen.findByRole('heading', { name: 'Check your email' })
    await waitFor(() => expect(heading).toHaveFocus())
  })

  it('sends the trimmed email once even when the button is clicked twice', async () => {
    const bodies: unknown[] = []
    server.use(
      http.post(URL, async ({ request }) => {
        bodies.push(await request.json())
        return new HttpResponse(null, { status: 202 })
      }),
    )
    const user = setup()
    await user.type(screen.getByLabelText('Email'), ' a@b.co ')
    await user.type(screen.getByLabelText('Password'), 'correct horse battery')
    const button = screen.getByRole('button', { name: 'Create account' })
    await user.dblClick(button)
    await screen.findByRole('heading', { name: 'Check your email' })
    expect(bodies).toEqual([{ email: 'a@b.co', password: 'correct horse battery' }])
  })

  it('puts a server password error on the password field', async () => {
    server.use(
      http.post(URL, () =>
        problem(400, {
          errors: [
            {
              field: 'password',
              message: 'This password has appeared in a data breach. Choose a different one.',
            },
          ],
        }),
      ),
    )
    const user = setup()
    await fill(user, 'a@b.co', 'password1234')
    expect(await screen.findByText(/appeared in a data breach/)).toBeInTheDocument()
    expect(screen.getByLabelText('Password')).toHaveAttribute('aria-invalid', 'true')
  })

  it('shows a busy message for 503', async () => {
    server.use(http.post(URL, () => problem(503, { code: 'SERVICE_BUSY' })))
    const user = setup()
    await fill(user, 'a@b.co', 'correct horse battery')
    expect(await screen.findByRole('alert')).toHaveTextContent('The service is busy')
  })

  it('shows a generic message with no raw error for a network failure', async () => {
    server.use(http.post(URL, () => HttpResponse.error()))
    const user = setup()
    await fill(user, 'a@b.co', 'correct horse battery')
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Something went wrong. Please try again.',
    )
  })

  it('toggles password visibility', async () => {
    const user = setup()
    const password = screen.getByLabelText('Password')
    expect(password).toHaveAttribute('type', 'password')
    await user.click(screen.getByRole('button', { name: 'Show password' }))
    expect(password).toHaveAttribute('type', 'text')
    expect(screen.getByRole('button', { name: 'Show password' })).toHaveAttribute(
      'aria-pressed',
      'true',
    )
  })

  it.each([502, 503, 504, 500, 429])(
    'does not show success for a %i with an empty body',
    async (status) => {
      server.use(http.post(URL, () => new HttpResponse(null, { status })))
      const user = setup()
      await fill(user, 'a@b.co', 'correct horse battery')
      expect(await screen.findByRole('alert')).toBeInTheDocument()
      expect(screen.queryByRole('heading', { name: 'Check your email' })).not.toBeInTheDocument()
    },
  )

  it('shows the reference number for a failure that is not about a field', async () => {
    server.use(http.post(URL, () => problem(500, { title: 'Server Error', code: 'INTERNAL' })))
    const user = setup()
    await fill(user, 'a@b.co', 'correct horse battery')
    expect(await screen.findByRole('alert')).toHaveTextContent('reference req-9')
  })

  it('moves focus to the first invalid field after a failed submit', async () => {
    const user = setup()
    await fill(user, '', '')
    await waitFor(() => expect(screen.getByLabelText('Email')).toHaveFocus())
  })
})
