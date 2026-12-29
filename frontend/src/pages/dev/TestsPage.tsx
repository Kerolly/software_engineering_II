import { useState } from 'react'
import type { ProblemResponse, Reward, Stage } from '../../api/generated/client/model'
import { MissionComplete } from '../../components/MissionComplete'

// Dev only (see App.tsx): opens components with mock data, to try them before their page exists.

const problem: ProblemResponse = { slug: 'sum-even', title: 'Sum of even numbers', language: 'python', baseXp: 10 }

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

const stages: Stage[] = [
  {
    language: 'python',
    sectors: [
      {
        name: 'Loops',
        position: 2,
        problems: [
          { slug: 'sum-even', position: 2 },
          { slug: 'count-digits', title: 'Count the digits', position: 3 },
        ],
      },
    ],
  },
]

const cases: { name: string; problem?: Partial<ProblemResponse>; reward?: Partial<Reward>; last?: boolean }[] = [
  { name: 'First solve' },
  {
    name: 'Hint, rank up, two patches, two unlocks',
    problem: { revealedHints: 1 },
    reward: {
      xpEarned: 7,
      totalXp: 85,
      newRank: 'NAVIGATOR',
      newBadges: [
        { code: 'KD-02', name: 'Cadet Training' },
        { code: 'KD-05', name: 'Beyond the Belt' },
      ],
      unlocked: [{ type: 'MEDIUM', problems: 7 }, { type: 'STREAK_FREEZE' }],
    },
  },
  { name: 'Daily limit reached, nothing new', reward: { xpEarned: 0, newBadges: [], unlocked: [] } },
  {
    name: 'Top rank, last mission',
    reward: { rank: 'COMMANDER', totalXp: 900, rankXp: 800, nextRank: undefined },
    last: true,
  },
  { name: 'Solved before (nothing should appear)', problem: { solved: true } },
]

export function TestsPage() {
  const [open, setOpen] = useState<number | null>(null)
  const current = open === null ? null : cases[open]

  return (
    <section className="space-y-4">
      <h1 className="text-3xl font-bold">Tests</h1>
      <p className="text-muted">Mission complete, with mock data.</p>
      <div className="flex flex-wrap gap-2">
        {cases.map((item, index) => (
          <button key={item.name} type="button" className="btn" onClick={() => setOpen(index)}>
            {item.name}
          </button>
        ))}
      </div>
      {current && (
        <MissionComplete
          problem={{ ...problem, ...current.problem }}
          reward={{ ...reward, ...current.reward }}
          testCount={4}
          stages={current.last ? [] : stages}
          onClose={() => setOpen(null)}
        />
      )}
    </section>
  )
}
