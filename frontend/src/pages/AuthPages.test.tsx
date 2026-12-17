import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes, type InitialEntry } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { AuthProvider } from '../auth/AuthProvider'
import type { AuthService } from '../auth/authService'
import { ana, fakeAuthService } from '../test/fakeAuthService'
import { CreateAccountPage } from './CreateAccountPage'
import { SignInPage } from './SignInPage'

afterEach(() => {
  cleanup()
})

function renderApp(service: AuthService, entry: InitialEntry = '/login') {
  render(
    <MemoryRouter initialEntries={[entry]}>
      <AuthProvider service={service}>
        <Routes>
          <Route path="/" element={<p>Landing page</p>} />
          <Route path="/login" element={<SignInPage />} />
          <Route path="/register" element={<CreateAccountPage />} />
          <Route path="/problems" element={<p>Problems page</p>} />
          <Route path="/profile" element={<p>Profile page</p>} />
        </Routes>
      </AuthProvider>
    </MemoryRouter>,
  )
}

describe('sign in and create account screens', () => {
  it('wait while the session is checked, then show the form', () => {
    const { service, report } = fakeAuthService()
    renderApp(service)

    expect(screen.getByRole('status')).toHaveTextContent('Checking your session')
    expect(screen.queryByLabelText('Email')).not.toBeInTheDocument()

    report(null)

    expect(screen.getByRole('heading', { name: 'Welcome back' })).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toBeInTheDocument()
  })

  it('show the create account screen on /register', () => {
    const { service, report } = fakeAuthService()
    renderApp(service, '/register')
    report(null)

    expect(screen.getByRole('heading', { name: 'Start your first mission' })).toBeInTheDocument()
    expect(screen.getByText('A free account. No credit card.')).toBeInTheDocument()
    expect(screen.getByLabelText('Display name')).toBeInTheDocument()
  })

  it('mark the current tab and switch between the two screens', async () => {
    const { service, report } = fakeAuthService()
    renderApp(service)
    report(null)
    const user = userEvent.setup()

    expect(screen.getByRole('link', { name: 'Sign in' })).toHaveAttribute('aria-current', 'page')
    expect(screen.getByRole('link', { name: 'Create account' })).not.toHaveAttribute('aria-current')

    await user.click(screen.getByRole('link', { name: 'Create account' }))

    expect(screen.getByRole('heading', { name: 'Start your first mission' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Create account' })).toHaveAttribute('aria-current', 'page')
  })

  it('send somebody who is already signed in to the problem list', () => {
    const { service, report } = fakeAuthService()
    renderApp(service)

    report(ana)

    expect(screen.getByText('Problems page')).toBeInTheDocument()
  })

  it('send the person back to the page they asked for before being sent to sign in', () => {
    const { service, report } = fakeAuthService()
    renderApp(service, { pathname: '/login', state: { from: { pathname: '/profile', search: '' } } })

    report(ana)

    expect(screen.getByText('Profile page')).toBeInTheDocument()
  })

  it('never send the person to another site, whatever the saved page says', () => {
    const { service, report } = fakeAuthService()
    renderApp(service, { pathname: '/login', state: { from: { pathname: '//evil.example', search: '' } } })

    report(ana)

    expect(screen.getByText('Problems page')).toBeInTheDocument()
  })

  it('go to the problem list after a successful sign in', async () => {
    const { service, report } = fakeAuthService()
    renderApp(service)
    report(null)
    const user = userEvent.setup()

    await user.type(screen.getByLabelText('Email'), 'ana@example.test')
    await user.type(screen.getByLabelText('Password'), 'secret-pass')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByText('Problems page')).toBeInTheDocument()
  })

  it('open as a window with a page behind it that the keyboard and screen readers cannot reach', () => {
    const { service, report } = fakeAuthService()
    renderApp(service)
    report(null)

    expect(screen.getByRole('dialog', { name: 'Welcome back' })).toHaveAttribute('aria-modal', 'true')
    const behind = screen.getByText('Welcome to Kodeling', { ignore: 'never' }).closest('[inert]')
    expect(behind).not.toBeNull()
    expect(behind).toHaveAttribute('aria-hidden', 'true')
  })

  it('put the cursor on the first field', () => {
    const { service, report } = fakeAuthService()
    renderApp(service, '/register')
    report(null)

    expect(screen.getByLabelText('Display name')).toHaveFocus()
  })

  it('close with the close button', async () => {
    const { service, report } = fakeAuthService()
    renderApp(service)
    report(null)

    await userEvent.setup().click(screen.getByRole('button', { name: 'Close' }))

    expect(screen.getByText('Landing page')).toBeInTheDocument()
  })

  it('close with the Esc key', async () => {
    const { service, report } = fakeAuthService()
    renderApp(service)
    report(null)

    await userEvent.setup().keyboard('{Escape}')

    expect(screen.getByText('Landing page')).toBeInTheDocument()
  })

  it('close with a click outside the window, but not with a click inside it', async () => {
    const { service, report } = fakeAuthService()
    renderApp(service)
    report(null)
    const user = userEvent.setup()

    await user.click(screen.getByRole('heading', { name: 'Welcome back' }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()

    const backdrop = screen.getByRole('dialog').parentElement as HTMLElement
    await user.click(backdrop)
    expect(screen.getByText('Landing page')).toBeInTheDocument()
  })

  it('show why the login service cannot start', () => {
    const { service } = fakeAuthService({
      subscribe: (_listener, onError) => {
        onError('Firebase is not configured.')
        return () => undefined
      },
    })
    renderApp(service)

    expect(screen.getByRole('alert')).toHaveTextContent('Firebase is not configured.')
  })
})
