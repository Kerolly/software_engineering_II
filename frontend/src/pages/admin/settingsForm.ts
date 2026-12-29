import type { AdminSettingsResponse, Badge, Setting, SettingGroup } from '../../api/generated/client/model'

/** The names of the settings, in the order of the prototype. The values and the ranges come from the API. */
export const SETTING_TEXTS: Record<string, { label: string; hint?: string; unit?: string }> = {
  easyXp: { label: 'Easy mission', hint: 'Stardust for the first accepted solve', unit: '✦' },
  mediumXp: { label: 'Medium mission', unit: '✦' },
  hardXp: { label: 'Hard mission', unit: '✦' },
  dailyXpCap: { label: 'Daily cap', hint: 'Most Stardust a learner can earn per day', unit: '✦' },
  hintXpPenaltyPercent: { label: 'Hint cost', hint: 'Share of the mission Stardust per hint', unit: '%' },
  maxHintsPerProblem: { label: 'Hints per mission' },
  cadetTotalXp: { label: 'Cadet', hint: 'Level 1', unit: '✦' },
  pilotTotalXp: { label: 'Pilot', hint: 'Level 2', unit: '✦' },
  navigatorTotalXp: { label: 'Navigator', hint: 'Level 3', unit: '✦' },
  engineerTotalXp: { label: 'Engineer', hint: 'Level 4', unit: '✦' },
  captainTotalXp: { label: 'Captain', hint: 'Level 5', unit: '✦' },
  commanderTotalXp: { label: 'Commander', hint: 'Level 6', unit: '✦' },
  easySolvesToUnlockMedium: { label: 'Easy solves to unlock Medium' },
  mediumSolvesToUnlockHard: { label: 'Medium solves to unlock Hard' },
  streakFreezeUnlockLevel: { label: 'Cryo Shield unlocks at', unit: 'level' },
  previousStageSolvedPercent: { label: 'Next stage opens at', hint: 'Share of the previous stage solved', unit: '%' },
  maxCodeSizeBytes: { label: 'Maximum code size', unit: 'bytes' },
  submissionsPerUserPerMinute: { label: 'Submissions per minute', hint: 'Per learner' },
}
const ORDER = Object.keys(SETTING_TEXTS)

export const GROUPS: { group: SettingGroup; title: string }[] = [
  { group: 'SCORING', title: 'Stardust & scoring' },
  { group: 'RANKS', title: 'Ranks' },
  { group: 'ACCESS', title: 'Access' },
  { group: 'LIMITS', title: 'Limits' },
]

/** What the admin typed and did not save yet, by setting key or badge code. */
export interface Edits {
  numbers: Record<string, string>
  switches: Record<string, boolean>
}
export const NO_EDITS: Edits = { numbers: {}, switches: {} }

export type Change =
  | { id: string; kind: 'setting'; value: number }
  | { id: string; kind: 'badge'; threshold?: number; enabled?: boolean }

const MAX_INT = 2_147_483_647

/** The settings of one group, in the order of the prototype. */
export function settingsOf(group: SettingGroup, data: AdminSettingsResponse): Setting[] {
  const position = (setting: Setting) => {
    const index = ORDER.indexOf(setting.key!)
    return index < 0 ? ORDER.length : index
  }
  return (data.settings ?? []).filter((setting) => setting.group === group).sort((a, b) => position(a) - position(b))
}

export function describeRange(min: number | null | undefined, max: number | null | undefined): string {
  return max == null ? `${min ?? 0} or more` : `${min ?? 0} to ${max}`
}

function check(text: string, min: number | null | undefined, max: number | null | undefined): string | null {
  if (!/^-?\d+$/.test(text.trim())) return 'Enter a whole number.'
  const value = Number(text)
  if (value < (min ?? 0) || value > (max ?? MAX_INT)) return `Allowed: ${describeRange(min, max)}.`
  return null
}

/** Compares what was typed with what the server has: the changes to send, in order, and the errors by field. */
export function planChanges(data: AdminSettingsResponse, edits: Edits) {
  const errors: Record<string, string> = {}
  const changes: Change[] = []

  const read = (id: string, current: number, min?: number | null, max?: number | null) => {
    const text = edits.numbers[id]
    if (text === undefined) return current
    const error = check(text, min, max)
    if (error) errors[id] = error
    return error ? NaN : Number(text)
  }
  const isChanged = (value: number, current: number) => !Number.isNaN(value) && value !== current

  for (const { group } of GROUPS) {
    const rows = settingsOf(group, data).map((setting) => ({
      id: setting.key!,
      current: setting.value!,
      value: read(setting.key!, setting.value!, setting.minValue, setting.maxValue),
    }))
    const changed = rows.filter((row) => isChanged(row.value, row.current))

    if (group === 'RANKS') {
      rows.forEach((row, index) => {
        if (index > 0 && row.value <= rows[index - 1].value) {
          errors[row.id] = `Must be more than ${SETTING_TEXTS[rows[index - 1].id]?.label ?? 'the rank before it'}.`
        }
      })
      // The API saves one rank at a time and refuses any step where the ranks are not increasing.
      // Raising from the top down, then lowering from the bottom up, keeps every step valid.
      const raised = changed.filter((row) => row.value > row.current).reverse()
      const lowered = changed.filter((row) => row.value < row.current)
      changed.splice(0, changed.length, ...raised, ...lowered)
    }
    changes.push(...changed.map((row): Change => ({ id: row.id, kind: 'setting', value: row.value })))
  }

  for (const badge of data.badges ?? []) {
    const id = badge.code!
    const threshold = read(id, badge.threshold!, 1)
    const enabled = edits.switches[id] ?? badge.enabled
    const change: Change = {
      id,
      kind: 'badge',
      ...(isChanged(threshold, badge.threshold!) && { threshold }),
      ...(enabled !== badge.enabled && { enabled }),
    }
    if ('threshold' in change || 'enabled' in change) changes.push(change)
  }

  return { changes, errors, isDirty: changes.length > 0 || Object.keys(errors).length > 0 }
}

/** The configuration after one saved change, so the page does not wait for a new list. */
export function applyChange(data: AdminSettingsResponse, change: Change): AdminSettingsResponse {
  if (change.kind === 'setting') {
    return {
      ...data,
      settings: data.settings?.map((row) => (row.key === change.id ? { ...row, value: change.value } : row)),
    }
  }
  const { threshold, enabled } = change
  return {
    ...data,
    badges: data.badges?.map(
      (row): Badge =>
        row.code === change.id
          ? { ...row, threshold: threshold ?? row.threshold, enabled: enabled ?? row.enabled }
          : row,
    ),
  }
}
