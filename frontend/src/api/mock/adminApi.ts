// shortcut: the admin pages work on sample data kept in memory, until the APIs of #42 and #43 exist.
// Then the pages import the generated functions instead, and the folder `mock` is deleted.
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { SLUG_PATTERN, publishChecks, toForm } from '../../pages/admin/problemForm'
import type { SubmissionTestResult } from '../generated/client/model'
import {
  sampleLanguages,
  sampleProblems,
  sampleUsers,
  type StoredLanguage,
  type StoredProblem,
  type StoredUser,
} from './adminData'
import type {
  AdminLanguage,
  AdminProblem,
  AdminProblemCounts,
  AdminProblemSummary,
  AdminUser,
  AdminUserDetails,
  AdminUserSummary,
  CurriculumKind,
  Difficulty,
  DryRun,
  ListParams,
  Page,
  ProblemContent,
  ProblemStatus,
  UserStatus,
} from './adminTypes'

let users: StoredUser[]
let languages: StoredLanguage[]
let problems: StoredProblem[]

/** Back to the sample data (also used between tests). */
export function resetMockData() {
  users = sampleUsers()
  languages = sampleLanguages()
  problems = sampleProblems()
}
resetMockData()

const DELAY = import.meta.env.MODE === 'test' ? 0 : 250

/** Answers like a server: later, and with a copy, so a page never changes the data by accident. */
async function answer<T>(work: () => T): Promise<T> {
  await new Promise((resolve) => setTimeout(resolve, DELAY))
  return structuredClone(work())
}

/** Refuses like our API: an axios error with a ProblemDetail inside. */
function refuse(status: 400 | 404 | 409, detail: string): never {
  const title = { 400: 'Validation failed', 404: 'Not found', 409: 'Conflict' }[status]
  const config = {} as InternalAxiosRequestConfig
  const data = { title, status, detail }
  throw new AxiosError(title, undefined, config, null, { data, status, statusText: '', headers: {}, config })
}

function paged<T>(items: T[], { page = 0, size = 20 }: { page?: number; size?: number }): Page<T> {
  const totalPages = Math.ceil(items.length / size)
  return { items: items.slice(page * size, (page + 1) * size), page, size, totalItems: items.length, totalPages }
}

const matches = (search: string | undefined, ...texts: (string | null)[]) =>
  texts.join(' ').toLowerCase().includes((search ?? '').trim().toLowerCase())

// ---------- users (#43) ----------

const findUser = (id: string) => users.find((user) => user.id === id) ?? refuse(404, 'This user does not exist.')

function toUser({ block: _block, ...user }: StoredUser): AdminUser {
  return user
}

export const listAdminUsers = (params: ListParams<UserStatus>): Promise<Page<AdminUser>> =>
  answer(() =>
    paged(
      users
        .filter((user) => !params.status || user.status === params.status)
        .filter((user) => matches(params.search, user.displayName, user.email))
        .map(toUser),
      params,
    ),
  )

export const getAdminUserSummary = (): Promise<AdminUserSummary> =>
  answer(() => ({
    accounts: users.length,
    activeToday: users.filter((user) => user.currentStreak > 0).length,
    blocked: users.filter((user) => user.status === 'BLOCKED').length,
    admins: users.filter((user) => user.role === 'ADMIN').length,
  }))

export const getAdminUser = (id: string): Promise<AdminUserDetails> =>
  answer(() => {
    const user = findUser(id)
    const EASY = Math.min(user.solvedCount, 14)
    const MEDIUM = Math.min(Math.max(user.solvedCount - 14, 0), 7)
    const HARD = Math.max(user.solvedCount - 21, 0)
    const earned = [user.solvedCount > 0, EASY >= 10, user.currentStreak >= 7, user.solvedCount >= 8, MEDIUM >= 1, HARD >= 4]
    const submission = (days: number, problemTitle: string, status: 'ACCEPTED' | 'WRONG_ANSWER' | 'RUNTIME_ERROR') => ({
      id: problemTitle,
      problemTitle,
      status,
      submittedAt: new Date(Date.now() - days * 86_400_000).toISOString(),
    })
    return {
      ...user,
      stages: [
        { position: 1, name: 'Foundations', isOpen: true, solved: { EASY, MEDIUM, HARD }, total: { EASY: 14, MEDIUM: 7, HARD: 4 } },
        {
          position: 2,
          name: 'Core Python',
          isOpen: user.solvedCount >= 25,
          solved: { EASY: 0, MEDIUM: 0, HARD: 0 },
          total: { EASY: 0, MEDIUM: 0, HARD: 0 },
        },
      ],
      badges: earned.flatMap((has, index) => (has ? [`KD-0${index + 1}`] : [])),
      recentSubmissions: [
        submission(0.1, 'Sum of even numbers', 'WRONG_ANSWER'),
        submission(1, 'Sum from 1 to n', 'ACCEPTED'),
        submission(4, 'Count the positive numbers', 'ACCEPTED'),
        submission(5, 'Remove duplicates', 'RUNTIME_ERROR'),
      ],
    }
  })

function keepAnAdmin(user: StoredUser, action: string) {
  const others = users.filter((other) => other !== user && other.role === 'ADMIN' && other.status === 'ACTIVE')
  if (user.role === 'ADMIN' && others.length === 0) refuse(409, `The last active admin cannot be ${action}.`)
}

export const blockUser = (id: string, { reason, note }: { reason: string; note?: string }): Promise<void> =>
  answer(() => {
    const user = findUser(id)
    if (!reason.trim()) refuse(400, 'Choose a reason.')
    keepAnAdmin(user, 'blocked')
    user.status = 'BLOCKED'
    user.block = { reason, note: note?.trim() || null, by: 'you', at: new Date().toISOString() }
  })

export const unblockUser = (id: string): Promise<void> =>
  answer(() => {
    Object.assign(findUser(id), { status: 'ACTIVE', block: null })
  })

export const updateUserRole = (id: string, role: AdminUser['role']): Promise<void> =>
  answer(() => {
    const user = findUser(id)
    if (role === 'USER') keepAnAdmin(user, 'demoted')
    user.role = role
  })

// ---------- curriculum (#42) ----------

/** What is edited now: the draft when there is one. */
const currentOf = (problem: StoredProblem) => (problem.draft ?? problem.published)!
const allStages = () => languages.flatMap((language) => language.stages)
const allSectors = () => allStages().flatMap((stage) => stage.sectors)

export const getAdminCurriculum = (): Promise<AdminLanguage[]> =>
  answer(() =>
    languages.map((language) => ({
      ...language,
      stages: language.stages.map((stage) => ({
        ...stage,
        sectors: stage.sectors.map((sector) => {
          const inside = problems.map((problem) => ({ ...problem, ...currentOf(problem).content })).filter((p) => p.sectorId === sector.id)
          const count = (difficulty: Difficulty) =>
            inside.filter((p) => p.difficulty === difficulty && p.status !== 'ARCHIVED').length
          return {
            ...sector,
            problemCounts: { EASY: count('EASY'), MEDIUM: count('MEDIUM'), HARD: count('HARD') },
            nextPosition: Math.max(0, ...inside.map((p) => p.position)) + 1,
          }
        }),
      })),
    })),
  )

type Item = StoredLanguage | StoredLanguage['stages'][number] | ReturnType<typeof allSectors>[number]

/** The list that holds an item: an item is moved among its neighbours. */
function findItem(kind: CurriculumKind, id: string): { siblings: Item[]; index: number; item: Item } {
  const lists: Item[][] =
    kind === 'language'
      ? [languages]
      : kind === 'stage'
        ? languages.map((language) => language.stages)
        : allStages().map((stage) => stage.sectors)
  const siblings = lists.find((list) => list.some((item) => item.id === id)) ?? refuse(404, `This ${kind} does not exist.`)
  const index = siblings.findIndex((item) => item.id === id)
  return { siblings, index, item: siblings[index] }
}

function checkName(name: string, siblings: Item[], self?: Item) {
  if (!name.trim()) refuse(400, 'Write a name.')
  if (siblings.some((item) => item !== self && item.name.toLowerCase() === name.trim().toLowerCase())) {
    refuse(409, `"${name.trim()}" already exists here.`)
  }
}

/** `parentId`: the language of a stage, the stage of a sector. */
export const createCurriculumItem = (kind: CurriculumKind, name: string, parentId?: string): Promise<void> =>
  answer(() => {
    const id = crypto.randomUUID()
    const base = { id, name: name.trim() }
    if (kind === 'language') {
      checkName(name, languages)
      languages.push({ ...base, isEnabled: false, isArchived: false, stages: [] })
    } else if (kind === 'stage') {
      const { stages } = languages.find((language) => language.id === parentId) ?? refuse(404, 'This language does not exist.')
      checkName(name, stages)
      stages.push({ ...base, status: 'DRAFT', sectors: [] })
    } else {
      const { sectors } = allStages().find((stage) => stage.id === parentId) ?? refuse(404, 'This stage does not exist.')
      checkName(name, sectors)
      sectors.push({ ...base, isArchived: false })
    }
  })

export const renameCurriculumItem = (kind: CurriculumKind, id: string, name: string): Promise<void> =>
  answer(() => {
    const { siblings, item } = findItem(kind, id)
    checkName(name, siblings, item)
    item.name = name.trim()
  })

export const moveCurriculumItem = (kind: CurriculumKind, id: string, by: -1 | 1): Promise<void> =>
  answer(() => {
    const { siblings, index, item } = findItem(kind, id)
    if (!siblings[index + by]) return
    siblings[index] = siblings[index + by]
    siblings[index + by] = item
  })

export const archiveCurriculumItem = (kind: CurriculumKind, id: string, isArchived: boolean): Promise<void> =>
  answer(() => {
    const { item } = findItem(kind, id)
    if ('status' in item) item.status = isArchived ? 'ARCHIVED' : 'DRAFT'
    else item.isArchived = isArchived
  })

export const openStage = (id: string): Promise<void> =>
  answer(() => {
    const stage = allStages().find((item) => item.id === id) ?? refuse(404, 'This stage does not exist.')
    const sectorIds = stage.sectors.filter((sector) => !sector.isArchived).map((sector) => sector.id)
    const hasProblems = problems.some(
      (problem) => problem.status === 'PUBLISHED' && sectorIds.includes(problem.published!.content.sectorId),
    )
    if (!hasProblems) refuse(409, 'Add published problems before this stage can go live.')
    stage.status = 'LIVE'
  })

// ---------- problems (#42) ----------

const findProblem = (id: string) =>
  problems.find((problem) => problem.id === id) ?? refuse(404, 'This problem does not exist.')

/** The list shows what learners see; a problem that was never published shows its draft. */
function toSummary(problem: StoredProblem): AdminProblemSummary {
  const { content, isValidated } = (problem.published ?? problem.draft)!
  const { title, slug, sectorId, position, difficulty, tests } = content
  return {
    id: problem.id,
    status: problem.status,
    solveCount: problem.solveCount,
    title,
    slug,
    sectorId,
    position,
    difficulty,
    isReferenceValidated: isValidated,
    hasDraftChanges: problem.published !== null && problem.draft !== null,
    testCount: tests.length,
  }
}

const toProblem = (problem: StoredProblem): AdminProblem => ({
  ...toSummary(problem),
  isReferenceValidated: currentOf(problem).isValidated,
  content: currentOf(problem).content,
})

export const listAdminProblems = (params: ListParams<ProblemStatus>): Promise<Page<AdminProblemSummary>> =>
  answer(() => {
    const sectorNames = new Map(allSectors().map((sector) => [sector.id, sector.name]))
    return paged(
      problems
        .map(toSummary)
        .filter((problem) => !params.status || problem.status === params.status)
        .filter((problem) => matches(params.search, problem.title, problem.slug, sectorNames.get(problem.sectorId) ?? '')),
      params,
    )
  })

export const getAdminProblemCounts = (): Promise<AdminProblemCounts> =>
  answer(() => {
    const count = (status: ProblemStatus) => problems.filter((problem) => problem.status === status).length
    return { all: problems.length, published: count('PUBLISHED'), drafts: count('DRAFT'), archived: count('ARCHIVED') }
  })

export const getAdminProblem = (id: string): Promise<AdminProblem> => answer(() => toProblem(findProblem(id)))

function checkContent(content: ProblemContent, self?: StoredProblem) {
  if (content.slug && !SLUG_PATTERN.test(content.slug)) refuse(400, 'The slug has only small letters, digits and hyphens.')
  for (const other of problems) {
    if (other === self) continue
    const { slug, sectorId, position, title } = currentOf(other).content
    if (content.slug && slug === content.slug) refuse(409, `The slug "${slug}" is already used by "${title}".`)
    if (sectorId === content.sectorId && position === content.position) {
      refuse(409, `Position ${position} of this sector is already taken by "${title}".`)
    }
  }
}

export const createAdminProblem = (content: ProblemContent): Promise<AdminProblem> =>
  answer(() => {
    checkContent(content)
    const draft = { content: structuredClone(content), isValidated: false }
    const problem: StoredProblem = { id: crypto.randomUUID(), status: 'DRAFT', solveCount: 0, published: null, draft }
    problems.unshift(problem)
    return toProblem(problem)
  })

/** Saves a draft. Learners keep seeing the published content until the next publish. */
export const updateAdminProblem = (id: string, content: ProblemContent): Promise<AdminProblem> =>
  answer(() => {
    const problem = findProblem(id)
    checkContent(content, problem)
    const before = currentOf(problem)
    const checked = ({ tests, referenceSolution }: ProblemContent) => JSON.stringify([tests, referenceSolution])
    const isValidated = before.isValidated && checked(before.content) === checked(content)
    problem.draft = { content: structuredClone(content), isValidated }
    return toProblem(problem)
  })

/** Pretends to grade: it runs no code. The reference solution counts as checked when every test passes. */
export const dryRunAdminProblem = (id: string, code: string): Promise<DryRun> =>
  answer(() => {
    const revision = currentOf(findProblem(id))
    const hasSolve = /^def solve\(/m.test(code)
    const results = revision.content.tests.map(({ args, expected, description }, i): SubmissionTestResult => {
      const isComplete = args !== null && expected !== undefined
      const message = !hasSolve ? "name 'solve' is not defined" : !isComplete ? 'This test has no args or no expected value' : null
      return {
        index: i + 1,
        status: message ? 'RUNTIME_ERROR' : 'PASSED',
        description,
        ...(message && { error: { type: hasSolve ? 'InvalidTest' : 'NameError', message } }),
      }
    })
    if (code === revision.content.referenceSolution) {
      revision.isValidated = results.length > 0 && results.every((result) => result.status === 'PASSED')
    }
    return { results }
  })

/** Publishes the draft, or puts an archived problem back. */
export const publishAdminProblem = (id: string): Promise<AdminProblem> =>
  answer(() => {
    const problem = findProblem(id)
    const { content, isValidated } = currentOf(problem)
    const missing = publishChecks(toForm(content), isValidated).filter((check) => !check.isDone)
    if (missing.length > 0) refuse(409, `Not ready to publish: ${missing.map((check) => check.label).join('; ')}.`)
    problem.published = currentOf(problem)
    problem.draft = null
    problem.status = 'PUBLISHED'
    return toProblem(problem)
  })

export const archiveAdminProblem = (id: string): Promise<AdminProblem> =>
  answer(() => {
    const problem = findProblem(id)
    if (problem.status !== 'PUBLISHED') refuse(409, 'Only a published problem can be archived.')
    problem.status = 'ARCHIVED'
    return toProblem(problem)
  })
