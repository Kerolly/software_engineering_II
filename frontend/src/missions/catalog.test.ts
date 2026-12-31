import { describe, expect, it } from 'vitest'
import type { Stage, Summary } from '../api/generated/client/model'
import {
  buildCatalog,
  filterMissions,
  isStageLocked,
  nextMission,
  NO_FILTERS,
  sortMissions,
  tagCounts,
  tally,
  tallyByDifficulty,
  dailyMission,
  hoursUntilReset,
  withUpcomingStages,
} from './catalog'

const problem = (slug: string, position: number, extra: Partial<Summary> = {}): Summary => ({
  slug,
  title: slug.replace('-', ' '),
  position,
  difficulty: 'EASY',
  baseXp: 10,
  tags: [],
  solved: false,
  locked: false,
  unlockMessage: null,
  ...extra,
})

const stages: Stage[] = [
  {
    id: 's2',
    name: 'Core Python',
    position: 2,
    language: 'python',
    sectors: [{ id: 'x1', name: 'Files', position: 1, problems: [problem('read-file', 1, { locked: true, difficulty: 'MEDIUM', baseXp: 20 })] }],
  },
  {
    id: 's1',
    name: 'Foundations',
    position: 1,
    language: 'python',
    sectors: [
      {
        id: 'b2',
        name: 'Loops',
        position: 2,
        problems: [
          problem('sum-even', 2, { tags: ['Iteration', 'Math'] }),
          problem('sum-to-n', 1, { solved: true, tags: ['Iteration', 'Math'] }),
        ],
      },
      {
        id: 'b1',
        name: 'Basics',
        position: 1,
        problems: [
          problem('even-or-odd', 1, { solved: true, tags: ['Math'] }),
          problem('triangle', 2, { difficulty: 'MEDIUM', baseXp: 20, locked: true, unlockMessage: 'Solve 1 more Easy problem to unlock.' }),
        ],
      },
    ],
  },
]

describe('buildCatalog', () => {
  const catalog = buildCatalog(stages)

  it('sorts stages, sectors and missions by their position', () => {
    expect(catalog.map((stage) => stage.name)).toEqual(['Foundations', 'Core Python'])
    expect(catalog[0].sectors.map((sector) => sector.name)).toEqual(['Basics', 'Loops'])
    expect(catalog[0].missions.map((mission) => mission.slug)).toEqual(['even-or-odd', 'triangle', 'sum-to-n', 'sum-even'])
  })

  it('numbers the missions like the prototype', () => {
    expect(catalog[0].missions.map((mission) => mission.code)).toEqual(['01.01', '01.02', '02.01', '02.02'])
  })

  it('joins a stage or sector that arrives in two pages', () => {
    const split = buildCatalog([
      { id: 's1', name: 'Foundations', position: 1, sectors: [{ id: 'b1', name: 'Basics', position: 1, problems: [problem('a', 1)] }] },
      { id: 's1', name: 'Foundations', position: 1, sectors: [{ id: 'b1', name: 'Basics', position: 1, problems: [problem('b', 2)] }] },
    ])

    expect(split).toHaveLength(1)
    expect(split[0].sectors).toHaveLength(1)
    expect(split[0].missions.map((mission) => mission.slug)).toEqual(['a', 'b'])
  })
})

describe('counting', () => {
  const [foundations, core] = buildCatalog(stages)

  it('counts solved and locked missions', () => {
    expect(tally(foundations.missions)).toEqual({ solved: 2, total: 4, locked: 1 })
    expect(tallyByDifficulty(foundations.missions).MEDIUM).toEqual({ solved: 0, total: 1, locked: 1 })
  })

  it('sees a stage as closed only when every mission in it is locked', () => {
    expect(isStageLocked(foundations)).toBe(false)
    expect(isStageLocked(core)).toBe(true)
  })

  it('picks the first mission that is open and not solved as the next one', () => {
    expect(nextMission([foundations, core])?.slug).toBe('sum-even')
  })

  it('has no next mission when everything is solved or locked', () => {
    expect(nextMission([core])).toBeUndefined()
  })

  it('counts the tags, the most used first', () => {
    expect(tagCounts(foundations.missions)).toEqual([
      { tag: 'Math', count: 3 },
      { tag: 'Iteration', count: 2 },
    ])
  })
})

describe('filtering and sorting', () => {
  const missions = buildCatalog(stages)[0].missions

  it('finds a mission by title, number or tag, in any case', () => {
    expect(filterMissions(missions, { ...NO_FILTERS, query: 'SUM' }).map((m) => m.slug)).toEqual(['sum-to-n', 'sum-even'])
    expect(filterMissions(missions, { ...NO_FILTERS, query: '01.02' }).map((m) => m.slug)).toEqual(['triangle'])
    expect(filterMissions(missions, { ...NO_FILTERS, query: 'iteration' })).toHaveLength(2)
  })

  it('filters by difficulty, tag, sector and status', () => {
    expect(filterMissions(missions, { ...NO_FILTERS, difficulty: 'MEDIUM' }).map((m) => m.slug)).toEqual(['triangle'])
    expect(filterMissions(missions, { ...NO_FILTERS, tag: 'Math' })).toHaveLength(3)
    expect(filterMissions(missions, { ...NO_FILTERS, sectorId: 'b2' })).toHaveLength(2)
    expect(filterMissions(missions, { ...NO_FILTERS, status: 'solved' }).map((m) => m.slug)).toEqual(['even-or-odd', 'sum-to-n'])
  })

  it('does not call a locked mission "to do"', () => {
    expect(filterMissions(missions, { ...NO_FILTERS, status: 'todo' }).map((m) => m.slug)).toEqual(['sum-even'])
  })

  it('sorts by difficulty (easy first) and by Stardust (most first), keeping the order of the list for ties', () => {
    expect(sortMissions(missions, 'difficulty').map((m) => m.slug)).toEqual(['even-or-odd', 'sum-to-n', 'sum-even', 'triangle'])
    expect(sortMissions(missions, 'xp').map((m) => m.slug)).toEqual(['triangle', 'even-or-odd', 'sum-to-n', 'sum-even'])
    expect(sortMissions(missions, 'order')).toEqual(missions)
  })
})

describe('withUpcomingStages', () => {
  it('adds the closed stages the API does not have yet, after the ones it has', () => {
    const shown = withUpcomingStages(buildCatalog(stages.slice(1)))

    expect(shown.map((stage) => [stage.position, stage.name, stage.upcoming !== undefined])).toEqual([
      [1, 'Foundations', false],
      [2, 'Core Python', true],
      [3, 'Algorithms', true],
    ])
    expect(shown.filter((stage) => stage.upcoming).every((stage) => isStageLocked(stage))).toBe(true)
  })

  it('does not repeat a stage the API already lists', () => {
    const shown = withUpcomingStages(buildCatalog(stages))

    expect(shown.map((stage) => stage.position)).toEqual([1, 2, 3])
    expect(shown[1].upcoming).toBeUndefined()
  })
})

describe('the mission of the day', () => {
  const missions = buildCatalog(stages)[0].missions

  it('is one of the open missions, never a locked one', () => {
    for (let day = 1; day <= 30; day++) {
      const pick = dailyMission(missions, new Date(2026, 11, day, 10))
      expect(pick?.locked).toBe(false)
    }
  })

  it('stays the same all day and changes with the date', () => {
    const morning = dailyMission(missions, new Date(2026, 11, 30, 6))
    const night = dailyMission(missions, new Date(2026, 11, 30, 23))
    const next = dailyMission(missions, new Date(2026, 11, 31, 6))

    expect(morning).toBe(night)
    expect(next).not.toBe(morning)
  })

  it('does not exist when nothing is open', () => {
    expect(dailyMission(buildCatalog(stages)[1].missions, new Date())).toBeUndefined()
  })

  it('counts the hours to the next midnight', () => {
    expect(hoursUntilReset(new Date(2026, 11, 30, 15, 0))).toBe(9)
    expect(hoursUntilReset(new Date(2026, 11, 30, 23, 59))).toBe(1)
  })
})
