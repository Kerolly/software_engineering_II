import { Link, Outlet } from 'react-router-dom'
import logoOnDark from '../assets/logo/kodeling-logo-on-dark.svg'
import logoOnLight from '../assets/logo/kodeling-logo-on-light.svg'
import { useTheme } from '../theme/useTheme'
import { ThemeToggle } from './ThemeToggle'

// The landing page sections get these ids (step 2), so the header links scroll to them.
const SECTION_LINKS = [
  { href: '#how-it-works', label: 'How it works' },
  { href: '#map', label: 'Map' },
  { href: '#ranks', label: 'Ranks' },
]

const CURRENT_YEAR = new Date().getFullYear()

const FOOTER_COLUMNS = [
  {
    title: 'Learn',
    links: [{ to: '/problems', label: 'Missions' }],
  },
  {
    title: 'Account',
    links: [
      { to: '/login', label: 'Sign in' },
      { to: '/register', label: 'Create account' },
    ],
  },
]

/**
 * Frame for the pages a visitor can see (landing, and later sign in and create account):
 * a header with the logo, section links, theme toggle and the two account buttons, and a footer.
 */
export function PublicLayout() {
  const { theme, toggleTheme } = useTheme()
  const logo = theme === 'kodeling-dark' ? logoOnDark : logoOnLight

  return (
    <div className="flex min-h-screen flex-col bg-base-100 text-base-content">
      <header className="sticky top-0 z-20 border-b border-base-300 bg-base-100/85 backdrop-blur">
        <div className="mx-auto flex h-16 w-full max-w-6xl items-center gap-4 px-4">
          <Link to="/" aria-label="Kodeling home" className="flex items-center">
            <img src={logo} alt="Kodeling" width="72" height="36" />
          </Link>

          <nav aria-label="Sections" className="ml-4 hidden items-center gap-1 md:flex">
            {SECTION_LINKS.map((link) => (
              <a key={link.href} href={link.href} className="btn btn-ghost btn-sm font-normal">
                {link.label}
              </a>
            ))}
          </nav>

          <div className="ml-auto flex items-center gap-2">
            <ThemeToggle theme={theme} onToggle={toggleTheme} />
            <Link to="/login" className="btn btn-ghost btn-sm">
              Sign in
            </Link>
            <Link to="/register" className="btn btn-primary btn-sm">
              Get started
            </Link>
          </div>
        </div>
      </header>

      <main className="flex-1">
        <Outlet />
      </main>

      <footer className="border-t border-base-300 bg-base-100">
        <div className="mx-auto grid w-full max-w-6xl gap-8 px-4 py-12 sm:grid-cols-2 md:grid-cols-[2fr_1fr_1fr]">
          <div className="space-y-3">
            <img src={logo} alt="" width="72" height="36" />
            <p className="max-w-xs text-sm text-base-content/70">Python, learned by doing. One mission at a time.</p>
          </div>

          {FOOTER_COLUMNS.map((column) => (
            <nav key={column.title} aria-label={column.title} className="space-y-3">
              <h2 className="text-sm font-semibold">{column.title}</h2>
              <ul className="space-y-2 text-sm text-base-content/70">
                {column.links.map((link) => (
                  <li key={link.to}>
                    <Link to={link.to} className="hover:text-base-content">
                      {link.label}
                    </Link>
                  </li>
                ))}
              </ul>
            </nav>
          ))}
        </div>

        <div className="border-t border-base-300">
          <p className="mx-auto w-full max-w-6xl px-4 py-4 text-xs text-base-content/60">
            © {CURRENT_YEAR} Kodeling
          </p>
        </div>
      </footer>
    </div>
  )
}
