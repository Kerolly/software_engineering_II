import { cleanup, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { SECTORS, STAGES } from './landingData'
import { Sectors } from './Sectors'

afterEach(() => {
  cleanup()
})

describe('Sectors', () => {
  it('has the title and the id the navbar link "Map" points to', () => {
    render(<Sectors />)

    expect(screen.getByRole('heading', { name: 'A path that builds on itself.' })).toBeInTheDocument()
    expect(document.getElementById('map')).toBe(screen.getByRole('region', { name: 'Sectors' }))
  })

  it('shows the six sectors of Stage 1 with their number, name and missions', () => {
    render(<Sectors />)

    expect(SECTORS).toHaveLength(6)
    const cards = screen.getAllByRole('article')
    expect(cards).toHaveLength(6)
    expect(within(cards[0]).getByText('Sector 01')).toBeInTheDocument()
    expect(within(cards[0]).getByRole('heading', { name: 'Basics' })).toBeInTheDocument()
    expect(within(cards[5]).getByRole('heading', { name: 'Functions' })).toBeInTheDocument()
    expect(within(cards[5]).getByText('3 missions')).toBeInTheDocument()
  })

  it('adds up to the 25 missions the stage says it has', () => {
    expect(SECTORS.reduce((total, sector) => total + sector.missions, 0)).toBe(25)
    expect(STAGES[0].note).toContain('25 missions')
  })

  it('shows the three stages, with only the first one open', () => {
    render(<Sectors />)

    expect(screen.getByText('Foundations').closest('[aria-current="step"]')).not.toBeNull()
    expect(screen.getByText('Core Python').closest('[aria-current="step"]')).toBeNull()
    expect(screen.getByText('Algorithms')).toBeInTheDocument()
  })

  it('lists the languages, and says only Python is available for now', () => {
    render(<Sectors />)

    expect(screen.getByText('Python')).toBeInTheDocument()
    expect(screen.getByText('JavaScript')).toBeInTheDocument()
    expect(screen.getByText('C++')).toBeInTheDocument()
    expect(screen.getByText('later')).toBeInTheDocument()
  })

  it('scrolls the row of sectors with the buttons and with the arrow keys', async () => {
    const scrollBy = vi.fn()
    Element.prototype.scrollBy = scrollBy
    render(<Sectors />)
    const user = userEvent.setup()

    await user.click(screen.getByRole('button', { name: 'Next sector' }))
    expect(scrollBy).toHaveBeenLastCalledWith(expect.objectContaining({ left: expect.any(Number) }))
    expect(scrollBy.mock.lastCall?.[0].left).toBeGreaterThanOrEqual(0)

    await user.click(screen.getByRole('button', { name: 'Previous sector' }))
    expect(scrollBy.mock.lastCall?.[0].left).toBeLessThanOrEqual(0)

    screen.getByRole('group', { name: 'Sector cards' }).focus()
    await user.keyboard('{ArrowRight}')
    expect(scrollBy).toHaveBeenCalledTimes(3)
  })
})
