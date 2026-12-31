import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useListAdminSettings } from '../../api/generated/client/admin-settings/admin-settings'
import type { Difficulty } from '../../api/mock/adminTypes'

/** Every query of the mocked admin data starts with this key. */
export const ADMIN_KEY = 'admin-mock'

/** Runs one change after another action, then reloads what the pages show. `run` can throw: see `error`. */
export function useAdminAction() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (action: () => Promise<unknown>) => action(),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: [ADMIN_KEY] }),
  })
}

/** The Stardust rules from the real settings. Undefined until they are loaded. */
export function useRewardRules() {
  const { data } = useListAdminSettings()
  if (!data) return undefined
  const value = (key: string) => data.settings?.find((setting) => setting.key === key)?.value ?? 0
  const base: Record<Difficulty, number> = { EASY: value('easyXp'), MEDIUM: value('mediumXp'), HARD: value('hardXp') }
  const hintCost = value('hintXpPenaltyPercent')
  return {
    hintCost,
    maxHints: value('maxHintsPerProblem'),
    /** Rounded down, like Scoring.java. */
    reward: (difficulty: Difficulty, hints = 0) => Math.floor((base[difficulty] * Math.max(0, 100 - hintCost * hints)) / 100),
  }
}
