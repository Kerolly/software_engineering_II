import { cleanup, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { ana } from './test/fakeAuthService'
import { renderApp } from './test/renderApp'

afterEach(() => {
  cleanup()
})

describe('protected pages', () => {
  it('wait while the session is checked', () => {
    renderApp('/problems')

    expect(screen.getByRole('status')).toHaveTextContent('Checking your session')
  })

  it('send a visitor to sign in and back to the page they asked for after signing in', async () => {
    const { service, report } = renderApp('/profile')
    report(null)

    expect(screen.getByRole('dialog', { name: 'Welcome back' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Cadet Profile' })).not.toBeInTheDocument()

    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Email'), 'ana@example.test')
    await user.type(screen.getByLabelText('Password'), 'secret-pass')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(service.signIn).toHaveBeenCalled()
    expect(await screen.findByRole('heading', { name: 'Cadet Profile' })).toBeInTheDocument()
  })

  it('let a signed in user open them', async () => {
    renderApp('/problems').report(ana)

    expect(await screen.findByRole('heading', { name: 'Missions' })).toBeInTheDocument()
  })
})
