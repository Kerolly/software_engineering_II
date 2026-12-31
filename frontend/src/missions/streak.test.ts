import { describe, expect, it } from 'vitest'
import { currentWeek, dayKey, lastFourWeeks } from './streak'

const wednesday = new Date(2026, 10, 25, 14, 30)
const activity = [
  { day: '2026-11-23', acceptedCount: 2 },
  { day: '2026-11-24', acceptedCount: 0, freezeUsed: true },
  { day: '2026-11-25', acceptedCount: 1 },
  { day: '2026-11-20', acceptedCount: 0 },
]

describe('streak days', () => {
  it('formats a local date', () => {
    expect(dayKey(wednesday)).toBe('2026-11-25')
  })

  it('shows the week from Monday to Sunday and marks today and the days to come', () => {
    const week = currentWeek(wednesday, activity)

    expect(week.map((day) => day.key)).toEqual([
      '2026-11-23', '2026-11-24', '2026-11-25', '2026-11-26', '2026-11-27', '2026-11-28', '2026-11-29',
    ])
    expect(week.map((day) => day.active)).toEqual([true, true, true, false, false, false, false])
    expect(week[2].today).toBe(true)
    expect(week.map((day) => day.future)).toEqual([false, false, false, true, true, true, true])
  })

  it('counts a day covered by the streak freeze', () => {
    expect(currentWeek(wednesday, activity)[1].active).toBe(true)
  })

  it('treats a Sunday as the end of its week', () => {
    const sunday = new Date(2026, 10, 29)
    expect(currentWeek(sunday, [])[6].today).toBe(true)
    expect(currentWeek(sunday, [])[0].key).toBe('2026-11-23')
  })

  it('shows 28 days ending today', () => {
    const strip = lastFourWeeks(wednesday, activity)

    expect(strip).toHaveLength(28)
    expect(strip[0].key).toBe('2026-10-29')
    expect(strip[27].today).toBe(true)
    expect(strip.filter((day) => day.active)).toHaveLength(3)
  })
})
