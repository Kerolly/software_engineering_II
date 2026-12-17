import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { AuthContext, type AuthContextValue, type AuthStatus } from './AuthContext'
import { createFirebaseAuthService, type AuthService, type AuthUser } from './authService'

// Creating the service does not touch Firebase yet, so it is safe to do at import time.
const firebaseService = createFirebaseAuthService()

interface AuthProviderProps {
  children: ReactNode
  /** Tests pass a fake service here. The app uses Firebase. */
  service?: AuthService
}

interface AuthState {
  status: AuthStatus
  user: AuthUser | null
  configError: string | null
}

/** Keeps who is signed in for the whole app. Put it once, around the routes. */
export function AuthProvider({ children, service = firebaseService }: AuthProviderProps) {
  const [state, setState] = useState<AuthState>({ status: 'loading', user: null, configError: null })

  useEffect(() => {
    return service.subscribe(
      (user) => setState({ status: user ? 'authenticated' : 'anonymous', user, configError: null }),
      // For example, the Firebase settings are missing: show the reason instead of a blank page.
      (message) => setState({ status: 'anonymous', user: null, configError: message }),
    )
  }, [service])

  const value = useMemo<AuthContextValue>(
    () => ({
      ...state,
      async signIn(email, password) {
        const user = await service.signIn(email, password)
        setState({ status: 'authenticated', user, configError: null })
      },
      async signUp(displayName, email, password) {
        // The user returned here already has the display name; the subscription may fire before it was set.
        const user = await service.signUp(displayName, email, password)
        setState({ status: 'authenticated', user, configError: null })
      },
      signOut: () => service.signOut(),
      getIdToken: () => service.getIdToken(),
    }),
    [state, service],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
