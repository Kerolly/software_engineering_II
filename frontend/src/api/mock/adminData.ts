// Sample data of the admin pages, from the prototype (docs/design/prototype/index.html).
import type { AdminLanguage, AdminUser, AdminUserDetails, Difficulty, ProblemContent, ProblemStatus } from './adminTypes'

export type StoredUser = AdminUser & Pick<AdminUserDetails, 'block'>

export interface StoredProblem {
  id: string
  status: ProblemStatus
  solveCount: number
  published: { content: ProblemContent; isValidated: boolean } | null
  draft: { content: ProblemContent; isValidated: boolean } | null
}

type StoredSector = { id: string; name: string; isArchived: boolean }
type StoredStage = Omit<AdminLanguage['stages'][number], 'sectors'> & { sectors: StoredSector[] }
export type StoredLanguage = Omit<AdminLanguage, 'stages'> & { stages: StoredStage[] }

const user = (
  displayName: string,
  email: string,
  [level, xp, currentStreak, solvedCount]: number[],
  more: Partial<StoredUser> = {},
): StoredUser => ({
  id: `user-${displayName}`,
  displayName,
  email: `${email}@kodeling.dev`,
  role: 'USER',
  status: 'ACTIVE',
  level,
  xp,
  currentStreak,
  solvedCount,
  block: null,
  ...more,
})

export const sampleUsers = (): StoredUser[] => [
  user('AstralCoder', 'astral', [3, 90, 12, 9]),
  user('NebulaHunter', 'nebula', [5, 278, 0, 17], {
    status: 'BLOCKED',
    block: {
      reason: 'Submission spamming',
      note: 'About 400 submissions in 10 minutes on Collatz steps.',
      by: 'ZenithAdmin',
      at: '2026-11-22T20:15:00Z',
    },
  }),
  user('ZenithAdmin', 'admin', [6, 440, 45, 25], { role: 'ADMIN' }),
  user('Quasar', 'quasar', [5, 300, 21, 18]),
  user('PixelPilot', 'pixel', [3, 120, 3, 11]),
]

const stage = (id: string, name: string, status: 'LIVE' | 'DRAFT', sectors: string[]): StoredStage => ({
  id,
  name,
  status,
  sectors: sectors.map((sector) => ({ id: `sector-${sector}`, name: sector, isArchived: false })),
})

export const sampleLanguages = (): StoredLanguage[] => [
  {
    id: 'python',
    name: 'Python',
    isEnabled: true,
    isArchived: false,
    stages: [
      stage('stage-1', 'Foundations', 'LIVE', ['Basics', 'Loops', 'Strings', 'Lists', 'Dictionaries', 'Functions']),
      stage('stage-2', 'Core Python', 'DRAFT', ['Files', 'Errors', 'Classes', 'Modules']),
      stage('stage-3', 'Algorithms', 'DRAFT', ['Searching', 'Sorting', 'Recursion', 'Two pointers']),
    ],
  },
  { id: 'javascript', name: 'JavaScript', isEnabled: false, isArchived: false, stages: [] },
  { id: 'cpp', name: 'C++', isEnabled: false, isArchived: false, stages: [] },
]

const SUM_OF_EVENS: Partial<ProblemContent> = {
  statementMarkdown:
    'Write a function `solve(numbers)` that receives a list of integers and returns the **sum of the even ones**.\n\n' +
    'Example: `solve([1, 2, 3, 4])` returns `6`.\n\nConstraints: the list has at most 100 elements.',
  parameterSignature: 'numbers',
  tests: [
    { args: [[1, 2, 3, 4]], expected: 6, description: 'the example from the statement' },
    { args: [[]], expected: 0, description: 'an empty list' },
    { args: [[1, 3, 5]], expected: 0, description: 'no even numbers' },
    { args: [[-2, -4, 3]], expected: -6, description: 'negative even numbers' },
  ],
  hints: [
    'Go through the list with a `for` loop and keep a running total.',
    'A number is even when `number % 2 == 0`.',
    'Add the number to the total only inside `if number % 2 == 0:`.',
  ],
  starterCode: 'def solve(numbers):\n    # your code here\n    pass',
  referenceSolution:
    'def solve(numbers):\n    total = 0\n    for number in numbers:\n        if number % 2 == 0:\n            total += number\n    return total',
}

function problem(
  slug: string,
  title: string,
  [sector, position]: [string, number],
  difficulty: Difficulty,
  status: ProblemStatus,
  testCount: number,
  solveCount: number,
  content: Partial<ProblemContent> = {},
): StoredProblem {
  const revision = {
    isValidated: status !== 'DRAFT',
    content: {
      title,
      slug,
      sectorId: `sector-${sector}`,
      position,
      difficulty,
      statementMarkdown: `Write a function \`solve(value)\` for **${title}**.`,
      parameterSignature: 'value',
      tests: Array.from({ length: testCount }, (_, i) => ({ args: [i + 1], expected: i + 1, description: `test ${i + 1}` })),
      hints: ['Start with the smallest input.'],
      starterCode: 'def solve(value):\n    # your code here\n    pass',
      referenceSolution: 'def solve(value):\n    return value',
      ...content,
    },
  }
  const isDraft = status === 'DRAFT'
  return { id: slug, status, solveCount, published: isDraft ? null : revision, draft: isDraft ? revision : null }
}

export const sampleProblems = (): StoredProblem[] => [
  problem('even-or-odd', 'Even or odd', ['Basics', 1], 'EASY', 'PUBLISHED', 4, 212),
  problem('triangle-type', 'Kind of triangle', ['Basics', 5], 'MEDIUM', 'PUBLISHED', 5, 64),
  problem('sum-of-evens', 'Sum of even numbers', ['Loops', 2], 'EASY', 'PUBLISHED', 4, 171, SUM_OF_EVENS),
  problem('collatz-steps', 'Collatz steps', ['Loops', 4], 'MEDIUM', 'DRAFT', 4, 0),
  problem('run-length-encoding', 'Run-length encoding', ['Strings', 4], 'MEDIUM', 'DRAFT', 5, 0),
  problem('balanced-brackets', 'Balanced brackets', ['Strings', 5], 'HARD', 'PUBLISHED', 6, 19),
  problem('spiral-order', 'Spiral order', ['Lists', 4], 'HARD', 'PUBLISHED', 5, 12),
  problem('group-anagrams', 'Group the anagrams', ['Dictionaries', 4], 'HARD', 'ARCHIVED', 4, 23),
]
