import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { AppRoutes } from './App'
import { AuthProvider } from './auth/AuthProvider'
import { ProblemDetailAlert } from './components/ProblemDetailAlert'
import { ana, fakeAuthService } from './test/fakeAuthService'

afterEach(() => {
  cleanup()
})

// The pages of the app need a signed in user, so the tests start with one (a fake login service, no Firebase).
function renderAt(initialEntries: string[] = ['/'], signedIn = true) {
  const { service, report } = fakeAuthService()
  const view = render(
    <MemoryRouter initialEntries={initialEntries}>
      <AuthProvider service={service}>
        <AppRoutes />
      </AuthProvider>
    </MemoryRouter>,
  )
  report(signedIn ? ana : null)
  return view
}

describe('App Layout and Branding', () => {
  it('renders Kodeling header, primary navigation, and footer', () => {
    renderAt(['/'])

    expect(screen.getByRole('link', { name: 'Kodeling' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Primary navigation' })).toBeInTheDocument()
    expect(screen.getByRole('contentinfo')).toHaveTextContent('Kodeling')
  })
})

describe('App Router', () => {
  it('navigates between MVP routes', async () => {
    const user = userEvent.setup()
    renderAt(['/'])

    expect(screen.getByRole('heading', { name: 'Welcome to Kodeling' })).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: 'Missions' }))
    expect(screen.getByRole('heading', { name: 'Missions' })).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: 'Profile' }))
    expect(screen.getByRole('heading', { name: 'Cadet Profile' })).toBeInTheDocument()
  })

  it('renders the 404 page for unknown routes', () => {
    renderAt(['/unknown-sector'])

    expect(screen.getByRole('heading', { name: /404/i })).toBeInTheDocument()
  })
})

describe('ProblemDetailAlert', () => {
  it('displays title, detail, and validation field errors', () => {
    render(
      <ProblemDetailAlert
        problem={{
          type: 'https://kodeling/errors/validation',
          title: 'Validation failed',
          status: 400,
          detail: 'One or more fields are invalid',
          errors: [
            { field: 'title', message: 'must not be blank' },
            { field: 'difficulty', message: 'must be EASY, MEDIUM or HARD' },
          ],
        }}
      />,
    )

    expect(screen.getByRole('alert')).toBeInTheDocument()
    expect(screen.getByText('Validation failed')).toBeInTheDocument()
    expect(screen.getByText('400')).toBeInTheDocument()
    expect(screen.getByText('One or more fields are invalid')).toBeInTheDocument()
    expect(screen.getByText('title')).toBeInTheDocument()
    expect(screen.getByText(/must not be blank/)).toBeInTheDocument()
    expect(screen.getByText('difficulty')).toBeInTheDocument()
    expect(screen.getByText(/must be EASY, MEDIUM or HARD/)).toBeInTheDocument()
  })
})