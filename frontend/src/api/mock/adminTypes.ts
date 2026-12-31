// The shapes the admin pages expect from the APIs of #42 (curriculum, problems) and #43 (users).
// A proposal until those exist: then the generated types replace this file.
import type { ProblemResponseDifficulty, SubmissionResponseStatus, SubmissionTestResult } from '../generated/client/model'

export type Difficulty = ProblemResponseDifficulty
export type ProblemStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED'
export type UserStatus = 'ACTIVE' | 'BLOCKED'

export interface Page<T> {
  items: T[]
  page: number
  size: number
  totalItems: number
  totalPages: number
}

export interface AdminUser {
  id: string
  displayName: string
  email: string
  role: 'USER' | 'ADMIN'
  status: UserStatus
  level: number
  xp: number
  currentStreak: number
  solvedCount: number
}

export interface AdminUserDetails extends AdminUser {
  block: { reason: string; note: string | null; by: string; at: string } | null
  stages: {
    position: number
    name: string
    isOpen: boolean
    solved: Record<Difficulty, number>
    total: Record<Difficulty, number>
  }[]
  /** Codes of the earned badges (KD-01 to KD-06). */
  badges: string[]
  recentSubmissions: { id: string; problemTitle: string; status: SubmissionResponseStatus; submittedAt: string }[]
}

export interface AdminUserSummary {
  accounts: number
  activeToday: number
  blocked: number
  admins: number
}

export type CurriculumKind = 'language' | 'stage' | 'sector'

export interface AdminSector {
  id: string
  name: string
  isArchived: boolean
  problemCounts: Record<Difficulty, number>
  /** The first free position for a new problem. */
  nextPosition: number
}

export interface AdminStage {
  id: string
  name: string
  status: 'DRAFT' | 'LIVE' | 'ARCHIVED'
  sectors: AdminSector[]
}

/** Languages, stages and sectors come in the order they are shown. */
export interface AdminLanguage {
  id: string
  name: string
  isEnabled: boolean
  isArchived: boolean
  stages: AdminStage[]
}

export interface ProblemTest {
  /** null while the admin has not written them yet. */
  args: unknown[] | null
  /** undefined while it is not written yet: null is a real value (None in Python). */
  expected?: unknown
  description: string
}

export interface ProblemContent {
  title: string
  slug: string | null
  sectorId: string
  position: number
  difficulty: Difficulty
  statementMarkdown: string
  parameterSignature: string
  tests: ProblemTest[]
  hints: string[]
  starterCode: string
  referenceSolution: string
}

export interface AdminProblemSummary {
  id: string
  title: string
  slug: string | null
  sectorId: string
  position: number
  difficulty: Difficulty
  status: ProblemStatus
  isReferenceValidated: boolean
  /** A published problem with saved changes that learners do not see yet. */
  hasDraftChanges: boolean
  testCount: number
  solveCount: number
}

export interface AdminProblem extends AdminProblemSummary {
  /** The draft when there is one, else the published content. */
  content: ProblemContent
}

export interface AdminProblemCounts {
  all: number
  published: number
  drafts: number
  archived: number
}

export interface DryRun {
  results: SubmissionTestResult[]
}

export interface ListParams<Status> {
  search?: string
  status?: Status
  page?: number
  size?: number
}
