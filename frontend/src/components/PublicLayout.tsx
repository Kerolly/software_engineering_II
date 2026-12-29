import type { ReactNode } from 'react'
import { Link, Outlet } from 'react-router-dom'
import logoOnDark from '../assets/logo/kodeling-logo-on-dark.svg'
import logoOnLight from '../assets/logo/kodeling-logo-on-light.svg'
import { LanguageProvider } from '../i18n/LanguageProvider'
import { useLanguage } from '../i18n/languageContext'
import { useTheme } from '../theme/useTheme'
import { LanguageSwitch } from './LanguageSwitch'
import { ThemeToggle } from './ThemeToggle'

// The landing page sections get these ids (step 2), so the header links scroll to them.
const SECTION_LINKS = [
  { href: '#how-it-works', label: 'How it works' },
  { href: '#map', label: 'Map' },
  { href: '#ranks', label: 'Ranks' },
]

const CURRENT_YEAR = new Date().getFullYear()

// The "Learn" links to the sections of this page use plain anchors; the others are routes.
const FOOTER_COLUMNS = [
  {
    title: 'Learn',
    links: [
      { to: '/problems', label: 'Missions' },
      { to: '#map', label: 'Map' },
      { to: '#ranks', label: 'Ranks' },
    ],
  },
  {
    title: 'Account',
    links: [
      { to: '/profile', label: 'Profile' },
      { to: '/login', label: 'Sign in' },
      { to: '/register', label: 'Create account' },
    ],
  },
  {
    title: 'Kodeling',
    // These pages do not exist yet; for now the links stay on the landing page (as in the prototype).
    links: [
      { to: '/', label: 'About' },
      { to: '/', label: 'Privacy' },
      { to: '/', label: 'Terms' },
    ],
  },
]

/**
 * Frame for the pages a visitor can see (the landing page):
 * a header with the logo, section links, theme toggle and the two account buttons, and a footer.
 * It shows the current route, or `children` when given (the blurred page behind the sign in window).
 */
export function PublicLayout({ children }: { children?: ReactNode }) {
  return (
    <LanguageProvider>
      <PublicFrame>{children}</PublicFrame>
    </LanguageProvider>
  )
}

function PublicFrame({ children }: { children?: ReactNode }) {
  const { theme, toggleTheme } = useTheme()
  const { t } = useLanguage()
  const logo = theme === 'kodeling-dark' ? logoOnDark : logoOnLight

  return (
    <div className="flex min-h-screen flex-col bg-base-100 text-base-content">
      <header className="sticky top-0 z-20 border-b border-base-300 bg-base-100/85 backdrop-blur">
        <div className="mx-auto flex h-16 w-full max-w-[1400px] items-center gap-7 px-[max(3vw,16px)]">
          {/* The logo file has empty space around the word: -ml-3 puts the word on the container's edge. */}
          <Link to="/" aria-label={t('Kodeling home')} className="-ml-3 flex shrink-0 items-center">
            <img src={logo} alt="Kodeling" width="93" height="46" />
          </Link>

          <nav aria-label={t('Sections')} className="-ml-[21px] hidden items-center gap-1 md:flex">
            {SECTION_LINKS.map((link) => (
              <a
                key={link.href}
                href={link.href}
                className="flex h-[34px] items-center rounded-lg px-3 text-sm text-muted transition-colors hover:text-base-content"
              >
                {t(link.label)}
              </a>
            ))}
          </nav>

          <div className="ml-auto flex items-center gap-1.5">
            <LanguageSwitch />
            <ThemeToggle theme={theme} onToggle={toggleTheme} />
            {/* On narrow phones the two buttons do not fit next to the switches (more so in Romanian); Sign in stays in the footer and in the Create account window. */}
            <Link
              to="/login"
              className="btn btn-ghost h-9 min-h-9 rounded-[7px] px-3.5 text-sm font-semibold max-[479px]:hidden"
            >
              {t('Sign in')}
            </Link>
            <Link to="/register" className="btn btn-primary h-9 min-h-9 rounded-[7px] px-3.5 text-sm font-semibold">
              {t('Get started')}
            </Link>
          </div>
        </div>
      </header>

      <main className="flex-1">
        {children ?? <Outlet />}
      </main>

      <footer className="text-sm text-muted">
        <div className="mx-auto w-full max-w-[1400px] px-[max(3vw,16px)] pb-[110px] pt-14">
          <div className="grid grid-cols-2 gap-8 border-b border-line pb-8 md:grid-cols-[1.4fr_repeat(3,minmax(0,1fr))]">
            <div className="col-span-2 md:col-span-1">
              <img src={logo} alt="Kodeling" width="93" height="46" className="-ml-3" />
              <p className="mt-3 max-w-[280px]">{t('Learn to code by doing. One mission at a time.')}</p>
            </div>

            {FOOTER_COLUMNS.map((column) => (
              <nav key={column.title} aria-label={t(column.title)}>
                <h2 className="mb-3 text-sm font-semibold text-base-content">{t(column.title)}</h2>
                <ul>
                  {column.links.map((link) => (
                    <li key={link.label} className="my-2">
                      {link.to.startsWith('#') ? (
                        <a href={link.to} className="hover:text-base-content">
                          {t(link.label)}
                        </a>
                      ) : (
                        <Link to={link.to} className="hover:text-base-content">
                          {t(link.label)}
                        </Link>
                      )}
                    </li>
                  ))}
                </ul>
              </nav>
            ))}
          </div>
          <p className="pt-5 text-[13px] text-subtle">© {CURRENT_YEAR} Kodeling</p>
        </div>
      </footer>
    </div>
  )
}
