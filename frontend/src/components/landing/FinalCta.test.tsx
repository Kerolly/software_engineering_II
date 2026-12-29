import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { FinalCta } from './FinalCta'

afterEach(() => {
  cleanup()
})

describe('FinalCta', () => {
  it('invites the visitor to create an account, and to look at the missions', () => {
    render(
      <MemoryRouter>
        <FinalCta />
      </MemoryRouter>,
    )

    expect(screen.getByRole('heading', { name: 'Your first mission takes about four minutes.' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Create a free account' })).toHaveAttribute('href', '/register')
    expect(screen.getByRole('link', { name: 'See all missions' })).toHaveAttribute('href', '/problems')
  })
})
