import { forwardRef } from 'react'
import { Link } from 'react-router-dom'
import { CheckIcon, SearchIcon, StarIcon } from '../components/landing/icons'
import { useLanguage } from '../i18n/languageContext'
import {
  DIFFICULTIES,
  type Difficulty,
  type Mission,
  type MissionFilters,
  type SortKey,
  type StatusFilter,
} from './catalog'
import { BookmarkIcon, CircleIcon, LockIcon } from './icons'
import { translateUnlock } from './unlock'

const DIFFICULTY_LABEL: Record<Difficulty, string> = { EASY: 'Easy', MEDIUM: 'Medium', HARD: 'Hard' }
const DIFFICULTY_COLOR: Record<Difficulty, string> = {
  EASY: 'text-success',
  MEDIUM: 'text-warning',
  HARD: 'text-error',
}

export function DifficultyLabel({ difficulty }: { difficulty: Difficulty }) {
  const { t } = useLanguage()
  return (
    <span className={`inline-flex items-center gap-1.5 text-sm font-medium ${DIFFICULTY_COLOR[difficulty]}`}>
      <i className="size-2 rounded-full bg-current" />
      {t(DIFFICULTY_LABEL[difficulty])}
    </span>
  )
}

interface TagChipsProps {
  tags: readonly { tag: string; count: number }[]
  total: number
  selected: string
  onSelect: (tag: string) => void
}

export function TagChips({ tags, total, selected, onSelect }: TagChipsProps) {
  const { t } = useLanguage()
  const chip = (value: string, label: string, count: number) => (
    <button
      key={value}
      type="button"
      aria-pressed={selected === value}
      onClick={() => onSelect(value)}
      className={`inline-flex h-8 items-center gap-1.5 rounded-2xl px-3 text-[13px] font-medium ring-inset transition-colors ${
        selected === value
          ? 'bg-base-200 text-base-content ring-[1.5px] ring-primary'
          : 'bg-base-200 text-muted ring-1 ring-line hover:text-base-content hover:ring-line-strong'
      }`}
    >
      {label} <span className="tabular-nums text-subtle">{count}</span>
    </button>
  )
  return (
    <div aria-label={t('Topics')} className="flex flex-wrap gap-2">
      {chip('all', t('All tags'), total)}
      {tags.map(({ tag, count }) => chip(tag, t(tag), count))}
    </div>
  )
}

interface ToolsProps {
  filters: MissionFilters
  sort: SortKey
  onFilters: (filters: MissionFilters) => void
  onSort: (sort: SortKey) => void
  searchRef: React.Ref<HTMLInputElement>
}

const selectClass =
  'h-[38px] rounded-[10px] border-0 bg-base-200 px-3 text-sm text-base-content ring-1 ring-inset ring-line focus:outline-2 focus:outline-primary'

export function MissionTools({ filters, sort, onFilters, onSort, searchRef }: ToolsProps) {
  const { t } = useLanguage()
  return (
    <div className="my-4 mb-3 flex flex-wrap items-center gap-2.5">
      <div className="relative min-w-[220px] flex-[1_1_220px] sm:max-w-[300px] sm:flex-[0_1_300px]">
        <SearchIcon className="pointer-events-none absolute left-3 top-1/2 size-[18px] -translate-y-1/2 text-subtle" />
        <input
          ref={searchRef}
          type="search"
          value={filters.query}
          onChange={(event) => onFilters({ ...filters, query: event.target.value })}
          placeholder={t('Search missions')}
          aria-label={t('Search missions')}
          className="h-[38px] w-full rounded-[10px] border-0 bg-base-200 pl-[38px] pr-9 text-[15px] text-base-content ring-1 ring-inset ring-line placeholder:text-subtle focus:outline-2 focus:outline-primary"
        />
        <kbd className="pointer-events-none absolute right-2.5 top-1/2 -translate-y-1/2 rounded-[5px] px-1.5 py-1 font-mono text-xs leading-none text-subtle ring-1 ring-inset ring-line-strong">
          /
        </kbd>
      </div>
      <div role="group" aria-label={t('Difficulty')} className="inline-flex gap-0.5 rounded-[11px] bg-well p-[3px] ring-1 ring-inset ring-line">
        {(['all', ...DIFFICULTIES] as const).map((value) => (
          <button
            key={value}
            type="button"
            aria-pressed={filters.difficulty === value}
            onClick={() => onFilters({ ...filters, difficulty: value })}
            className={`h-8 rounded-lg px-3.5 text-sm font-medium transition-colors ${
              filters.difficulty === value
                ? 'bg-base-300 text-base-content ring-1 ring-line-strong'
                : 'text-muted hover:text-base-content'
            }`}
          >
            {value === 'all' ? t('All') : t(DIFFICULTY_LABEL[value])}
          </button>
        ))}
      </div>
      <select
        aria-label={t('Status')}
        value={filters.status}
        onChange={(event) => onFilters({ ...filters, status: event.target.value as StatusFilter })}
        className={selectClass}
      >
        <option value="all">{t('Any status')}</option>
        <option value="todo">{t('To do')}</option>
        <option value="solved">{t('Solved')}</option>
      </select>
      <select
        aria-label={t('Sort')}
        value={sort}
        onChange={(event) => onSort(event.target.value as SortKey)}
        className={selectClass}
      >
        <option value="order">{t('Sort: Mission order')}</option>
        <option value="difficulty">{t('Sort: Difficulty')}</option>
        <option value="xp">{t('Sort: Stardust')}</option>
      </select>
    </div>
  )
}

function StatusIcon({ mission }: { mission: Mission }) {
  const { t } = useLanguage()
  if (mission.solved)
    return (
      <span className="text-success" title={t('Solved')}>
        <CheckIcon className="size-[18px]" />
        <span className="sr-only">{t('Solved')}</span>
      </span>
    )
  if (mission.locked)
    return (
      <span className="text-subtle" title={t('Locked')}>
        <LockIcon className="size-[18px]" />
        <span className="sr-only">{t('Locked')}</span>
      </span>
    )
  return (
    <span className="text-subtle" title={t('To do')}>
      <CircleIcon className="size-[18px]" />
      <span className="sr-only">{t('To do')}</span>
    </span>
  )
}

export const MissionTable = forwardRef<HTMLTableElement, { missions: readonly Mission[] }>(function MissionTable(
  { missions },
  ref,
) {
  const { t, language } = useLanguage()
  const head = 'whitespace-nowrap border-b border-line bg-base-200 px-3.5 py-3 text-left text-[13px] font-medium text-subtle'

  return (
    <div className="overflow-hidden rounded-xl bg-base-200 ring-1 ring-line">
      <table ref={ref} className="w-full border-collapse text-sm">
        <thead>
          <tr>
            <th className={`${head} w-11`}>
              <span className="sr-only">{t('Status')}</span>
            </th>
            <th className={head}>{t('Mission')}</th>
            <th className={`${head} hidden text-right sm:table-cell`}>{t('Acceptance')}</th>
            <th className={head}>{t('Difficulty')}</th>
            <th className={`${head} hidden text-right sm:table-cell`}>{t('Stardust')}</th>
            <th className={head}>
              <span className="sr-only">{t('Save')}</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {missions.length === 0 ? (
            <tr>
              <td colSpan={6} className="h-20 text-center text-muted">
                {t('No missions match. Try clearing a filter.')}
              </td>
            </tr>
          ) : null}
          {missions.map((mission) => (
            <tr
              key={mission.slug}
              className={`border-b border-line last:border-b-0 even:bg-base-content/[0.022] hover:bg-base-300 ${
                mission.locked ? 'opacity-50' : ''
              }`}
            >
              <td className="h-[54px] px-3.5">
                <StatusIcon mission={mission} />
              </td>
              <td className="w-full max-w-0 px-3.5">
                {mission.locked ? (
                  <span className="flex items-center gap-2.5 text-[15px] font-medium" title={mission.unlockMessage ? translateUnlock(mission.unlockMessage, language, t) : undefined}>
                    <span className="flex-none font-mono text-[12.5px] text-subtle">{mission.code}</span>
                    <b className="font-medium sm:truncate">{t(mission.title)}</b>
                  </span>
                ) : (
                  <Link
                    to={`/problems/${mission.slug}`}
                    className="group flex items-center gap-2.5 text-[15px] font-medium"
                  >
                    <span className="flex-none font-mono text-[12.5px] text-subtle">{mission.code}</span>
                    <b className="font-medium transition-colors group-hover:text-accent sm:truncate">{t(mission.title)}</b>
                  </Link>
                )}
                <div className="mt-1 flex flex-wrap gap-x-1.5 text-xs text-subtle">
                  {mission.locked ? (
                    <span className="text-warning">{mission.unlockMessage ? translateUnlock(mission.unlockMessage, language, t) : t('Locked')}</span>
                  ) : (
                    mission.tags.map((tag, index) => (
                      <span key={tag}>
                        {index > 0 ? <span className="mr-1.5">·</span> : null}
                        {t(tag)}
                      </span>
                    ))
                  )}
                </div>
              </td>
              <td
                className="hidden px-3.5 text-right font-mono text-[13px] tabular-nums text-muted sm:table-cell"
                title={t('Acceptance rates are not available yet')}
              >
                —
              </td>
              <td className="px-3.5">
                <DifficultyLabel difficulty={mission.difficulty} />
              </td>
              <td className="hidden px-3.5 text-right tabular-nums sm:table-cell">
                <span className="inline-flex items-center gap-1 text-accent">
                  <StarIcon className="size-3.5" />
                  {mission.baseXp}
                </span>
              </td>
              <td className="w-[50px] px-1">
                <button
                  type="button"
                  disabled
                  title={t('Saving missions is not available yet')}
                  aria-label={t('Save mission')}
                  className="grid size-[34px] place-items-center rounded-[9px] text-subtle opacity-60"
                >
                  <BookmarkIcon className="size-[18px]" />
                </button>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
})
