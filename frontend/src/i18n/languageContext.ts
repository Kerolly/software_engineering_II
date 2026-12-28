import { createContext, useContext } from 'react'

export type Language = 'en' | 'ro'

export interface LanguageValue {
  language: Language
  setLanguage: (language: Language) => void
  /** Translates an English text. A text with no Romanian version is returned as it is. */
  t: (english: string) => string
}

export const LANGUAGE_STORAGE_KEY = 'kodeling-lang'

/** Without a provider everything stays in English, so a component can be rendered on its own (tests). */
const ENGLISH: LanguageValue = { language: 'en', setLanguage: () => {}, t: (english) => english }

export const LanguageContext = createContext<LanguageValue>(ENGLISH)

/** The current language and `t(...)`. The public pages are wrapped in a LanguageProvider (see PublicLayout). */
export function useLanguage(): LanguageValue {
  return useContext(LanguageContext)
}

function isLanguage(value: unknown): value is Language {
  return value === 'en' || value === 'ro'
}

/** Saved choice first, then the browser language (Romanian if it starts with "ro"), then English. */
export function getInitialLanguage(): Language {
  try {
    const saved = window.localStorage.getItem(LANGUAGE_STORAGE_KEY)
    if (isLanguage(saved)) return saved
  } catch {
    // Storage can be blocked (private mode); fall through to the browser language.
  }
  return /^ro/i.test(window.navigator.language || '') ? 'ro' : 'en'
}
