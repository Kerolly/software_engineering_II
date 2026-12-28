import { useLanguage, type Language } from '../i18n/languageContext'

const OPTIONS: { value: Language; label: string; title: string }[] = [
  { value: 'en', label: 'EN', title: 'English' },
  { value: 'ro', label: 'RO', title: 'Română' },
]

/** The small EN / RO switch of the header (prototype: `.seg.lsw`). */
export function LanguageSwitch() {
  const { language, setLanguage, t } = useLanguage()

  return (
    <div role="group" aria-label={t('Language')} className="flex gap-px rounded-[9px] bg-base-content/[0.07] p-0.5">
      {OPTIONS.map((option) => (
        <button
          key={option.value}
          type="button"
          lang={option.value}
          title={option.title}
          aria-pressed={language === option.value}
          onClick={() => setLanguage(option.value)}
          className="h-[26px] rounded-[7px] px-[9px] text-xs font-semibold tracking-[0.02em] text-muted transition-colors hover:text-base-content aria-pressed:bg-base-100 aria-pressed:text-base-content aria-pressed:shadow-sm"
        >
          {option.label}
        </button>
      ))}
    </div>
  )
}
