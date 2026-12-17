import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { AuthCard, type AuthMode } from './AuthCard'

/** Where a person goes after signing in when no other page was asked for. */
export const AFTER_SIGN_IN_PATH = '/problems'

/**
 * The page the person tried to open before being sent to sign in (kept in the router state by RequireAuth).
 * Only paths inside the app are accepted, so this can never send anybody to another site.
 */
function pathToReturnTo(state: unknown): string {
  if (typeof state === 'object' && state !== null && 'from' in state) {
    const { from } = state
    if (typeof from === 'object' && from !== null && 'pathname' in from && typeof from.pathname === 'string') {
      const search = 'search' in from && typeof from.search === 'string' ? from.search : ''
      const path = from.pathname + search
      if (path.startsWith('/') && !path.startsWith('//')) return path
    }
  }
  return AFTER_SIGN_IN_PATH
}

interface AuthScreenProps {
  mode: AuthMode
  title: string
  subtitle: string
  children: ReactNode
}

/**
 * A full screen with the sign in / create account card in the middle. It also decides what to show around the form:
 * a waiting message while Firebase checks the session, a redirect when somebody is already signed in,
 * and the reason when the login service cannot start.
 */
export function AuthScreen({ mode, title, subtitle, children }: AuthScreenProps) {
  const { status, configError } = useAuth()
  const location = useLocation()

  if (status === 'authenticated') {
    return <Navigate to={pathToReturnTo(location.state)} replace />
  }

  return (
    <main className="grid min-h-screen place-items-center bg-base-100 px-4 py-10 text-base-content">
      {status === 'loading' ? (
        <p role="status" className="flex items-center gap-3 text-base-content/70">
          <span className="loading loading-spinner loading-sm" aria-hidden="true" />
          Checking your session…
        </p>
      ) : (
        <AuthCard mode={mode} title={title} subtitle={subtitle}>
          {configError && (
            <div role="alert" className="alert alert-error alert-soft mb-3.5 text-sm">
              {configError}
            </div>
          )}
          {children}
        </AuthCard>
      )}
    </main>
  )
}
