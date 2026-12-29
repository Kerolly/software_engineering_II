import { describe, expect, it } from 'vitest'
import type { ProblemContent } from '../../api/mock/adminTypes'
import { checkJson, emptyForm, publishChecks, toContent, toForm, toSlug } from './problemForm'

const content: ProblemContent = {
  title: 'Sum',
  slug: 'sum',
  sectorId: 's',
  position: 1,
  difficulty: 'EASY',
  statementMarkdown: 'Add them.',
  parameterSignature: 'a, b',
  tests: [
    { args: [[1, 2], { a: [] }], expected: 'a,\n[ b', description: 'text with layout inside' },
    { args: [], expected: null, description: 'None is a value' },
    { args: null, expected: undefined, description: 'not finished' },
  ],
  hints: ['One'],
  starterCode: '',
  referenceSolution: '',
}

describe('problem form', () => {
  it('gives back the same content, with the JSON on one line', () => {
    const form = toForm(content)
    expect(form.tests[0].args).toBe('[[1, 2], {"a": []}]')
    expect(form.tests[1].expected).toBe('null')
    expect(form.tests[2]).toMatchObject({ args: '', expected: '' })
    expect(toContent(form)).toEqual(content)
  })

  it('leaves out empty rows, and refuses JSON it cannot keep', () => {
    const form = { ...emptyForm('s', 1), hints: ['', ' '] }
    expect(toContent(form)).toMatchObject({ tests: [], hints: [], slug: null })
    expect(toContent({ ...form, tests: [{ args: '[True]', expected: '1', description: '' }] })).toBeNull()
  })

  it('explains what is wrong with a value', () => {
    expect(checkJson('', true)).toBeNull()
    expect(checkJson('[1]', true)).toBeNull()
    expect(checkJson('1', true)).toMatch(/list of arguments/)
    expect(checkJson('True', false)).toMatch(/Not valid JSON/)
    expect(checkJson('[12345678901234567890]', false)).toMatch(/too large/)
  })

  it('is ready only when every rule holds', () => {
    const ready = { ...toForm(content), tests: Array(3).fill({ args: '[1]', expected: '1', description: 'x' }) }
    const missing = (form: typeof ready, isValidated = true) =>
      publishChecks(form, isValidated).flatMap((check, index) => (check.isDone ? [] : [index]))
    expect(missing(ready)).toEqual([])
    expect(missing(ready, false)).toEqual([4])
    expect(missing({ ...ready, slug: 'Not a slug' })).toEqual([0])
    expect(missing({ ...ready, tests: ready.tests.slice(1) })).toEqual([2])
    expect(missing({ ...ready, tests: [...ready.tests, { args: '[1]', expected: '1', description: '' }] })).toEqual([2])
    expect(missing({ ...ready, hints: [''] })).toEqual([3])
  })

  it('makes a slug from a title', () => {
    expect(toSlug('  Numără cifrele! ')).toBe('numara-cifrele')
  })
})
