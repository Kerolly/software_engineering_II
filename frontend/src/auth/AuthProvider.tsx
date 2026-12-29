import { useEffect, useMemo, useState, type ReactNode } from 'react'
import { sendTokenFrom } from '../api/httpClient'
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
    // Before subscribing, so the first request after the session is known already carries the token.
    const stopSendingToken = sendTokenFrom(() => service.getIdToken())
    const unsubscribe = service.subscribe(
      (user) => setState({ status: user ? 'authenticated' : 'anonymous', user, configError: null }),
      // For example, the Firebase settings are missing: show the reason instead of a blank page.
      (message) => setState({ status: 'anonymous', user: null, configError: message }),
    )
    return () => {
      unsubscribe()
      stopSendingToken()
    }
  }, [service])

  const value = useMemo<AuthContextValue>(
    () => ({
      ...state,
      async signIn(email, password) {
        const user = await service.signIn(email, password)
        setState({ status: 'authenticated', user, configError: null })
      },
      async signUp(displayName, email, password) {
        // The subscription stays silent during a sign up (see AuthService), so the state is set here.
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
