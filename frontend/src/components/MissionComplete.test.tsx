import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { ProblemResponse, Reward, Stage } from '../api/generated/client/model'
import { MissionComplete } from './MissionComplete'

const problem: ProblemResponse = { slug: 'sum-even', title: 'Sum of even numbers', language: 'python', baseXp: 10, solved: false }
const reward: Reward = {
  xpEarned: 10,
  totalXp: 100,
  rank: 'NAVIGATOR',
  rankXp: 80,
  nextRank: { rank: 'ENGINEER', totalXp: 150 },
  newBadges: [{ code: 'KD-02', name: 'Cadet Training' }],
  streak: 12,
  unlocked: [{ type: 'MEDIUM', problems: 7 }],
}

const stages = (nextLocked = false): Stage[] => [
  {
    language: 'python',
    sectors: [
      { name: 'Loops', position: 2, problems: [{ slug: 'sum-even', position: 2 }] },
      { name: 'Strings', position: 3, problems: [{ slug: 'digits', title: 'Count the digits', locked: nextLocked }] },
    ],
  },
]

function show(overrides: { problem?: Partial<ProblemResponse>; reward?: Partial<Reward>; stages?: Stage[] } = {}) {
  const onClose = vi.fn()
  render(
    <MemoryRouter>
      <MissionComplete
        problem={{ ...problem, ...overrides.problem }}
        reward={{ ...reward, ...overrides.reward }}
        testCount={4}
        stages={overrides.stages ?? stages()}
        onClose={onClose}
      />
    </MemoryRouter>,
  )
  return onClose
}

afterEach(cleanup)

describe('MissionComplete', () => {
  it('shows what a first solve earned and links to the next sector', () => {
    show()

    const dialog = screen.getByRole('dialog', { name: 'Mission complete' })
    expect(dialog).toHaveTextContent('Loops · 02.02')
    expect(dialog).toHaveTextContent('+10')
    expect(dialog).toHaveTextContent('100 / 150 · 50 to Engineer')
    expect(dialog).toHaveTextContent('Cadet Training')
    expect(dialog).toHaveTextContent('12 · today counted')
    expect(dialog).toHaveTextContent('7 Medium missions across all sectors')
    expect(screen.getByRole('progressbar')).toHaveAttribute('aria-valuenow', '29')
    expect(screen.getByRole('link', { name: /Next: Count the digits/ })).toHaveAttribute('href', '/problems/digits')
  })

  it('shows nothing for a problem solved before', () => {
    show({ problem: { solved: true } })

    expect(screen.queryByRole('dialog', { hidden: true })).not.toBeInTheDocument()
  })

  it('shows the hints, the rank up and the top rank, and no link to a locked mission', () => {
    show({
      problem: { revealedHints: 2 },
      reward: { xpEarned: 6, rank: 'COMMANDER', newRank: 'COMMANDER', nextRank: undefined },
      stages: stages(true),
    })

    expect(screen.getByRole('dialog')).toHaveTextContent('2 hints used · base reward 10')
    expect(screen.getByRole('dialog')).toHaveTextContent('Rank up: Commander!')
    expect(screen.getByRole('dialog')).toHaveTextContent('100 · top rank')
    expect(screen.queryByRole('link', { name: /Next:/ })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to the map' })).toHaveAttribute('href', '/problems')
  })

  it('closes', async () => {
    const onClose = show()

    await userEvent.click(screen.getByRole('button', { name: 'Close' }))

    expect(onClose).toHaveBeenCalled()
  })
})
