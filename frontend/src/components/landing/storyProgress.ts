import { STORY_SOLUTION, STORY_TESTS } from './landingData'

export const clamp = (value: number, min: number, max: number) => Math.min(max, Math.max(min, value))

/** Where each of the three steps starts, as a share of the scroll through the section. */
const STEP_STARTS = [0, 0.28, 0.6] as const
const STEP_ENDS = [0.28, 0.6, 1] as const

export interface StoryState {
  /** 0, 1 or 2: the step that is shown. */
  step: 0 | 1 | 2
  /** How many characters of the solution are typed so far. */
  typed: number
  /** How many tests have passed so far. */
  passed: number
  /** How full each of the three progress bars is, from 0 to 1. */
  bars: [number, number, number]
}

/**
 * Turns the scroll progress (0 to 1) into what the picture shows: the current step,
 * the typed code and the passed tests. Pure, so it is easy to test.
 */
export function storyState(progress: number): StoryState {
  const p = clamp(progress, 0, 1)
  const step = p < STEP_STARTS[1] ? 0 : p < STEP_STARTS[2] ? 1 : 2
  const length = STORY_SOLUTION.length

  const typed = step === 0 ? 0 : step === 1 ? Math.round(length * clamp((p - 0.29) / 0.27, 0, 1)) : length
  const passed = step < 2 ? 0 : Math.min(STORY_TESTS.length, Math.floor(clamp((p - 0.62) / 0.26, 0, 1) * 5))
  const bar = (i: 0 | 1 | 2) => clamp((p - STEP_STARTS[i]) / (STEP_ENDS[i] - STEP_STARTS[i]), 0, 1)

  return { step, typed, passed, bars: [bar(0), bar(1), bar(2)] }
}
