import { cleanup, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthProvider } from '../auth/AuthProvider'
import type { AuthService, AuthUser } from '../auth/authService'
import { ana, fakeAuthService, providerError } from '../test/fakeAuthService'
import { SignInForm, SignUpForm } from './AuthForms'

afterEach(() => {
  cleanup()
})

function renderForm(form: React.ReactNode, service: AuthService) {
  render(
    <MemoryRouter>
      <AuthProvider service={service}>{form}</AuthProvider>
    </MemoryRouter>,
  )
  return userEvent.setup()
}

describe('SignInForm', () => {
  it('shows the fields and the button', () => {
    renderForm(<SignInForm />, fakeAuthService().service)

    expect(screen.getByLabelText('Email')).toBeInTheDocument()
    expect(screen.getByLabelText('Password')).toHaveAttribute('type', 'password')
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeEnabled()
  })

  it('does not send an empty form, says what is missing and puts the cursor on the email', async () => {
    const { service } = fakeAuthService()
    const user = renderForm(<SignInForm />, service)

    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(screen.getByText('Enter your email.')).toBeInTheDocument()
    expect(screen.getByText('Enter your password.')).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true')
    expect(screen.getByLabelText('Email')).toHaveFocus()
    expect(service.signIn).not.toHaveBeenCalled()
  })

  it('sends the email without spaces and the password as typed', async () => {
    const { service } = fakeAuthService()
    const user = renderForm(<SignInForm />, service)

    await user.type(screen.getByLabelText('Email'), '  ana@example.test ')
    await user.type(screen.getByLabelText('Password'), ' pass word ')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(service.signIn).toHaveBeenCalledWith('ana@example.test', ' pass word ')
  })

  it('disables the button and says it is working while the request runs', async () => {
    let finish: (user: AuthUser) => void = () => undefined
    const { service } = fakeAuthService({ signIn: vi.fn(() => new Promise<AuthUser>((resolve) => (finish = resolve))) })
    const user = renderForm(<SignInForm />, service)

    await user.type(screen.getByLabelText('Email'), 'ana@example.test')
    await user.type(screen.getByLabelText('Password'), 'secret')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(screen.getByRole('button', { name: 'Signing in…' })).toBeDisabled()

    finish(ana)
    await waitFor(() => expect(screen.getByRole('button', { name: 'Sign in' })).toBeEnabled())
  })

  it('says "Wrong email or password." after a wrong password and lets the person try again', async () => {
    const { service } = fakeAuthService({
      signIn: vi.fn(async () => {
        throw providerError('auth/invalid-credential')
      }),
    })
    const user = renderForm(<SignInForm />, service)

    await user.type(screen.getByLabelText('Email'), 'ana@example.test')
    await user.type(screen.getByLabelText('Password'), 'wrong')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Wrong email or password.')
    expect(screen.getByRole('button', { name: 'Sign in' })).toBeEnabled()
  })

  it('says there is no connection when the network fails', async () => {
    const { service } = fakeAuthService({
      signIn: vi.fn(async () => {
        throw providerError('auth/network-request-failed')
      }),
    })
    const user = renderForm(<SignInForm />, service)

    await user.type(screen.getByLabelText('Email'), 'ana@example.test')
    await user.type(screen.getByLabelText('Password'), 'secret')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('No connection.')
  })
})

describe('SignUpForm', () => {
  it('shows the three fields', () => {
    renderForm(<SignUpForm />, fakeAuthService().service)

    expect(screen.getByLabelText('Display name')).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toBeInTheDocument()
    expect(screen.getByLabelText('Password')).toHaveAttribute('autocomplete', 'new-password')
  })

  it('wants a name, a valid email and a password of 8 characters', async () => {
    const { service } = fakeAuthService()
    const user = renderForm(<SignUpForm />, service)

    await user.type(screen.getByLabelText('Email'), 'nope')
    await user.type(screen.getByLabelText('Password'), '1234567')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(screen.getByText('Choose a display name.')).toBeInTheDocument()
    expect(screen.getByText('Enter a valid email address.')).toBeInTheDocument()
    expect(screen.getByText('Use at least 8 characters.')).toBeInTheDocument()
    expect(screen.getByLabelText('Display name')).toHaveFocus()
    expect(service.signUp).not.toHaveBeenCalled()
  })

  it('creates the account with the trimmed name, email and the password', async () => {
    const { service } = fakeAuthService()
    const user = renderForm(<SignUpForm />, service)

    await user.type(screen.getByLabelText('Display name'), '  Ana  ')
    await user.type(screen.getByLabelText('Email'), 'ana@example.test')
    await user.type(screen.getByLabelText('Password'), 'long-enough')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(service.signUp).toHaveBeenCalledWith('Ana', 'ana@example.test', 'long-enough')
  })

  it('puts the message about an email that is already used under the email field', async () => {
    const { service } = fakeAuthService({
      signUp: vi.fn(async () => {
        throw providerError('auth/email-already-in-use')
      }),
    })
    const user = renderForm(<SignUpForm />, service)

    await user.type(screen.getByLabelText('Display name'), 'Ana')
    await user.type(screen.getByLabelText('Email'), 'ana@example.test')
    await user.type(screen.getByLabelText('Password'), 'long-enough')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    const email = screen.getByLabelText('Email')
    await waitFor(() => expect(email).toHaveAttribute('aria-invalid', 'true'))
    expect(screen.getByText('This email already has an account. Try signing in instead.')).toBeInTheDocument()
    expect(email).toHaveAccessibleDescription('This email already has an account. Try signing in instead.')
  })

  it('puts a weak password message from the server under the password field', async () => {
    const { service } = fakeAuthService({
      signUp: vi.fn(async () => {
        throw providerError('auth/weak-password')
      }),
    })
    const user = renderForm(<SignUpForm />, service)

    await user.type(screen.getByLabelText('Display name'), 'Ana')
    await user.type(screen.getByLabelText('Email'), 'ana@example.test')
    await user.type(screen.getByLabelText('Password'), 'password1')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    await waitFor(() => expect(screen.getByLabelText('Password')).toHaveAttribute('aria-invalid', 'true'))
  })
})
