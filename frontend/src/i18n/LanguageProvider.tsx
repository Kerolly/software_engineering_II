import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { LANGUAGE_STORAGE_KEY, LanguageContext, getInitialLanguage, type Language } from './languageContext'
import { RO } from './ro'

/** Owns the language: writes it to `<html lang>` and remembers the choice in localStorage. */
export function LanguageProvider({ children }: { children: ReactNode }) {
  const [language, setLanguageState] = useState<Language>(getInitialLanguage)

  useEffect(() => {
    document.documentElement.lang = language
  }, [language])

  const setLanguage = useCallback((next: Language) => {
    setLanguageState(next)
    try {
      window.localStorage.setItem(LANGUAGE_STORAGE_KEY, next)
    } catch {
      // Not saving is fine; the choice still applies for this visit.
    }
  }, [])

  const t = useCallback((english: string) => (language === 'ro' ? (RO[english] ?? english) : english), [language])

  const value = useMemo(() => ({ language, setLanguage, t }), [language, setLanguage, t])
  return <LanguageContext.Provider value={value}>{children}</LanguageContext.Provider>
}
