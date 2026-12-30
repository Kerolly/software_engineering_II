import { Link } from 'react-router-dom'
import { ArrowRightIcon } from '../components/landing/icons'
import { SectorPlanet } from '../components/landing/SectorPlanet'
import { useLanguage } from '../i18n/languageContext'
import type { CatalogStage, Mission } from './catalog'
import { hoursUntilReset, isStageLocked, tally } from './catalog'
import { CalendarIcon, ShuffleIcon, SignalIcon, LockIcon } from './icons'
import { planetFor } from './planets'
import pythonLogo from './python-logo.png'
import { translateUnlock } from './unlock'

const DIFFICULTY_NAME = { EASY: 'Easy', MEDIUM: 'Medium', HARD: 'Hard' } as const

const pill = 'inline-flex h-9 items-center gap-2 rounded-lg px-3.5 text-sm font-medium transition-colors'

interface HeroProps {
  stage: CatalogStage
  next: Mission | undefined
  daysInOrbit: number | undefined
  onRandom: () => void
  canRandom: boolean
  /** The mission of the day and the sector it is in. */
  daily: { mission: Mission; sectorName: string; sectorPosition: number } | undefined
  now: Date
}

/** The deep blue band with the summary, the "Continue" and "Random mission" buttons and the daily transmission. */
export function MissionHero({ stage, next, daysInOrbit, onRandom, canRandom, daily, now }: HeroProps) {
  const { t, language } = useLanguage()
  const { solved, total } = tally(stage.missions)
  const firstHint = stage.missions.find((mission) => mission.locked && mission.unlockMessage)?.unlockMessage
  const hint = firstHint ? translateUnlock(firstHint, language, t) : undefined

  return (
    <div className="relative flex flex-wrap items-end justify-between gap-5">
      <div className="min-w-0">
        <small className="inline-flex items-center gap-2 text-sm font-medium text-sky-300">
          <i className="size-[7px] rounded-full bg-emerald-400 shadow-[0_0_0_4px_rgb(52_211_153/0.18)]" />
          {daysInOrbit === undefined
            ? t('All systems go')
            : `${t('All systems go')} · ${daysInOrbit} ${daysInOrbit === 1 ? t('day in orbit') : t('days in orbit')}`}
        </small>
        <h1 className="mt-1.5 text-[clamp(34px,4vw,48px)] font-semibold tracking-[-0.045em] text-band-content">
          {t('Mission Control')}
        </h1>
        <p className="mt-1.5 text-base text-band-muted">
          {solved} {t('of')} {total} {t('missions solved in')} {t('Stage')} {stage.position} · {t(stage.name)}.
          {hint ? ` ${hint}` : ''}
        </p>
        <div className="mt-4 flex flex-wrap gap-2.5">
          {next ? (
            <Link to={`/problems/${next.slug}`} className={`${pill} bg-white text-slate-900 hover:bg-slate-200`}>
              {t('Continue')}: {t(next.title)}
              <ArrowRightIcon />
            </Link>
          ) : null}
          <button
            type="button"
            onClick={onRandom}
            disabled={!canRandom}
            className={`${pill} bg-white/10 text-band-content ring-1 ring-white/15 hover:bg-white/15 disabled:opacity-50`}
          >
            <ShuffleIcon />
            {t('Random mission')}
          </button>
        </div>
      </div>

      <div className="relative flex w-full flex-col gap-1.5 overflow-hidden rounded-[10px] bg-black/20 px-5 py-[18px] ring-1 ring-white/[0.06] sm:w-[380px]">
        <div className="absolute right-3 top-3" aria-hidden="true">
          <SectorPlanet look={planetFor(daily?.sectorPosition ?? 2)} size={56} />
        </div>
        <div className="flex gap-3.5 pr-[70px] text-[13px] text-band-muted">
          <span className="inline-flex items-center gap-1.5 font-semibold text-sky-300">
            {daily ? <CalendarIcon /> : <SignalIcon />}
            {t('Daily transmission')}
          </span>
          {daily ? (
            <span>
              {t('Resets in')} {hoursUntilReset(now)} h
            </span>
          ) : null}
        </div>
        {daily ? (
          <>
            <b className="mt-1.5 pr-[70px] text-[21px] tracking-[-0.025em] text-band-content">{t(daily.mission.title)}</b>
            <p className="pr-[60px] text-sm text-band-muted">
              {t(daily.sectorName)} · {t(DIFFICULTY_NAME[daily.mission.difficulty])} · {daily.mission.baseXp} Stardust.{' '}
              {t('A new mission every day.')}
            </p>
            <Link to={`/problems/${daily.mission.slug}`} className={`${pill} mt-2.5 self-start bg-white text-slate-900 hover:bg-slate-200`}>
              {t('Accept mission')}
              <ArrowRightIcon />
            </Link>
          </>
        ) : (
          <>
            <b className="mt-1.5 pr-[70px] text-[21px] tracking-[-0.025em] text-band-content">{t('Coming soon')}</b>
            <p className="pr-[60px] text-sm text-band-muted">{t('A new mission every day.')}</p>
            <button type="button" disabled className={`${pill} mt-2.5 self-start bg-white/10 text-band-content opacity-50`}>
              <LockIcon />
              {t('Accept mission')}
            </button>
          </>
        )}
      </div>
    </div>
  )
}

interface StageBarProps {
  stages: readonly CatalogStage[]
  selected: string
  onSelect: (stageId: string) => void
}

/** The language chip and the stage tabs. */
export function StageBar({ stages, selected, onSelect }: StageBarProps) {
  const { t } = useLanguage()
  const language = stages.find((stage) => stage.id === selected)?.language || 'Python'

  return (
    <div className="mt-7 flex flex-wrap items-stretch gap-2.5 px-1">
      <span className="inline-flex min-h-[42px] items-center gap-2 rounded-[10px] bg-black/20 px-3.5 text-[13.5px] text-band-content ring-1 ring-white/[0.06]">
        <img src={pythonLogo} alt="" aria-hidden="true" className="size-5" />
        <span className="capitalize">{language}</span>
      </span>
      <div
        role="tablist"
        aria-label={t('Stages')}
        className="flex max-w-full items-stretch gap-1 overflow-x-auto rounded-[10px] bg-black/20 p-1 ring-1 ring-white/[0.06]"
      >
        {stages.map((stage) => {
          const active = stage.id === selected
          const { solved, total } = tally(stage.missions)
          return (
            <button
              key={stage.id}
              type="button"
              role="tab"
              aria-selected={active}
              onClick={() => onSelect(stage.id)}
              className={`flex h-[34px] flex-none items-center gap-2 whitespace-nowrap rounded-[7px] px-3 leading-none transition-colors ${
                active
                  ? 'bg-white/10 text-white ring-1 ring-inset ring-white/10'
                  : 'text-band-muted hover:bg-white/[0.04] hover:text-band-content'
              }`}
            >
              <span className={`hidden font-mono text-[10.5px] uppercase tracking-[0.06em] sm:inline ${active ? 'text-primary' : 'text-slate-400'}`}>
                {t('Stage')} {stage.position}
              </span>
              <b className="text-sm font-medium">{t(stage.name)}</b>
              <small className="inline-flex items-center text-[12.5px] tabular-nums text-slate-400">
                {isStageLocked(stage) ? <LockIcon className="size-[13px]" /> : `${solved} ${t('of')} ${total}`}
              </small>
            </button>
          )
        })}
      </div>
    </div>
  )
}

interface SectorCardsProps {
  stage: CatalogStage
  previousStage: CatalogStage | undefined
  /** Missions solved and total of the previous stage, for the note of a closed stage. */
  previousTally: { solved: number; total: number } | undefined
  selectedSector: string
  onSelect: (sectorId: string) => void
}

/** One card per sector, with its planet and progress. Pressing one shows only its missions. */
export function SectorCards({ stage, previousStage, previousTally, selectedSector, onSelect }: SectorCardsProps) {
  const { t, language } = useLanguage()
  const closed = isStageLocked(stage)
  if (stage.upcoming) return <UpcomingCards stage={stage} previousStage={previousStage} previousTally={previousTally} />
  const firstMessage = stage.missions.find((mission) => mission.unlockMessage)?.unlockMessage
  const unlockMessage = firstMessage ? translateUnlock(firstMessage, language, t) : undefined

  return (
    <div
      aria-label={t('Sectors in this stage')}
      className="mt-3.5 grid grid-cols-[repeat(6,minmax(170px,1fr))] gap-3 overflow-x-auto p-1 [scrollbar-width:none] xl:grid-cols-[repeat(6,minmax(150px,1fr))]"
    >
      {stage.sectors.map((sector) => {
        const { solved, total } = tally(sector.missions)
        const pressed = selectedSector === sector.id
        const inner = (
          <>
            <SectorPlanet look={planetFor(sector.position)} size={44} />
            <span>
              <small className="block text-xs text-band-muted">
                {t('Sector')} {String(sector.position).padStart(2, '0')}
              </small>
              <b className="mt-px block text-base tracking-[-0.01em] text-band-content">{t(sector.name)}</b>
            </span>
            <span className="h-1 overflow-hidden rounded-sm bg-white/[0.12]">
              <i
                className="block h-full rounded-sm bg-primary"
                style={{ width: `${total === 0 ? 0 : Math.round((solved / total) * 100)}%` }}
              />
            </span>
            <span className="flex justify-between text-xs tabular-nums text-band-muted">
              {closed ? (
                <span className="inline-flex items-center gap-1.5 text-slate-400">
                  <LockIcon className="size-3.5" />
                  {previousStage ? `${t('Opens after')} ${t(previousStage.name)}` : t('Locked')}
                </span>
              ) : (
                <>
                  <span>
                    {solved} {t('of')} {total} {t('solved')}
                  </span>
                  <span>
                    {total} {t('missions')}
                  </span>
                </>
              )}
            </span>
          </>
        )
        const base = 'flex flex-col gap-3.5 rounded-[10px] bg-black/20 p-4 text-left ring-1 ring-inset transition-colors'
        return closed ? (
          <div key={sector.id} aria-disabled="true" className={`${base} opacity-75 ring-white/[0.06]`}>
            {inner}
          </div>
        ) : (
          <button
            key={sector.id}
            type="button"
            aria-pressed={pressed}
            title={t('Filter by this sector')}
            onClick={() => onSelect(pressed ? 'all' : sector.id)}
            className={`${base} ${pressed ? 'bg-sky-400/[0.07] ring-sky-300/45' : 'ring-white/[0.06] hover:ring-white/[0.14]'}`}
          >
            {inner}
          </button>
        )
      })}
      {closed && previousStage ? (
        <div className="col-span-full rounded-[10px] border border-dashed border-white/15 p-4 text-band-muted">
          <b className="text-band-content">{t(stage.name)}</b>
          <p className="mt-1 text-sm">{unlockMessage ?? `${t('Finish')} ${t(previousStage.name)} ${t('to open this stage.')}`}</p>
        </div>
      ) : null}
    </div>
  )
}

function UpcomingCards({
  stage,
  previousStage,
  previousTally,
}: Pick<SectorCardsProps, 'stage' | 'previousStage' | 'previousTally'>) {
  const { t } = useLanguage()
  const topics = stage.upcoming ?? []
  const opensAfter = previousStage ? `${t('Opens after')} ${t(previousStage.name)}` : t('Locked')
  const note =
    previousTally && previousStage && !previousStage.upcoming
      ? `${t('Finish the')} ${previousTally.total} ${t('missions in')} ${t(previousStage.name)} ${t('to open this stage.')} ${t('You have')} ${previousTally.total - previousTally.solved} ${t('to go.')}`
      : `${opensAfter}. ${t('Every stage starts with Easy missions again.')}`

  return (
    <div
      aria-label={t('Sectors in this stage')}
      className="mt-3.5 grid grid-cols-[repeat(5,minmax(190px,1fr))] gap-3 overflow-x-auto p-1 [scrollbar-width:none]"
    >
      {topics.map((topic, index) => (
        <div
          key={topic.name}
          aria-disabled="true"
          className="flex flex-col gap-3.5 rounded-[10px] bg-black/20 p-4 text-left opacity-75 ring-1 ring-inset ring-white/[0.06]"
        >
          <SectorPlanet look={planetFor(index + stage.position * 2)} size={44} />
          <span>
            <small className="block text-xs text-band-muted">
              {t('Stage')} {stage.position} · {t('Sector')} {String(index + 1).padStart(2, '0')}
            </small>
            <b className="mt-px block text-base tracking-[-0.01em] text-band-content">{t(topic.name)}</b>
          </span>
          <span className="text-[13px] text-band-muted">{t(topic.description)}</span>
          <span className="inline-flex items-center gap-1.5 text-xs text-slate-400">
            <LockIcon className="size-3.5" />
            {opensAfter}
          </span>
        </div>
      ))}
      <div className="rounded-[10px] border border-dashed border-white/15 p-4 text-band-muted">
        <b className="text-band-content">{t(stage.name)}</b>
        <p className="mt-1 text-sm">{note}</p>
      </div>
    </div>
  )
}
