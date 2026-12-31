import { useQuery } from '@tanstack/react-query'
import { listProblems } from '../api/generated/client/problems/problems'
import type { Stage } from '../api/generated/client/model'
import { useAuth } from '../auth/AuthContext'
import { buildCatalog } from './catalog'

/** The most the API gives in one request. */
const PAGE_SIZE = 100

/**
 * Every published problem, grouped by stage and sector. The page filters and sorts them itself, so it needs all of
 * them at once: the API pages by problem, so this asks for the next page until there is none.
 */
export function useMissionCatalog() {
  const { user } = useAuth()
  return useQuery({
    // The uid is in the key so that the next person to sign in never sees what the previous one had solved.
    queryKey: ['mission-catalog', user?.uid],
    enabled: user !== null,
    queryFn: async ({ signal }) => {
      const stages: Stage[] = []
      for (let page = 0; ; page++) {
        const result = await listProblems({ page, size: PAGE_SIZE }, undefined, signal)
        stages.push(...(result.items ?? []))
        if (page + 1 >= (result.totalPages ?? 1)) break
      }
      return buildCatalog(stages)
    },
  })
}
