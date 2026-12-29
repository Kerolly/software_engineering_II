import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { AppRoutes } from './App'
import { AuthProvider } from './auth/AuthProvider'
import { ana, fakeAuthService } from './test/fakeAuthService'

afterEach(() => {
  cleanup()
})

function renderAt(path: string, user: typeof ana | null) {
  const { service, report } = fakeAuthService()
  render(
    <MemoryRouter initialEntries={[path]}>
      <AuthProvider service={service}>
        <AppRoutes />
      </AuthProvider>
    </MemoryRouter>,
  )
  return { service, report: () => report(user) }
}

describe('protected pages', () => {
  it('wait while the session is checked', () => {
    renderAt('/problems', null)

    expect(screen.getByRole('status')).toHaveTextContent('Checking your session')
  })

  it('send a visitor to sign in and back to the page they asked for after signing in', async () => {
    const { service, report } = renderAt('/profile', null)
    report()

    expect(screen.getByRole('dialog', { name: 'Welcome back' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Cadet Profile' })).not.toBeInTheDocument()

    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Email'), 'ana@example.test')
    await user.type(screen.getByLabelText('Password'), 'secret-pass')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(service.signIn).toHaveBeenCalled()
    expect(await screen.findByRole('heading', { name: 'Cadet Profile' })).toBeInTheDocument()
  })

  it('let a signed in user open them', () => {
    renderAt('/problems', ana).report()

    expect(screen.getByRole('heading', { name: 'Missions' })).toBeInTheDocument()
  })
})

// The landing page at "/" has its own header, so these open a page inside the app frame that needs no sign in (the 404).
describe('navbar', () => {
  it('shows only Home and Sign in to a visitor', () => {
    renderAt('/unknown-sector', null).report()

    const nav = within(screen.getByRole('navigation', { name: 'Primary navigation' }))
    expect(nav.getByRole('link', { name: 'Home' })).toBeInTheDocument()
    expect(nav.getByRole('link', { name: 'Sign in' })).toBeInTheDocument()
    expect(nav.queryByRole('link', { name: 'Missions' })).not.toBeInTheDocument()
  })

  it('shows the name and Sign out to a signed in user, and signing out works', async () => {
    const { service, report } = renderAt('/unknown-sector', ana)
    report()

    const nav = within(screen.getByRole('navigation', { name: 'Primary navigation' }))
    expect(nav.queryByRole('link', { name: 'Sign in' })).not.toBeInTheDocument()
    expect(nav.getByText('Ana')).toBeInTheDocument()

    await userEvent.setup().click(screen.getByRole('button', { name: 'Sign out', hidden: true }))

    expect(service.signOut).toHaveBeenCalled()
  })
})
