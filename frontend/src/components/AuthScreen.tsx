import { useEffect, type ReactNode } from 'react'
import { Navigate, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { AuthBackground } from './AuthBackground'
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
 * The sign in / create account window over a blurred page, as in the prototype. Close button, the Esc key or a click
 * outside the window close it. It also decides what to show: a waiting message while Firebase checks the session,
 * a redirect when somebody is already signed in, and the reason when the login service cannot start.
 */
export function AuthScreen({ mode, title, subtitle, children }: AuthScreenProps) {
  const { status, configError } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const close = () => navigate('/', { replace: true })

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') navigate('/', { replace: true })
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [navigate])

  if (status === 'authenticated') {
    return <Navigate to={pathToReturnTo(location.state)} replace />
  }

  return (
    <>
      {/* "inert" keeps the page behind out of reach of the keyboard and of screen readers while the window is open. */}
      <div inert aria-hidden="true">
        <AuthBackground />
      </div>

      <div
        className="fixed inset-0 z-50 grid place-items-center overflow-y-auto bg-black/[0.32] p-4 backdrop-blur-[8px]"
        onMouseDown={(event) => {
          if (event.target === event.currentTarget) close()
        }}
      >
        {status === 'loading' ? (
          <p role="status" className="flex items-center gap-3 rounded-box bg-base-200 px-5 py-3 text-base-content/70">
            <span className="loading loading-spinner loading-sm" aria-hidden="true" />
            Checking your session…
          </p>
        ) : (
          <AuthCard mode={mode} title={title} subtitle={subtitle} onClose={close}>
            {configError && (
              <div role="alert" className="alert alert-error alert-soft mb-3.5 text-sm">
                {configError}
              </div>
            )}
            {children}
          </AuthCard>
        )}
      </div>
    </>
  )
}
