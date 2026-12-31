import type { ProgressResponse } from '../api/generated/client/model'
import { useLanguage } from '../i18n/languageContext'
import { DIFFICULTIES, type Difficulty, type Mission, tally, tallyByDifficulty } from './catalog'
import { ShieldIcon } from './icons'
import { currentWeek, lastFourWeeks } from './streak'
import { CheckIcon } from '../components/landing/icons'

const card = 'rounded-xl bg-base-200 p-5 ring-1 ring-line'
const DIFFICULTY_LABEL: Record<Difficulty, string> = { EASY: 'Easy', MEDIUM: 'Medium', HARD: 'Hard' }
const BAR: Record<Difficulty, string> = { EASY: 'bg-success', MEDIUM: 'bg-warning', HARD: 'bg-error' }

function Ring({ value, size = 120, stroke = 9 }: { value: number; size?: number; stroke?: number }) {
  const radius = (size - stroke) / 2
  const circumference = 2 * Math.PI * radius
  return (
    <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} aria-hidden="true" className="-rotate-90">
      <circle cx={size / 2} cy={size / 2} r={radius} fill="none" strokeWidth={stroke} className="stroke-base-content/10" />
      <circle
        cx={size / 2}
        cy={size / 2}
        r={radius}
        fill="none"
        strokeWidth={stroke}
        strokeLinecap="round"
        strokeDasharray={circumference}
        strokeDashoffset={circumference * (1 - Math.min(Math.max(value, 0), 1))}
        className="stroke-primary transition-[stroke-dashoffset] duration-700"
      />
    </svg>
  )
}

/** Solved missions of the stage: a ring, a bar for each difficulty and what is still locked. */
export function ProgressPanel({ missions }: { missions: readonly Mission[] }) {
  const { t } = useLanguage()
  const { solved, total, locked } = tally(missions)
  const byDifficulty = tallyByDifficulty(missions)

  return (
    <div className={card}>
      <h2 className="text-[17px] font-semibold tracking-[-0.01em]">{t('Progress')}</h2>
      <div className="mt-3.5 grid grid-cols-[auto_1fr] items-center gap-5">
        <div className="relative size-[120px]">
          <Ring value={total === 0 ? 0 : solved / total} />
          <div className="absolute inset-0 grid place-items-center text-center">
            <div>
              <b className="block text-[30px] font-semibold leading-none tracking-[-0.03em]">
                {solved}
                <small className="text-[15px] font-normal text-subtle">/{total}</small>
              </b>
              <span className="text-xs text-subtle">{t('Solved')}</span>
            </div>
          </div>
        </div>
        <ul className="flex flex-col gap-2.5">
          {DIFFICULTIES.map((difficulty) => {
            const { solved: done, total: all } = byDifficulty[difficulty]
            return (
              <li key={difficulty}>
                <div className="flex items-baseline justify-between text-sm text-muted">
                  <span>{t(DIFFICULTY_LABEL[difficulty])}</span>
                  <b className="font-semibold text-base-content">
                    {done}
                    <small className="font-normal text-subtle">/{all}</small>
                  </b>
                </div>
                <div className="mt-1 h-1 overflow-hidden rounded-sm bg-base-content/10">
                  <i className={`block h-full rounded-sm ${BAR[difficulty]}`} style={{ width: `${all === 0 ? 0 : (done / all) * 100}%` }} />
                </div>
              </li>
            )
          })}
        </ul>
      </div>
      {locked > 0 ? (
        <p className="mt-3.5 text-[13px] text-subtle">
          {locked} {t('locked')}
        </p>
      ) : null}
    </div>
  )
}

/** "Days in orbit": the current streak, the best one, this week and the last four weeks. */
export function StreakPanel({ progress, now }: { progress: ProgressResponse | undefined; now: Date }) {
  const { t, language } = useLanguage()
  const locale = language === 'ro' ? 'ro-RO' : 'en-US'
  const initials = language === 'ro' ? 'LMMJVSD' : 'MTWTFSS'
  const activity = progress?.activity ?? []
  const week = currentWeek(now, activity, locale)
  const strip = lastFourWeeks(now, activity, locale)
  const streak = progress?.currentStreak ?? 0
  const countedToday = week.some((day) => day.today && day.active)

  return (
    <div className="rounded-xl bg-base-200 p-[18px] ring-1 ring-line">
      <div className="flex items-center justify-between gap-2 text-sm font-semibold">
        <span>{t('Days in orbit')}</span>
        {progress?.freezeAvailable ? (
          <span
            title={t('Cryo Shield: covers one missed day automatically')}
            className="inline-flex items-center gap-1 rounded-lg bg-accent/15 px-2 py-1 text-xs font-medium text-accent"
          >
            <ShieldIcon className="size-3.5" />
            {t('Cryo Shield ready')}
          </span>
        ) : null}
      </div>
      <div className="mt-3 flex items-baseline gap-2">
        <b className="text-[40px] font-semibold leading-none tracking-[-0.03em]">{streak}</b>
        <span className="text-sm text-muted">{streak === 1 ? t('day') : t('days')}</span>
        <em className="ml-auto text-[13px] not-italic text-subtle">
          {t('Best')} {progress?.longestStreak ?? 0}
        </em>
      </div>
      <div className="mt-3.5 grid grid-cols-7 gap-1 text-center">
        {week.map((day, index) => (
          <div key={day.key} title={day.label} className={`flex flex-col items-center gap-1 ${day.future ? 'opacity-40' : ''}`}>
            <i
              className={`grid size-[26px] place-items-center rounded-full ${
                day.active ? 'bg-accent text-accent-content' : 'ring-1 ring-inset ring-line-strong'
              } ${day.today ? 'outline-2 outline-offset-2 outline-primary' : ''}`}
            >
              {day.active ? <CheckIcon className="size-3.5" /> : null}
            </i>
            <span className="text-[11px] text-subtle">{day.today ? t('Today') : initials[index]}</span>
          </div>
        ))}
      </div>
      <div className="mt-3.5 flex justify-between text-xs text-subtle">
        <span>{t('Last 4 weeks')}</span>
        <span className="tabular-nums">
          {strip.filter((day) => day.active).length} {t('of')} 28 {t('days')}
        </span>
      </div>
      <div className="mt-1.5 grid grid-cols-[repeat(28,minmax(0,1fr))] gap-0.5">
        {strip.map((day) => (
          <i
            key={day.key}
            title={`${day.active ? t('Solved') : t('No solve')} · ${day.label}`}
            className={`h-3.5 rounded-[3px] ${day.active ? 'bg-accent' : 'bg-base-content/10'} ${day.today ? 'outline-1 outline-offset-1 outline-primary' : ''}`}
          />
        ))}
      </div>
      <p className="mt-3 flex gap-2 border-t border-line pt-3 text-[13px] text-muted">
        {countedToday
          ? `${t('Today is counted. Come back tomorrow to reach')} ${streak + 1}.`
          : t('Solve a mission today to keep your days in orbit.')}
      </p>
    </div>
  )
}

/** Saved missions need an API that does not exist yet, so the panel only shows its empty state. */
export function SavedPanel() {
  const { t } = useLanguage()
  return (
    <div className={card}>
      <div className="flex items-baseline justify-between gap-4">
        <h2 className="text-[17px] font-semibold tracking-[-0.01em]">{t('Saved')}</h2>
        <span className="text-sm text-muted">0 {t('missions')}</span>
      </div>
      <p className="mt-3 text-sm text-subtle">{t('Saving missions is not available yet.')}</p>
    </div>
  )
}
