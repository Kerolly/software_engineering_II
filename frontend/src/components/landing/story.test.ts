import { describe, expect, it } from 'vitest'
import { highlightPython } from './highlightPython'
import { STORY_SOLUTION, STORY_TESTS } from './landingData'
import { storyState } from './storyProgress'
import { sectionProgress } from './useScrollProgress'

describe('storyState', () => {
  it('starts on step 1 with no code and no passed tests', () => {
    expect(storyState(0)).toMatchObject({ step: 0, typed: 0, passed: 0 })
  })

  it('changes step at 28% and 60% of the scroll', () => {
    expect(storyState(0.27).step).toBe(0)
    expect(storyState(0.28).step).toBe(1)
    expect(storyState(0.59).step).toBe(1)
    expect(storyState(0.6).step).toBe(2)
  })

  it('types the code during step 2 and never loses characters while scrolling down', () => {
    let previous = 0
    for (let p = 0; p <= 1; p += 0.01) {
      const { typed } = storyState(p)
      expect(typed).toBeGreaterThanOrEqual(previous)
      previous = typed
    }
    expect(storyState(0.45).typed).toBeGreaterThan(0)
    expect(storyState(0.45).typed).toBeLessThan(STORY_SOLUTION.length)
  })

  it('shows the whole solution and all tests passed at the end', () => {
    expect(storyState(1)).toMatchObject({ step: 2, typed: STORY_SOLUTION.length, passed: STORY_TESTS.length })
  })

  it('keeps the tests unpassed at the start of step 3', () => {
    expect(storyState(0.6).passed).toBe(0)
  })

  it('clamps progress outside 0 to 1', () => {
    expect(storyState(-3)).toEqual(storyState(0))
    expect(storyState(7)).toEqual(storyState(1))
  })

  it('fills each progress bar in turn', () => {
    expect(storyState(0.14).bars).toEqual([0.5, 0, 0])
    expect(storyState(1).bars).toEqual([1, 1, 1])
  })
})

describe('sectionProgress', () => {
  it('wide screen: 0 before the section, 1 after the sticky part', () => {
    expect(sectionProgress({ top: 100, height: 2500 }, 800, 1440)).toBe(0)
    expect(sectionProgress({ top: -850, height: 2500 }, 800, 1440)).toBeCloseTo(0.5)
    expect(sectionProgress({ top: -5000, height: 2500 }, 800, 1440)).toBe(1)
  })

  it('narrow screen: follows the section crossing the viewport', () => {
    expect(sectionProgress({ top: 900, height: 600 }, 800, 400)).toBe(0)
    expect(sectionProgress({ top: -2000, height: 600 }, 800, 400)).toBe(1)
    const middle = sectionProgress({ top: 200, height: 600 }, 800, 400)
    expect(middle).toBeGreaterThan(0)
    expect(middle).toBeLessThan(1)
  })
})

describe('highlightPython', () => {
  it('marks keywords, functions and numbers', () => {
    const tokens = highlightPython('def solve(numbers):\n    total = 0')
    expect(tokens).toContainEqual({ text: 'def', kind: 'keyword' })
    expect(tokens).toContainEqual({ text: 'solve', kind: 'function' })
    expect(tokens).toContainEqual({ text: '0', kind: 'number' })
  })

  it('does not lose or change any text, even for half-typed code', () => {
    for (const code of [STORY_SOLUTION, STORY_SOLUTION.slice(0, 31), 'ret', '']) {
      expect(highlightPython(code).map((t) => t.text).join('')).toBe(code)
    }
  })

  it('does not colour a keyword inside a longer word', () => {
    const tokens = highlightPython('index = 1')
    expect(tokens.some((t) => t.kind === 'keyword')).toBe(false)
  })
})
