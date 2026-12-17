import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import logoOnDark from '../assets/logo/kodeling-logo-on-dark.svg'
import logoOnLight from '../assets/logo/kodeling-logo-on-light.svg'

export type AuthMode = 'sign-in' | 'sign-up'

const TABS: { mode: AuthMode; to: string; label: string }[] = [
  { mode: 'sign-in', to: '/login', label: 'Sign in' },
  { mode: 'sign-up', to: '/register', label: 'Create account' },
]

interface AuthCardProps {
  /** Which tab is selected. */
  mode: AuthMode
  title: string
  subtitle: string
  /** Called by the close button. */
  onClose: () => void
  children: ReactNode
}

/**
 * The window of the sign in and create account screens (prototype: "Sign in" and "Create account"):
 * a close button, the logo, the two tabs, a title, and the form that is passed in.
 * The tabs are links, so each screen has its own address and the back button works.
 */
export function AuthCard({ mode, title, subtitle, onClose, children }: AuthCardProps) {
  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="auth-title"
      className="relative w-full max-w-[420px] rounded-2xl border border-base-300 bg-base-200 p-8 shadow-xl"
    >
      <button
        type="button"
        onClick={onClose}
        aria-label="Close"
        className="btn btn-ghost btn-sm btn-square absolute right-3.5 top-3.5"
      >
        <svg
          viewBox="0 0 24 24"
          width="18"
          height="18"
          fill="none"
          stroke="currentColor"
          strokeWidth="1.75"
          strokeLinecap="round"
          aria-hidden="true"
        >
          <path d="M6 6l12 12M18 6 6 18" />
        </svg>
      </button>

      <Link to="/" aria-label="Kodeling home" className="mx-auto mb-4 block w-fit">
        {/* The logo has a version for each theme; the one that does not match is hidden. */}
        <img src={logoOnDark} alt="Kodeling" width="93" height="46" className="block [[data-theme=kodeling-light]_&]:hidden" />
        <img src={logoOnLight} alt="" width="93" height="46" className="hidden [[data-theme=kodeling-light]_&]:block" />
      </Link>

      <nav aria-label="Account" className="mb-6 flex gap-0.5 rounded-[9px] bg-base-100 p-0.5 ring-1 ring-base-300">
        {TABS.map((tab) => {
          const selected = tab.mode === mode
          return (
            <Link
              key={tab.mode}
              to={tab.to}
              replace
              aria-current={selected ? 'page' : undefined}
              className={`flex h-8 flex-1 items-center justify-center rounded-[7px] text-sm font-medium transition-colors ${
                selected ? 'bg-base-300 text-base-content shadow-sm' : 'text-base-content/70 hover:text-base-content'
              }`}
            >
              {tab.label}
            </Link>
          )
        })}
      </nav>

      <h1 id="auth-title" className="text-center text-[28px] font-semibold leading-tight tracking-[-0.03em]">
        {title}
      </h1>
      <p className="mb-6 mt-2 text-center text-base-content/70">{subtitle}</p>

      {children}
    </div>
  )
}
