import { useCallback, useEffect, useState } from 'react'

export type Theme = 'kodeling-dark' | 'kodeling-light'

export const THEME_STORAGE_KEY = 'kodeling-theme'

function isTheme(value: unknown): value is Theme {
  return value === 'kodeling-dark' || value === 'kodeling-light'
}

/** Saved choice first, then the system preference, then dark (the design is dark-first). */
export function getInitialTheme(): Theme {
  try {
    const saved = window.localStorage.getItem(THEME_STORAGE_KEY)
    if (isTheme(saved)) return saved
  } catch {
    // Storage can be blocked (private mode); fall through to the system preference.
  }
  if (typeof window.matchMedia === 'function' && window.matchMedia('(prefers-color-scheme: light)').matches) {
    return 'kodeling-light'
  }
  return 'kodeling-dark'
}

/**
 * Owns the current theme: writes it to `<html data-theme="...">` (where DaisyUI reads it)
 * and remembers the choice in localStorage. Call it once, in the component that renders the toggle.
 */
export function useTheme() {
  const [theme, setTheme] = useState<Theme>(getInitialTheme)

  useEffect(() => {
    document.documentElement.setAttribute('data-theme', theme)
  }, [theme])

  const toggleTheme = useCallback(() => {
    setTheme((current) => {
      const next: Theme = current === 'kodeling-dark' ? 'kodeling-light' : 'kodeling-dark'
      try {
        window.localStorage.setItem(THEME_STORAGE_KEY, next)
      } catch {
        // Not saving is fine; the choice still applies for this visit.
      }
      return next
    })
  }, [])

  return { theme, toggleTheme }
}
