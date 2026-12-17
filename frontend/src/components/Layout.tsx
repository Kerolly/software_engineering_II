import { Link, NavLink, Outlet } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'

const NAV_ITEMS = [
  { to: '/', label: 'Home' },
  { to: '/problems', label: 'Missions' },
  { to: '/profile', label: 'Profile' },
  { to: '/admin', label: 'Admin' },
]

export function Layout() {
  const { status, user, signOut } = useAuth()
  const signedIn = status === 'authenticated'

  return (
    <div className="flex min-h-screen flex-col bg-base-100 text-base-content">
      <header className="border-b border-base-300 bg-base-200">
        <div className="navbar mx-auto max-w-6xl flex-wrap px-4">
          <div className="flex-1">
            <Link to="/" className="btn btn-ghost text-xl font-bold tracking-tight">
              Kodeling
            </Link>
          </div>

          <nav aria-label="Primary navigation" className="flex-none">
            <ul className="menu menu-horizontal flex-wrap gap-1 px-1">
              {NAV_ITEMS.filter((item) => signedIn || item.to === '/').map((item) => (
                <li key={item.to}>
                  <NavLink
                    to={item.to}
                    end={item.to === '/'}
                    className={({ isActive }) => (isActive ? 'active font-semibold' : undefined)}
                  >
                    {item.label}
                  </NavLink>
                </li>
              ))}
              <li>
                {signedIn ? (
                  <details className="dropdown dropdown-end">
                    <summary className="btn btn-ghost btn-sm">
                      {user?.displayName ?? user?.email ?? 'Account'}
                    </summary>
                    <ul className="menu dropdown-content z-10 w-40 rounded-box border border-base-300 bg-base-200 p-2 shadow">
                      <li>
                        <button type="button" onClick={() => void signOut()}>
                          Sign out
                        </button>
                      </li>
                    </ul>
                  </details>
                ) : (
                  <NavLink
                    to="/login"
                    className={({ isActive }) =>
                      isActive ? 'btn btn-primary btn-sm' : 'btn btn-outline btn-sm'
                    }
                  >
                    Sign in
                  </NavLink>
                )}
              </li>
            </ul>
          </nav>
        </div>
      </header>

      <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-8">
        <Outlet />
      </main>

      <footer className="footer footer-center border-t border-base-300 bg-base-200 p-4 text-sm text-base-content/70">
        <aside>
          <p>Kodeling — Python learning platform (Team TTVZ)</p>
        </aside>
      </footer>
    </div>
  )
}