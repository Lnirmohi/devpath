import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import { AppRoutes } from './AppRoutes'

const renderAt = (path: string) =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <AppRoutes />
    </MemoryRouter>,
  )

describe('AppRoutes', () => {
  it('shows the home page', () => {
    renderAt('/')
    expect(screen.getByRole('heading', { name: 'DevPath' })).toBeInTheDocument()
  })

  it.each(['/nope', '/a/very/deep/path', `/${'x'.repeat(2000)}`, '/%3Cscript%3E'])(
    'offers a way home from an unknown path',
    async (path) => {
      renderAt(path)
      await userEvent.click(screen.getByRole('link', { name: 'Go to home' }))
      expect(screen.getByRole('heading', { name: 'DevPath' })).toBeInTheDocument()
    },
  )
})
