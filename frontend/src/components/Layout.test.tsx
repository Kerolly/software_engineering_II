import { cleanup, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { ana } from '../test/fakeAuthService'
import { learner, renderApp } from '../test/renderApp'

afterEach(() => {
  cleanup()
})

const primaryNav = () => within(screen.getByRole('navigation', { name: 'Primary navigation' }))

describe('header', () => {
  it('shows a visitor only Sign in, and asks our API nothing', () => {
    const { report, requests } = renderApp('/unknown-sector')
    report(null)

    expect(screen.getByRole('link', { name: 'Sign in' })).toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Primary navigation' })).not.toBeInTheDocument()
    expect(requests).toHaveLength(0)
  })

  it('shows a learner their streak and Stardust, and no Admin link', async () => {
    const { report, requests } = renderApp('/problems')
    report(ana)

    expect(await screen.findByRole('link', { name: '12 days in orbit, 90 Stardust' })).toBeInTheDocument()
    expect(primaryNav().getByRole('link', { name: 'Mission Control' })).toHaveAttribute('aria-current', 'page')
    expect(primaryNav().queryByRole('link', { name: 'Admin' })).not.toBeInTheDocument()
    expect(requests[0].url).toBe('/api/v1/me')
    expect(requests[0].headers.Authorization).toBe('Bearer token-123')
  })

  it('shows an admin the Admin link instead of the progress', async () => {
    const { report } = renderApp('/problems', { ...learner, role: 'ADMIN' })
    report(ana)

    await waitFor(() => expect(primaryNav().getByRole('link', { name: 'Admin' })).toBeInTheDocument())
    expect(screen.queryByRole('link', { name: /Stardust/ })).not.toBeInTheDocument()
  })

  it('keeps working, without invented numbers, when our API cannot be reached', async () => {
    const { report, requests } = renderApp('/problems', null)
    report(ana)

    await waitFor(() => expect(requests).toHaveLength(1))
    expect(primaryNav().getByRole('link', { name: 'Profile' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /Stardust/ })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Account menu' })).toHaveTextContent('A')
  })

  it('signs out to the landing page', async () => {
    const { service, report } = renderApp('/profile')
    report(ana)

    await userEvent.setup().click(screen.getByRole('button', { name: 'Sign out', hidden: true }))

    expect(service.signOut).toHaveBeenCalled()
    expect(screen.queryByRole('heading', { name: 'Cadet Profile' })).not.toBeInTheDocument()
    expect(document.querySelector('.hero-sky')).toBeInTheDocument()
  })

  it('jumps to a page from the search opened with Ctrl K', async () => {
    const { report } = renderApp('/problems')
    report(ana)
    const user = userEvent.setup()

    await user.keyboard('{Control>}k{/Control}')
    await user.type(screen.getByRole('textbox', { name: 'Search pages' }), 'prof{Enter}')

    expect(screen.getByRole('heading', { name: 'Cadet Profile' })).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })
})
