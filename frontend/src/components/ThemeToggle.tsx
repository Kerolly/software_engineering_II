import { useLanguage } from '../i18n/languageContext'
import type { Theme } from '../theme/useTheme'

interface ThemeToggleProps {
  theme: Theme
  onToggle: () => void
}

/** Icon button that switches between the dark and the light theme. It only displays; the state lives in useTheme. */
export function ThemeToggle({ theme, onToggle }: ThemeToggleProps) {
  const isDark = theme === 'kodeling-dark'
  const { t } = useLanguage()

  return (
    <button
      type="button"
      className="btn btn-ghost btn-square size-9 min-h-9 rounded-lg"
      onClick={onToggle}
      aria-label={isDark ? t('Switch to light theme') : t('Switch to dark theme')}
    >
      <svg
        viewBox="0 0 24 24"
        width="18"
        height="18"
        fill="none"
        stroke="currentColor"
        strokeWidth="1.75"
        strokeLinecap="round"
        strokeLinejoin="round"
        aria-hidden="true"
      >
        {isDark ? (
          <>
            <circle cx="12" cy="12" r="4" />
            <path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" />
          </>
        ) : (
          <path d="M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8Z" />
        )}
      </svg>
    </button>
  )
}
