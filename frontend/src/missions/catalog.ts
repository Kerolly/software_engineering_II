import type { Stage } from '../api/generated/client/model'

export type Difficulty = 'EASY' | 'MEDIUM' | 'HARD'

export const DIFFICULTIES: readonly Difficulty[] = ['EASY', 'MEDIUM', 'HARD']

/** One problem of the list, with the place it sits in (the prototype calls a problem a mission). */
export interface Mission {
  slug: string
  title: string
  difficulty: Difficulty
  baseXp: number
  tags: string[]
  solved: boolean
  locked: boolean
  unlockMessage: string | null
  stageId: string
  sectorId: string
  /** Number of the mission in the style of the prototype: sector 2, mission 3 is `02.03`. */
  code: string
}

export interface CatalogSector {
  id: string
  name: string
  position: number
  missions: Mission[]
}

export interface CatalogStage {
  id: string
  name: string
  position: number
  language: string
  sectors: CatalogSector[]
  /** Every mission of the stage, in the order of the sectors. */
  missions: Mission[]
  /** A stage the course will have but the API does not list yet: it shows its topics and is closed. */
  upcoming?: { name: string; description: string }[]
}

const two = (value: number) => String(value).padStart(2, '0')

/**
 * Turns the stages of the API into the shape the page uses. A stage or a sector can arrive in more than one page of the
 * API, so they are joined by id. Everything is sorted by its position.
 */
export function buildCatalog(items: readonly Stage[]): CatalogStage[] {
  const stages = new Map<string, CatalogStage>()
  const sectors = new Map<string, CatalogSector>()

  for (const stage of items) {
    const stageId = stage.id ?? ''
    let target = stages.get(stageId)
    if (!target) {
      target = {
        id: stageId,
        name: stage.name ?? '',
        position: stage.position ?? 0,
        language: stage.language ?? '',
        sectors: [],
        missions: [],
      }
      stages.set(stageId, target)
    }

    for (const sector of stage.sectors ?? []) {
      const sectorId = sector.id ?? ''
      let place = sectors.get(sectorId)
      if (!place) {
        place = { id: sectorId, name: sector.name ?? '', position: sector.position ?? 0, missions: [] }
        sectors.set(sectorId, place)
        target.sectors.push(place)
      }
      for (const problem of sector.problems ?? []) {
        place.missions.push({
          slug: problem.slug ?? '',
          title: problem.title ?? '',
          difficulty: problem.difficulty ?? 'EASY',
          baseXp: problem.baseXp ?? 0,
          tags: problem.tags ?? [],
          solved: problem.solved ?? false,
          locked: problem.locked ?? false,
          unlockMessage: problem.unlockMessage ?? null,
          stageId,
          sectorId,
          code: `${two(place.position)}.${two(problem.position ?? 0)}`,
        })
      }
    }
  }

  const result = [...stages.values()].sort((a, b) => a.position - b.position)
  for (const stage of result) {
    stage.sectors.sort((a, b) => a.position - b.position)
    for (const sector of stage.sectors) sector.missions.sort((a, b) => a.code.localeCompare(b.code))
    stage.missions = stage.sectors.flatMap((sector) => sector.missions)
  }
  return result
}

export interface Tally {
  solved: number
  total: number
  locked: number
}

export function tally(missions: readonly Mission[]): Tally {
  return {
    solved: missions.filter((mission) => mission.solved).length,
    total: missions.length,
    locked: missions.filter((mission) => mission.locked).length,
  }
}

export function tallyByDifficulty(missions: readonly Mission[]): Record<Difficulty, Tally> {
  return {
    EASY: tally(missions.filter((mission) => mission.difficulty === 'EASY')),
    MEDIUM: tally(missions.filter((mission) => mission.difficulty === 'MEDIUM')),
    HARD: tally(missions.filter((mission) => mission.difficulty === 'HARD')),
  }
}

/** A stage is closed when none of its missions can be opened yet. */
export function isStageLocked(stage: CatalogStage): boolean {
  return stage.upcoming !== undefined || stage.missions.length > 0 && stage.missions.every((mission) => mission.locked)
}

/** The first mission, in order, that is not solved and can be opened. It is the "Continue" of the page. */
export function nextMission(stages: readonly CatalogStage[]): Mission | undefined {
  return stages.flatMap((stage) => stage.missions).find((mission) => !mission.solved && !mission.locked)
}

/** Every tag with the number of missions that have it, the most used first. */
export function tagCounts(missions: readonly Mission[]): { tag: string; count: number }[] {
  const counts = new Map<string, number>()
  for (const mission of missions) for (const tag of mission.tags) counts.set(tag, (counts.get(tag) ?? 0) + 1)
  return [...counts.entries()]
    .map(([tag, count]) => ({ tag, count }))
    .sort((a, b) => b.count - a.count || a.tag.localeCompare(b.tag))
}

export type StatusFilter = 'all' | 'todo' | 'solved'
export type SortKey = 'order' | 'difficulty' | 'xp'

export interface MissionFilters {
  query: string
  difficulty: Difficulty | 'all'
  status: StatusFilter
  tag: string | 'all'
  /** Id of the sector chosen on a planet card. */
  sectorId: string | 'all'
}

export const NO_FILTERS: MissionFilters = { query: '', difficulty: 'all', status: 'all', tag: 'all', sectorId: 'all' }

/** The search looks in the title, the number (`02.03`) and the tags, like the prototype does, in English and in the language of the page. */
export function filterMissions(
  missions: readonly Mission[],
  filters: MissionFilters,
  translate: (english: string) => string = (english) => english,
): Mission[] {
  const query = filters.query.trim().toLowerCase()
  return missions.filter((mission) => {
    if (filters.sectorId !== 'all' && mission.sectorId !== filters.sectorId) return false
    if (filters.tag !== 'all' && !mission.tags.includes(filters.tag)) return false
    if (filters.difficulty !== 'all' && mission.difficulty !== filters.difficulty) return false
    if (filters.status === 'solved' && !mission.solved) return false
    if (filters.status === 'todo' && (mission.solved || mission.locked)) return false
    if (!query) return true
    const words = [mission.title, mission.code, ...mission.tags]
    return [...words, ...words.map(translate)].join(' ').toLowerCase().includes(query)
  })
}

const DIFFICULTY_ORDER: Record<Difficulty, number> = { EASY: 0, MEDIUM: 1, HARD: 2 }

/** `order` keeps the order of the list. The sort is stable, so equal missions stay in the order of the list. */
export function sortMissions(missions: readonly Mission[], sort: SortKey): Mission[] {
  const copy = [...missions]
  if (sort === 'difficulty') copy.sort((a, b) => DIFFICULTY_ORDER[a.difficulty] - DIFFICULTY_ORDER[b.difficulty])
  if (sort === 'xp') copy.sort((a, b) => b.baseXp - a.baseXp)
  return copy
}

/** The next stages of the course (docs/design/prototype): shown, closed, until the API lists them. */
const UPCOMING_STAGES = [
  {
    position: 2,
    name: 'Core Python',
    topics: [
      { name: 'Files', description: 'Read and write text files' },
      { name: 'Errors', description: 'try, except and your own exceptions' },
      { name: 'Classes', description: 'Objects, methods, inheritance' },
      { name: 'Modules', description: 'Split code, import, the standard library' },
    ],
  },
  {
    position: 3,
    name: 'Algorithms',
    topics: [
      { name: 'Searching', description: 'Linear and binary search' },
      { name: 'Sorting', description: 'From bubble sort to merge sort' },
      { name: 'Recursion', description: 'Functions that call themselves' },
      { name: 'Two pointers', description: 'Walk a list from both ends' },
    ],
  },
]

/** The stages of the API, plus the closed ones of the course that the API does not have yet. */
export function withUpcomingStages(stages: readonly CatalogStage[]): CatalogStage[] {
  const language = stages[0]?.language ?? 'python'
  const upcoming = UPCOMING_STAGES.filter((next) => !stages.some((stage) => stage.position === next.position)).map(
    (next): CatalogStage => ({
      id: `upcoming-${next.position}`,
      name: next.name,
      position: next.position,
      language,
      sectors: [],
      missions: [],
      upcoming: next.topics,
    }),
  )
  return [...stages, ...upcoming].sort((a, b) => a.position - b.position)
}

/**
 * The mission of the day: one of the open missions, picked by the date, so everyone sees the same one all day.
 * The API has no daily mission yet, so this is only a suggestion (it gives the normal Stardust).
 */
export function dailyMission(missions: readonly Mission[], now: Date): Mission | undefined {
  const open = missions.filter((mission) => !mission.locked)
  if (open.length === 0) return undefined
  const day = Math.floor(Date.UTC(now.getFullYear(), now.getMonth(), now.getDate()) / 86_400_000)
  return open[day % open.length]
}

/** Whole hours until the next midnight, at least 1: the "Resets in 9 h" of the daily mission. */
export function hoursUntilReset(now: Date): number {
  const midnight = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1)
  return Math.max(1, Math.ceil((midnight.getTime() - now.getTime()) / 3_600_000))
}
