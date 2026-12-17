import { createContext, useContext } from 'react'
import type { AuthUser } from './authService'

/** `loading` until Firebase says who is signed in (it can take a moment after a page load). */
export type AuthStatus = 'loading' | 'anonymous' | 'authenticated'

export interface AuthContextValue {
  status: AuthStatus
  user: AuthUser | null
  /** Set when the login provider cannot start (for example, missing VITE_FIREBASE_* settings). */
  configError: string | null
  signIn(email: string, password: string): Promise<void>
  signUp(displayName: string, email: string, password: string): Promise<void>
  signOut(): Promise<void>
  getIdToken(): Promise<string | null>
}

export const AuthContext = createContext<AuthContextValue | null>(null)

/** Who is signed in, and the functions to sign in, sign up and sign out. Use it inside <AuthProvider>. */
export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext)
  if (!value) throw new Error('useAuth must be used inside <AuthProvider>')
  return value
}
