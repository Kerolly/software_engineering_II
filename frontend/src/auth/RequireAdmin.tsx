import { Link, Outlet } from 'react-router-dom'
import { ProblemDetailAlert } from '../components/ProblemDetailAlert'
import { useMe } from './useMe'

/**
 * Wraps the admin pages (inside RequireAuth). The role comes from our API, not from the token.
 * This only guides the person: the real protection is the API, which checks the role on every request.
 */
export function RequireAdmin() {
  const { data: me, error, isPending, refetch } = useMe()

  if (me?.role === 'ADMIN') return <Outlet />

  return (
    <div className="space-y-4 px-[max(3vw,16px)] py-8">
      {isPending ? (
        <p role="status" className="flex items-center gap-3 text-muted">
          <span className="loading loading-spinner loading-sm" aria-hidden="true" />
          Checking your access…
        </p>
      ) : error ? (
        <>
          <ProblemDetailAlert error={error} />
          <button type="button" className="btn btn-primary btn-sm" onClick={() => void refetch()}>
            Try again
          </button>
        </>
      ) : (
        <>
          <h1 className="text-3xl font-bold">Admins only</h1>
          <p className="text-muted">Your account cannot open this page.</p>
          <Link to="/problems" className="btn btn-primary btn-sm">
            Back to Mission Control
          </Link>
        </>
      )}
    </div>
  )
}
