import { describe, expect, it } from 'vitest'
import type { AdminSettingsResponse } from '../../api/generated/client/model'
import { applyChange, NO_EDITS, planChanges } from './settingsForm'

const RANKS = { cadet: 0, pilot: 30, navigator: 80, engineer: 150, captain: 250, commander: 400 }

function config(ranks: Record<string, number> = RANKS): AdminSettingsResponse {
  return {
    settings: Object.entries(ranks).map(([name, value]) => ({
      key: `${name}TotalXp`,
      group: 'RANKS',
      value,
      minValue: 0,
      maxValue: null,
    })),
    badges: [{ code: 'KD-01', threshold: 1, enabled: true }],
  }
}
const numbers = (ranks: Record<string, number>) =>
  Object.fromEntries(Object.entries(ranks).map(([name, value]) => [`${name}TotalXp`, String(value)]))

describe('planChanges', () => {
  it.each([
    ['raised together', { pilot: 100, navigator: 200, engineer: 300, captain: 450, commander: 500 }],
    ['lowered together', { pilot: 5, navigator: 10, engineer: 15, captain: 20, commander: 25 }],
    ['moved in both directions', { pilot: 70, navigator: 75, engineer: 240, captain: 245, commander: 246 }],
  ])('keeps the ranks increasing after every single save when they are %s', (_name, target) => {
    let data = config()
    const { changes, errors } = planChanges(data, { ...NO_EDITS, numbers: numbers(target) })

    expect(errors).toEqual({})
    for (const change of changes) {
      data = applyChange(data, change)
      const values = data.settings!.map((setting) => setting.value!)
      expect(values).toEqual([...new Set(values)].sort((a, b) => a - b))
    }
    expect(data).toEqual(config({ cadet: 0, ...target }))
  })

  it('refuses ranks that do not increase, text that is not a whole number and values out of range', () => {
    const edits = (id: string, text: string) => planChanges(config(), { ...NO_EDITS, numbers: { [id]: text } }).errors

    expect(edits('pilotTotalXp', '80')).toEqual({ navigatorTotalXp: 'Must be more than Pilot.' })
    expect(edits('pilotTotalXp', '')).toEqual({ pilotTotalXp: 'Enter a whole number.' })
    expect(edits('pilotTotalXp', '1.5')).toEqual({ pilotTotalXp: 'Enter a whole number.' })
    expect(edits('KD-01', '0')).toEqual({ 'KD-01': 'Allowed: 1 or more.' })
  })

  it('sends only what changed', () => {
    expect(planChanges(config(), { numbers: { pilotTotalXp: '30' }, switches: { 'KD-01': true } }).isDirty).toBe(false)
    expect(planChanges(config(), { numbers: {}, switches: { 'KD-01': false } }).changes).toEqual([
      { id: 'KD-01', kind: 'badge', enabled: false },
    ])
  })
})
