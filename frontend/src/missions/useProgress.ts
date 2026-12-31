import { getGetProgressQueryKey, useGetProgress } from '../api/generated/client/users/users'
import { useAuth } from '../auth/AuthContext'

/** XP, streak and the days with a solve of the signed in user. */
export function useProgress() {
  const { user } = useAuth()
  return useGetProgress({
    query: {
      // The uid is in the key so that the next person to sign in never sees the progress of the previous one.
      queryKey: [...getGetProgressQueryKey(), user?.uid],
      enabled: user !== null,
    },
  })
}
