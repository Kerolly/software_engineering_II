import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from './AuthContext'

/**
 * Wraps the pages that need a sign in. A visitor is sent to /login, and the page they asked for is kept
 * in the router state, so the sign in screen can send them back there afterwards.
 * This only guides the person: the real protection is the API, which checks the token on every request.
 */
export function RequireAuth() {
  const { status } = useAuth()
  const location = useLocation()

  if (status === 'loading') {
    return (
      <p role="status" className="flex items-center gap-3 py-8 text-base-content/70">
        <span className="loading loading-spinner loading-sm" aria-hidden="true" />
        Checking your session…
      </p>
    )
  }

  if (status === 'anonymous') {
    return <Navigate to="/login" replace state={{ from: location }} />
  }

  return <Outlet />
}
