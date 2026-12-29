import type { ProblemContent, ProblemTest } from '../../api/mock/adminTypes'

export const SLUG_PATTERN = /^[a-z0-9]+(-[a-z0-9]+)*$/

/** What the editor holds: the tests are the text of the JSON, as typed. */
export interface ProblemForm extends Omit<ProblemContent, 'slug' | 'tests'> {
  slug: string
  tests: { args: string; expected: string; description: string }[]
}

export const emptyForm = (sectorId: string, position: number): ProblemForm => ({
  title: '',
  slug: '',
  sectorId,
  position,
  difficulty: 'EASY',
  statementMarkdown: '',
  parameterSignature: '',
  tests: [{ args: '', expected: '', description: '' }],
  hints: [''],
  starterCode: 'def solve():\n    # your code here\n    pass',
  referenceSolution: '',
})

/** JSON on one line, with a space after each comma, as Python prints it. */
function toText(value: unknown): string {
  if (value === undefined) return ''
  // A line break inside a string is escaped, so the real ones are only layout.
  return JSON.stringify(value, null, 1)
    .replace(/([[{])\n\s*/g, '$1')
    .replace(/,\n\s*/g, ', ')
    .replace(/\n\s*([\]}])/g, '$1')
}

export const toForm = (content: ProblemContent): ProblemForm => ({
  ...content,
  slug: content.slug ?? '',
  tests: content.tests.map(({ args, expected, description }) => ({
    args: args === null ? '' : toText(args),
    expected: toText(expected),
    description,
  })),
})

const hasUnsafeNumber = (value: unknown): boolean =>
  typeof value === 'number'
    ? Number.isInteger(value) && !Number.isSafeInteger(value)
    : typeof value === 'object' && value !== null && Object.values(value).some(hasUnsafeNumber)

/** What is wrong with the text of a test value. Empty text is not wrong, only not finished. */
export function checkJson(text: string, isArgs: boolean): string | null {
  if (!text.trim()) return null
  let value: unknown
  try {
    value = JSON.parse(text)
  } catch {
    return 'Not valid JSON. Booleans are true and false, strings use double quotes.'
  }
  if (isArgs && !Array.isArray(value)) return 'args must be a list of arguments, for example [[1, 2]].'
  // JavaScript would round it, and the test would silently check another number.
  if (hasUnsafeNumber(value)) return 'This number is too large to be kept exactly.'
  return null
}

/** A row with nothing in it: it is not saved, so it has no result either. */
export const isBlank = (test: ProblemForm['tests'][number]) => !test.args.trim() && !test.expected.trim() && !test.description.trim()

/** The content to send, or null when a test is not valid JSON. Empty tests and hints are left out. */
export function toContent(form: ProblemForm): ProblemContent | null {
  if (form.tests.some((test) => checkJson(test.args, true) || checkJson(test.expected, false))) return null
  return {
    ...form,
    title: form.title.trim(),
    slug: form.slug.trim() || null,
    hints: form.hints.filter((hint) => hint.trim()),
    tests: form.tests
      .filter((test) => !isBlank(test))
      .map(
        ({ args, expected, description }): ProblemTest => ({
          args: args.trim() ? JSON.parse(args) : null,
          expected: expected.trim() ? JSON.parse(expected) : undefined,
          description: description.trim(),
        }),
      ),
  }
}

export function toSlug(title: string): string {
  return title
    .toLowerCase()
    .normalize('NFKD')
    .replace(/\p{M}/gu, '')
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-|-$/g, '')
}

/** The "Ready to publish?" list. The API checks the same rules again. */
export function publishChecks(form: ProblemForm, isReferenceValidated: boolean, maxHints = 3) {
  const tests = form.tests.filter((test) => !isBlank(test))
  const hints = form.hints.filter((hint) => hint.trim())
  const isComplete = (test: ProblemForm['tests'][number]) =>
    test.args.trim() && test.expected.trim() && test.description.trim() && !checkJson(test.args, true) && !checkJson(test.expected, false)
  return [
    { label: 'Title and slug', isDone: form.title.trim() !== '' && SLUG_PATTERN.test(form.slug) },
    { label: 'Statement', isDone: form.statementMarkdown.trim() !== '' },
    { label: 'At least 3 tests, all valid JSON, each with a description', isDone: tests.length >= 3 && tests.every(isComplete) },
    { label: `Hints: 1 to ${maxHints}`, isDone: hints.length >= 1 && hints.length <= maxHints },
    { label: 'Reference solution passes every test', isDone: isReferenceValidated },
  ]
}
