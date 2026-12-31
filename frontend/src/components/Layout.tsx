import { Link, NavLink, Outlet } from 'react-router-dom'
import { useAuth } from '../auth/AuthContext'
import { useMe } from '../auth/useMe'
import { LanguageProvider } from '../i18n/LanguageProvider'
import { useLanguage } from '../i18n/languageContext'
import { useTheme } from '../theme/useTheme'
import { AccountMenu } from './AccountMenu'
import { FlameIcon, StarIcon } from './landing/icons'
import { LanguageSwitch } from './LanguageSwitch'
import { Logo } from './Logo'
import { SearchDialog } from './SearchDialog'
import { ThemeToggle } from './ThemeToggle'

const PAGES = [
  { to: '/problems', label: 'Mission Control' },
  { to: '/leaderboard', label: 'Leaderboard' },
  { to: '/profile', label: 'Profile' },
]
const ADMIN_PAGE = { to: '/admin', label: 'Admin' }

/**
 * Frame for the pages of the app: the header of the prototype, the page and a footer.
 * `wide` gives the page the whole width under the header, without the footer (the admin area).
 */
export function Layout({ wide = false }: { wide?: boolean }) {
  return (
    <LanguageProvider>
      <LayoutFrame wide={wide} />
    </LanguageProvider>
  )
}

function LayoutFrame({ wide }: { wide: boolean }) {
  const { t } = useLanguage()
  const signedIn = useAuth().status === 'authenticated'
  const { data: me } = useMe()
  const { theme, toggleTheme } = useTheme()
  const isAdmin = me?.role === 'ADMIN'
  // Hiding the link is only a convenience: the API checks the role on every admin request.
  const pages = isAdmin ? [...PAGES, ADMIN_PAGE] : PAGES

  return (
    <div className="flex min-h-screen flex-col bg-base-100 text-base-content">
      <header className="sticky top-0 z-20 border-b border-line bg-base-100/80 backdrop-blur">
        <div className="mx-auto flex h-16 w-full max-w-[1400px] items-center gap-7 px-[max(3vw,16px)]">
          {/* The logo has empty space around the word: -ml-3 puts the word on the container's edge. */}
          <Link to={signedIn ? '/problems' : '/'} className="-ml-3 shrink-0">
            <Logo />
          </Link>

          {signedIn && (
            <nav aria-label="Primary navigation" className="hidden gap-7 md:flex">
              {pages.map((page) => (
                <NavLink
                  key={page.to}
                  to={page.to}
                  className="flex h-16 items-center border-y-2 border-transparent text-sm text-muted transition-colors hover:text-base-content aria-[current=page]:border-b-primary aria-[current=page]:text-base-content"
                >
                  {t(page.label)}
                </NavLink>
              ))}
            </nav>
          )}

          <div className="ml-auto flex items-center gap-1.5">
            {signedIn && <SearchDialog pages={pages} />}
            {isAdmin && (
              <span className="flex h-[26px] items-center rounded-full bg-error/10 px-2.5 text-[13px] font-semibold text-error max-[479px]:hidden">
                Admin
              </span>
            )}
            {me && !isAdmin && (
              <Link
                to="/profile"
                aria-label={`${me.currentStreak} days in orbit, ${me.xp} Stardust`}
                className="flex h-[34px] items-center gap-2 rounded-lg border border-line px-3 text-sm font-semibold tabular-nums hover:border-line-strong"
              >
                <FlameIcon className="size-4 text-flame" />
                {me.currentStreak}
                <span className="h-4 w-px bg-line-strong" />
                <StarIcon className="size-4 text-accent" />
                {me.xp}
              </Link>
            )}
            <LanguageSwitch />
            <ThemeToggle theme={theme} onToggle={toggleTheme} />
            {signedIn ? (
              <AccountMenu me={me} pages={pages} />
            ) : (
              <Link to="/login" className="btn btn-primary h-9 min-h-9 rounded-[7px] px-3.5 text-sm font-semibold">
                Sign in
              </Link>
            )}
          </div>
        </div>
      </header>

      <main
        className={wide ? 'flex flex-1 flex-col' : 'mx-auto w-full max-w-[1400px] flex-1 px-[max(3vw,16px)] py-8'}
      >
        <Outlet />
      </main>

      {!wide && (
        <footer className="border-t border-line p-4 text-center text-sm text-muted">
          Kodeling — Python learning platform (Team TTVZ)
        </footer>
      )}
    </div>
  )
}
