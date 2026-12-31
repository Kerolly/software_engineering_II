import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { ProblemDetailAlert } from './components/ProblemDetailAlert'
import { ana } from './test/fakeAuthService'
import { renderApp } from './test/renderApp'

afterEach(() => {
  cleanup()
})

// The pages of the app need a signed in user, so the tests start with one (a fake login service, no Firebase).
// The problems page asks for the list of problems; an empty one is enough to see the page.
function renderAt(path: string) {
  renderApp(path, undefined, (config) => (config.url === '/api/v1/problems' ? { items: [], page: 0, size: 100, totalItems: 0, totalPages: 0 } : undefined)).report(ana)
}

describe('App Layout and Branding', () => {
  it('renders Kodeling header, primary navigation, and footer', () => {
    renderAt('/problems')

    expect(screen.getByRole('link', { name: 'Kodeling' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Primary navigation' })).toBeInTheDocument()
    expect(screen.getByRole('contentinfo')).toHaveTextContent('Kodeling')
  })
})

describe('App Router', () => {
  it('navigates between MVP routes', async () => {
    const user = userEvent.setup()
    renderAt('/problems')

    expect(await screen.findByRole('heading', { name: 'Mission Control' })).toBeInTheDocument()

    await user.click(within(screen.getByRole('navigation', { name: 'Primary navigation' })).getByRole('link', { name: 'Profile' }))
    expect(screen.getByRole('heading', { name: 'Cadet Profile' })).toBeInTheDocument()
  })

  it('renders the 404 page for unknown routes', () => {
    renderAt('/unknown-sector')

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