import { useEffect, useRef, type CSSProperties, type ReactNode } from 'react'
import { Link } from 'react-router-dom'
import type { ProblemResponse, Reward, Stage, Unlock } from '../api/generated/client/model'
import { ArrowRightIcon, CheckIcon, FlameIcon, StarIcon } from './landing/icons'
import { PatchBadge } from './landing/PatchBadge'

interface MissionCompleteProps {
  /** The problem as it was before the Submit: `solved` tells a first solve from a repeated one. */
  problem: ProblemResponse
  /** The reward of the submission just made, never of one opened from the history. */
  reward: Reward
  testCount: number
  /** The problem list, refreshed after the solve so that the locks are current. */
  stages: Stage[]
  onClose: () => void
}

const title = (name = '') => name.charAt(0) + name.slice(1).toLowerCase()
const two = (n = 0) => String(n).padStart(2, '0')

/** Where the problem sits and the one after it: next in the sector, then first of the next sector. */
function locate(stages: Stage[], problem: ProblemResponse) {
  const all = stages
    .filter((stage) => stage.language === problem.language)
    .flatMap((stage) => stage.sectors ?? [])
    .flatMap((sector) => (sector.problems ?? []).map((item) => ({ sector, item })))
  const index = all.findIndex(({ item }) => item.slug === problem.slug)
  return { here: all[index], next: index < 0 ? undefined : all[index + 1]?.item }
}

function unlockText({ type, stageName, problems }: Unlock) {
  if (type === 'STAGE') return `New stage: ${stageName}`
  if (type === 'STREAK_FREEZE') return 'A streak freeze'
  return `${problems} ${title(type)} ${problems === 1 ? 'mission' : 'missions'} across all sectors`
}

// shortcut: #86 adds LockIcon to landing/icons; use that one once it is merged.
const lock = (
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" aria-hidden="true" className="size-4">
    <rect x="5.5" y="10.5" width="13" height="9.5" rx="2.5" />
    <path d="M8.5 10.5V8a3.5 3.5 0 0 1 7 0v2.5" />
  </svg>
)

const well = (color: string, icon: ReactNode) => (
  <span className={`grid size-[30px] flex-none place-items-center rounded-lg bg-white/5 ${color}`}>{icon}</span>
)

interface TileProps {
  icon: ReactNode
  label: string
  wide?: boolean
  children: ReactNode
}

function Tile({ icon, label, wide, children }: TileProps) {
  return (
    <li
      className={`flex items-center gap-2.5 rounded-[10px] border border-white/5 bg-black/20 px-3 py-2.5 ${wide ? 'min-[441px]:col-span-2' : ''}`}
    >
      {icon}
      <span>
        <span className="block text-xs text-band-muted">{label}</span>
        <span className="block text-sm font-medium">{children}</span>
      </span>
    </li>
  )
}

export function MissionComplete({ problem, reward, testCount, stages, onClose }: MissionCompleteProps) {
  const dialogRef = useRef<HTMLDialogElement>(null)
  const show = !problem.solved

  useEffect(() => {
    if (show && !dialogRef.current?.open) dialogRef.current?.showModal()
  }, [show])

  if (!show) return null

  const { here, next } = locate(stages, problem)
  const { xpEarned = 0, totalXp = 0, rankXp = 0, nextRank, newBadges = [], unlocked = [] } = reward
  const hints = problem.revealedHints ?? 0
  const nextXp = nextRank?.totalXp
  const progress = nextXp ? Math.min(100, Math.max(0, ((totalXp - rankXp) / (nextXp - rankXp)) * 100)) : 100

  // The bar grows from where it was before this solve, or from empty after a rank up.
  const from = reward.newRank || !nextXp ? 0 : Math.max(0, ((totalXp - xpEarned - rankXp) / (nextXp - rankXp)) * 100)

  // close() first: it gives the focus back to where it was.
  const close = () => {
    dialogRef.current?.close()
    onClose()
  }

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby="mission-complete-title"
      onClose={onClose}
      className="m-auto w-[min(440px,calc(100%-32px))] rounded-[18px] border border-white/10 bg-band p-6 text-band-content shadow-2xl backdrop:bg-black/60 backdrop:backdrop-blur-md motion-safe:animate-[mission-in_.4s_var(--ease-kodeling)]"
    >
      <button
        type="button"
        onClick={close}
        aria-label="Close"
        className="absolute top-3.5 right-3.5 size-8 cursor-pointer rounded-lg text-xl text-band-muted hover:bg-white/10"
      >
        ×
      </button>

      <div className="flex items-center gap-3.5 pr-8">
        <span className="grid size-12 flex-none place-items-center rounded-full bg-[#38bdf8] text-[#0a0e18]">
          <CheckIcon className="size-6" />
        </span>
        <div>
          {here && (
            <p className="font-mono text-[11px] tracking-wider text-[#7dd3fc] uppercase">
              {here.sector.name} · {two(here.sector.position)}.{two(here.item.position)}
            </p>
          )}
          <h2 id="mission-complete-title" className="text-2xl font-semibold tracking-tight">
            Mission complete
          </h2>
          <p className="text-[13.5px] text-band-muted">
            {problem.title} · all {testCount} tests passed
          </p>
        </div>
      </div>

      <p className="mt-5 flex items-baseline gap-2.5 text-[#f5b83d]">
        <span className="text-5xl font-semibold tracking-tight tabular-nums">+{xpEarned}</span>
        <span className="flex items-center gap-1 text-sm font-medium">
          <StarIcon className="size-3.5" />
          Stardust
        </span>
      </p>
      {hints > 0 ? (
        <p className="mt-1 text-xs text-band-muted">
          {hints} {hints === 1 ? 'hint' : 'hints'} used · base reward {problem.baseXp}
        </p>
      ) : (
        xpEarned < (problem.baseXp ?? 0) && <p className="mt-1 text-xs text-band-muted">Daily Stardust limit reached</p>
      )}

      {reward.newRank && <p className="mt-3 font-semibold text-[#7dd3fc]">Rank up: {title(reward.newRank)}!</p>}
      <div className="mt-3 flex items-baseline justify-between text-[13px] text-band-muted">
        <span className="text-sm font-medium text-band-content">{title(reward.rank)}</span>
        <span>
          {nextXp ? `${totalXp} / ${nextXp} · ${nextXp - totalXp} to ${title(nextRank?.rank)}` : `${totalXp} · top rank`}
        </span>
      </div>
      <div
        role="progressbar"
        aria-label="Progress to the next rank"
        aria-valuenow={Math.round(progress)}
        className="mt-1.5 h-1 overflow-hidden rounded-full bg-white/10"
      >
        <div
          className="h-full bg-[#38bdf8] motion-safe:animate-[rank-fill_.8s_var(--ease-kodeling)_.2s_both]"
          style={{ width: `${progress}%`, '--from': `${from}%` } as CSSProperties}
        />
      </div>

      <ul className="mt-4 grid gap-2 min-[441px]:grid-cols-2">
        {newBadges.map((badge) => (
          // Badge codes are KD-01 to KD-06, in the order of the patch drawings.
          <Tile key={badge.code} icon={<PatchBadge index={Number(badge.code?.slice(3)) - 1} size={44} />} label="Patch earned">
            {badge.name}
          </Tile>
        ))}
        {/* The streak sits next to the last patch; alone on its row, it takes the whole row. */}
        <Tile icon={well('text-[#fb923c]', <FlameIcon />)} label="Days in orbit" wide={newBadges.length % 2 === 0}>
          {reward.streak} · today counted
        </Tile>
        {unlocked.map((unlock) => (
          <Tile key={`${unlock.type}-${unlock.stageName}`} icon={well('text-[#f59e0b]', lock)} label="Unlocked" wide>
            {unlockText(unlock)}
          </Tile>
        ))}
      </ul>

      <div className="mt-5 flex gap-2 max-[440px]:flex-col">
        {next && !next.locked && (
          <Link to={`/problems/${next.slug}`} onClick={close} className="btn h-auto min-h-11 flex-[1.6] border-0 py-2 max-[440px]:flex-none bg-white text-[#0a0e18]">
            Next: {next.title}
            <ArrowRightIcon className="size-4" />
          </Link>
        )}
        <Link to="/problems" onClick={close} className="btn btn-ghost h-11 flex-1 max-[440px]:flex-none text-band-content hover:bg-white/10 max-[440px]:bg-white/10">
          Back to the map
        </Link>
      </div>
    </dialog>
  )
}
