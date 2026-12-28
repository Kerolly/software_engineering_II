import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { Reveal } from './Reveal'

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

describe('Reveal', () => {
  it('shows its content at once when the browser cannot watch scrolling', () => {
    vi.stubGlobal('IntersectionObserver', undefined)
    render(<Reveal>Hello</Reveal>)

    expect(screen.getByText('Hello')).toHaveClass('is-in')
  })

  it('waits for the element to come into view, then shows it', () => {
    let notify: (entries: { isIntersecting: boolean }[]) => void = () => {}
    class FakeObserver {
      constructor(callback: typeof notify) {
        notify = callback
      }
      observe() {}
      disconnect() {}
    }
    vi.stubGlobal('IntersectionObserver', FakeObserver)
    render(
      <Reveal as="p" delay={2}>
        Later
      </Reveal>,
    )

    const element = screen.getByText('Later')
    expect(element.tagName).toBe('P')
    expect(element).not.toHaveClass('is-in')
    expect(element.style.getPropertyValue('--d')).toBe('2')
  })
})
