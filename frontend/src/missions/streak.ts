import type { ActivityDay } from '../api/generated/client/model'

export interface DayCell {
  /** `YYYY-MM-DD`. */
  key: string
  /** A solve counted on this day, or the streak freeze covered it. */
  active: boolean
  today: boolean
  future: boolean
  /** Shown as a tooltip, like `Mon, Nov 23`. */
  label: string
}

const pad = (value: number) => String(value).padStart(2, '0')

export function dayKey(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function addDays(date: Date, days: number): Date {
  const next = new Date(date)
  next.setDate(next.getDate() + days)
  return next
}

const label = (date: Date, locale: string) =>
  date.toLocaleDateString(locale, { weekday: 'short', month: 'short', day: 'numeric' })

function cells(days: Date[], today: string, activity: readonly ActivityDay[], locale: string): DayCell[] {
  const active = new Set(
    activity.filter((day) => (day.acceptedCount ?? 0) > 0 || day.freezeUsed).map((day) => day.day ?? ''),
  )
  return days.map((date) => {
    const key = dayKey(date)
    return { key, active: active.has(key), today: key === today, future: key > today, label: label(date, locale) }
  })
}

/** Monday to Sunday of the week that holds `now`. */
export function currentWeek(now: Date, activity: readonly ActivityDay[], locale = 'en-US'): DayCell[] {
  const sinceMonday = (now.getDay() + 6) % 7
  const monday = addDays(now, -sinceMonday)
  return cells(
    Array.from({ length: 7 }, (_, index) => addDays(monday, index)),
    dayKey(now),
    activity,
    locale,
  )
}

/** The last 28 days, today last. */
export function lastFourWeeks(now: Date, activity: readonly ActivityDay[], locale = 'en-US'): DayCell[] {
  return cells(
    Array.from({ length: 28 }, (_, index) => addDays(now, index - 27)),
    dayKey(now),
    activity,
    locale,
  )
}
