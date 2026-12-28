import { cleanup, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { LanguageSwitch } from '../components/LanguageSwitch'
import { PublicLayout } from '../components/PublicLayout'
import { LanguageProvider } from './LanguageProvider'
import { LANGUAGE_STORAGE_KEY, getInitialLanguage, useLanguage } from './languageContext'
import { RO } from './ro'

function Sample() {
  const { t, language } = useLanguage()
  return (
    <p>
      {language}: {t('Sign in')} / {t('A text nobody translated')}
    </p>
  )
}

beforeEach(() => {
  window.localStorage.clear()
})

afterEach(() => {
  cleanup()
})

describe('language', () => {
  it('starts in English when nothing is saved and the browser is not Romanian', () => {
    expect(getInitialLanguage()).toBe('en')
  })

  it('uses the saved choice', () => {
    window.localStorage.setItem(LANGUAGE_STORAGE_KEY, 'ro')
    expect(getInitialLanguage()).toBe('ro')
  })

  it('translates with t and keeps the English text when there is no translation', async () => {
    render(
      <LanguageProvider>
        <LanguageSwitch />
        <Sample />
      </LanguageProvider>,
    )
    expect(screen.getByText('en: Sign in / A text nobody translated')).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'RO' }))

    expect(screen.getByText('ro: Autentifică-te / A text nobody translated')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'RO' })).toHaveAttribute('aria-pressed', 'true')
    expect(document.documentElement.lang).toBe('ro')
    expect(window.localStorage.getItem(LANGUAGE_STORAGE_KEY)).toBe('ro')
  })

  it('switches the header and the footer of the public pages', async () => {
    render(
      <MemoryRouter>
        <PublicLayout />
      </MemoryRouter>,
    )
    expect(screen.getByRole('link', { name: 'Get started' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'RO' }))

    expect(screen.getByRole('link', { name: 'Începe' })).toBeInTheDocument()
    expect(screen.getByText('Învață programare făcând. O misiune pe rând.')).toBeInTheDocument()
  })

  it('has no empty Romanian text', () => {
    for (const [english, romanian] of Object.entries(RO)) {
      expect(romanian.trim(), english).not.toBe('')
    }
  })
})
