import { cleanup, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'
import { PATCHES, RANKS } from './landingData'
import { PATCH_ART } from './patchArt'
import { ladderPosition } from './ladder'
import { Ranks } from './Ranks'

afterEach(() => {
  cleanup()
})

describe('ladderPosition', () => {
  it('puts 0 Stardust on the first rung with an empty line', () => {
    expect(ladderPosition(0)).toEqual({ current: 0, progress: 0 })
  })

  it('puts 90 Stardust on Navigator, 10 of the 70 needed for the next rank', () => {
    const { current, progress } = ladderPosition(90)
    expect(RANKS[current].name).toBe('Navigator')
    expect(progress).toBeCloseTo((2 + 10 / 70) / 5, 5)
  })

  it('fills the whole line at the top rank', () => {
    expect(ladderPosition(400)).toEqual({ current: 5, progress: 1 })
    expect(ladderPosition(9999).progress).toBe(1)
  })
})

describe('Ranks', () => {
  it('has the title and the id the navbar link "Ranks" points to', () => {
    render(<Ranks />)

    expect(screen.getByRole('heading', { name: 'Six ranks, from Cadet to Commander.' })).toBeInTheDocument()
    expect(document.getElementById('ranks')).toBe(screen.getByRole('region', { name: 'Ranks' }))
  })

  it('lists the six ranks with the Stardust each one needs', () => {
    render(<Ranks />)

    const rungs = within(screen.getByRole('list', { name: 'Ranks' })).getAllByRole('listitem')
    // The rungs already reached and the current one show an icon; the ones ahead show their number.
    expect(rungs.map((rung) => rung.textContent)).toEqual([
      'Cadet0 Stardust',
      'Pilot30 Stardust',
      'Navigator80 Stardust',
      '4Engineer150 Stardust',
      '5Captain250 Stardust',
      '6Commander400 Stardust',
    ])
  })

  it('marks Navigator as the current rank of the example learner', () => {
    render(<Ranks />)

    const current = screen.getByText('Navigator').closest('[aria-current="step"]')
    expect(current).not.toBeNull()
    expect(screen.getByText('Pilot').closest('[aria-current]')).toBeNull()
  })

  it('shows the six patches with their number and name', () => {
    render(<Ranks />)

    expect(screen.getByRole('heading', { name: 'And six patches to stitch.' })).toBeInTheDocument()
    expect(PATCHES).toHaveLength(6)
    expect(PATCH_ART).toHaveLength(6)
    PATCHES.forEach((name, index) => {
      const patch = screen.getByText(name).closest('li')
      expect(patch).toHaveTextContent(`KD-0${index + 1}`)
    })
  })
})
