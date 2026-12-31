import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { toProblemDetail } from '../api/problemDetail'
import { ChangePasswordForm } from '../components/AuthForms'
import { useAuth } from './AuthContext'
import { useMe } from './useMe'

const PASSWORD_CHANGE_REQUIRED = 'https://kodeling/errors/password-change-required'

/**
 * Wraps the pages that need a sign in. A visitor is sent to /login, and the page they asked for is kept
 * in the router state, so the sign in screen can send them back there afterwards.
 * A first admin gets the new password form in place of every page until they set their own password.
 * This only guides the person: the real protection is the API, which checks the token on every request.
 */
export function RequireAuth() {
  const { status } = useAuth()
  const location = useLocation()
  const { error, isLoading } = useMe()

  // Also while the API is asked who this is, so no page shows before the password check below.
  if (status === 'loading' || isLoading) {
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

  if (error && toProblemDetail(error).type === PASSWORD_CHANGE_REQUIRED) {
    return (
      <section className="mx-auto my-8 w-full max-w-[420px] rounded-box border border-line bg-base-200 p-7">
        <h1 className="text-[26px] font-bold leading-tight tracking-[-0.03em]">Set your own password</h1>
        <p className="mb-5 mt-1.5 text-[15px] text-muted">
          This admin account still has its first password. Choose a new one to continue.
        </p>
        <ChangePasswordForm />
      </section>
    )
  }

  return <Outlet />
}
