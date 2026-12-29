import { getGetMeQueryKey, useGetMe } from '../api/generated/client/users/users'
import { useAuth } from './AuthContext'

/** The signed in user as our API knows them: role, XP and streak. */
export function useMe() {
  const { user } = useAuth()
  // The uid is in the key so that the next person to sign in never sees the data of the previous one.
  return useGetMe({ query: { queryKey: [...getGetMeQueryKey(), user?.uid], enabled: user !== null } })
}
