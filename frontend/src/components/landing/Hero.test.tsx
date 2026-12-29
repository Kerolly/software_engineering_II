import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it } from 'vitest'
import { Hero } from './Hero'

afterEach(() => {
  cleanup()
})

describe('Hero', () => {
  it('has the promise and the two buttons', () => {
    render(
      <MemoryRouter>
        <Hero />
      </MemoryRouter>,
    )

    expect(screen.getByRole('heading', { name: 'Learn Python one mission at a time.' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Start for free' })).toHaveAttribute('href', '/register')
    expect(screen.getByRole('link', { name: 'Browse missions' })).toHaveAttribute('href', '/problems')
    expect(screen.getByText('25 missions across 6 sectors · No credit card')).toBeInTheDocument()
  })
})
