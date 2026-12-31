import { describe, expect, it } from 'vitest'
import { translateUnlock } from './unlock'

const t = (text: string) => ({ Foundations: 'Fundamente' })[text] ?? text

describe('translateUnlock', () => {
  it('keeps the English message in English', () => {
    expect(translateUnlock('Solve 1 more Easy problem to unlock.', 'en', t)).toBe('Solve 1 more Easy problem to unlock.')
  })

  it('translates the messages about the difficulty, with the right singular and plural', () => {
    expect(translateUnlock('Solve 1 more Easy problem to unlock.', 'ro', t)).toBe('Rezolvă încă 1 problemă ușoară ca să deblochezi.')
    expect(translateUnlock('Solve 5 more Medium problems to unlock.', 'ro', t)).toBe('Rezolvă încă 5 probleme medii ca să deblochezi.')
    expect(translateUnlock('Solve 3 more Easy problems to unlock.', 'ro', t)).toBe('Rezolvă încă 3 probleme ușoare ca să deblochezi.')
  })

  it('translates the messages about a stage, and the name of the stage', () => {
    expect(translateUnlock('Solve 16 more problems in Foundations to unlock.', 'ro', t)).toBe('Rezolvă încă 16 probleme în Fundamente ca să deblochezi.')
    expect(translateUnlock('Unlock Foundations first.', 'ro', t)).toBe('Deblochează mai întâi Fundamente.')
  })

  it('leaves an unknown message as it is', () => {
    expect(translateUnlock('Something else.', 'ro', t)).toBe('Something else.')
  })
})
