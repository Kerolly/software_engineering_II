import { cleanup, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { MOMENTUM_REASONS } from './landingData'
import { Momentum } from './Momentum'

afterEach(() => {
  cleanup()
})

describe('Momentum', () => {
  it('has the title and the big "0 ms" with its explanation', () => {
    render(<Momentum />)

    expect(screen.getByRole('heading', { name: 'Press Run. See the answer.' })).toBeInTheDocument()
    expect(screen.getByText(/^0 ms/)).toBeInTheDocument()
    expect(screen.getByText(/to wait when you press Run/)).toBeInTheDocument()
  })

  it('lists the four reasons, each with a title and a text', () => {
    render(<Momentum />)

    const items = within(screen.getByRole('list')).getAllByRole('listitem')
    expect(items).toHaveLength(4)
    MOMENTUM_REASONS.forEach((reason, index) => {
      expect(within(items[index]).getByRole('heading', { name: reason.title })).toBeInTheDocument()
      expect(within(items[index]).getByText(reason.text)).toBeInTheDocument()
    })
  })

  it('says a hint costs a quarter of the Stardust, as in the rules', () => {
    render(<Momentum />)

    expect(screen.getByText(/each one costs a quarter of the Stardust/)).toBeInTheDocument()
  })
})
