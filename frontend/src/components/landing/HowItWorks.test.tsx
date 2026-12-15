import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { HowItWorks } from './HowItWorks'
import { STORY_STEPS, STORY_TESTS } from './landingData'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('HowItWorks', () => {
  it('is the target of the "How it works" link and lists the three steps', () => {
    const { container } = render(<HowItWorks />)

    expect(container.querySelector('#how-it-works')).not.toBeNull()
    for (const step of STORY_STEPS) {
      expect(screen.getByRole('heading', { name: step.title })).toBeInTheDocument()
    }
  })

  it('starts at the first step, before any scrolling', () => {
    const { container } = render(<HowItWorks />)

    expect(screen.getByText('Waiting for your code')).toBeInTheDocument()
    expect(container.querySelectorAll('[data-pass="true"]')).toHaveLength(0)
    expect(container.querySelector('[aria-current="step"]')).toHaveTextContent('Read the brief.')
  })

  it('shows the finished mission when the user prefers reduced motion', () => {
    vi.stubGlobal('matchMedia', (query: string) => ({ matches: query.includes('reduce'), media: query }))
    const { container } = render(<HowItWorks />)

    expect(screen.getByText('Accepted')).toBeInTheDocument()
    expect(container.querySelectorAll('[data-pass="true"]')).toHaveLength(STORY_TESTS.length)
    expect(container.querySelector('[aria-current="step"]')).toBeNull()
  })
})
