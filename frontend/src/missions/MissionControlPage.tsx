import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ProblemDetailAlert } from '../components/ProblemDetailAlert'
import { useLanguage } from '../i18n/languageContext'
import {
  dailyMission,
  filterMissions,
  isStageLocked,
  nextMission,
  NO_FILTERS,
  sortMissions,
  tagCounts,
  tally,
  withUpcomingStages,
  type MissionFilters,
  type SortKey,
} from './catalog'
import { MissionHero, SectorCards, StageBar } from './MissionHero'
import { ProgressPanel, SavedPanel, StreakPanel } from './MissionRail'
import { MissionTable, MissionTools, TagChips } from './MissionTable'
import { useMissionCatalog } from './useMissionCatalog'
import { useProgress } from './useProgress'

/** The deep blue of the hero band, with the stars of the prototype. */
const BAND =
  'bg-[radial-gradient(50%_80%_at_92%_-10%,rgb(56_189_248/0.3),transparent_70%),radial-gradient(40%_70%_at_0%_110%,rgb(129_140_248/0.25),transparent_70%),linear-gradient(160deg,#0d1f3c_0%,#111a3f_55%,#0a1124_100%)]'

function Skeleton() {
  return (
    <div className="animate-pulse space-y-6" role="status" aria-label="Loading missions">
      <div className="h-72 rounded-[26px] bg-base-200" />
      <div className="grid gap-6 lg:grid-cols-[minmax(0,1fr)_320px]">
        <div className="h-96 rounded-xl bg-base-200" />
        <div className="h-96 rounded-xl bg-base-200" />
      </div>
    </div>
  )
}

/** Mission Control: the hero, the stages and sectors, and the list of missions with its filters. */
export function MissionControlPage() {
  const { t } = useLanguage()
  const navigate = useNavigate()
  const catalog = useMissionCatalog()
  const progress = useProgress()
  const searchRef = useRef<HTMLInputElement>(null)

  const [chosenStage, setChosenStage] = useState<string | null>(null)
  const [filters, setFilters] = useState<MissionFilters>(NO_FILTERS)
  const [sort, setSort] = useState<SortKey>('order')
  const [now] = useState(() => new Date())

  // The "/" key jumps to the search box, like in the prototype.
  useEffect(() => {
    function onKey(event: KeyboardEvent) {
      const target = event.target as HTMLElement | null
      if (event.key !== '/' || event.ctrlKey || event.metaKey || event.altKey) return
      if (target?.matches('input, textarea, select, [contenteditable="true"]')) return
      event.preventDefault()
      searchRef.current?.focus()
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [])

  if (catalog.isPending) return <Skeleton />
  if (catalog.isError) {
    return (
      <div className="space-y-4">
        <ProblemDetailAlert error={catalog.error} />
        <button type="button" className="btn btn-sm" onClick={() => void catalog.refetch()}>
          {t('Try again')}
        </button>
      </div>
    )
  }

  const stages = catalog.data
  if (stages.length === 0) {
    return (
      <section className="py-16 text-center">
        <h1 className="text-3xl font-semibold tracking-tight">{t('Mission Control')}</h1>
        <p className="mt-3 text-muted">{t('No missions are published yet. Come back soon.')}</p>
      </section>
    )
  }

  // The tabs also show the next stages of the course, closed, even when the API does not list them yet.
  const shown = withUpcomingStages(stages)
  const stage = shown.find((candidate) => candidate.id === chosenStage) ?? stages.find((candidate) => !isStageLocked(candidate)) ?? stages[0]
  const stageIndex = shown.indexOf(stage)
  // A stage that is not open yet has no missions: the list below keeps showing the stage that is open, like the prototype.
  const current = stage.upcoming ? (stages.find((candidate) => !isStageLocked(candidate)) ?? stages[0]) : stage
  const before = stageIndex > 0 ? shown[stageIndex - 1] : undefined
  const rows = sortMissions(filterMissions(current.missions, filters, t), sort)
  const next = nextMission([current])
  const dailyPick = dailyMission(current.missions, now)
  const dailySector = current.sectors.find((sector) => sector.id === dailyPick?.sectorId)
  const openMissions = current.missions.filter((mission) => !mission.locked)
  const daysInOrbit = progress.data?.currentStreak

  function chooseStage(stageId: string) {
    setChosenStage(stageId)
    setFilters(NO_FILTERS)
  }

  function randomMission() {
    const unsolved = openMissions.filter((mission) => !mission.solved)
    const pool = unsolved.length > 0 ? unsolved : openMissions
    const pick = pool[Math.floor(Math.random() * pool.length)]
    if (pick) navigate(`/problems/${pick.slug}`)
  }

  return (
    <div className="pb-24">
      <section className={`relative overflow-hidden rounded-[26px] px-[30px] pb-[26px] pt-[30px] text-band-content ring-1 ring-white/[0.06] ${BAND}`}>
        <MissionHero
          stage={current}
          next={next}
          daysInOrbit={daysInOrbit}
          onRandom={randomMission}
          canRandom={openMissions.length > 0}
          daily={dailyPick && dailySector ? { mission: dailyPick, sectorName: dailySector.name, sectorPosition: dailySector.position } : undefined}
          now={now}
        />
        <StageBar stages={shown} selected={stage.id} onSelect={chooseStage} />
        <SectorCards
          stage={stage}
          previousStage={before}
          previousTally={before ? tally(before.missions) : undefined}
          selectedSector={filters.sectorId}
          onSelect={(sectorId) => setFilters({ ...filters, sectorId })}
        />
      </section>

      <div className="mt-6 grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_320px]">
        <div className="min-w-0">
          <TagChips
            tags={tagCounts(current.missions)}
            total={current.missions.length}
            selected={filters.tag}
            onSelect={(tag) => setFilters({ ...filters, tag })}
          />
          <MissionTools filters={filters} sort={sort} onFilters={setFilters} onSort={setSort} searchRef={searchRef} />
          <MissionTable missions={rows} />
          <div className="flex flex-wrap justify-between gap-2 px-0.5 py-3 text-[13px] text-subtle">
            <span>
              {t('Showing')} {rows.length} {t('of')} {current.missions.length} {t('missions')}
            </span>
            <span>{t('Acceptance rates are not available yet.')}</span>
          </div>
        </div>
        <aside className="flex flex-col gap-3.5 lg:sticky lg:top-24">
          <ProgressPanel missions={current.missions} />
          <StreakPanel progress={progress.data} now={now} />
          <SavedPanel />
        </aside>
      </div>
    </div>
  )
}
