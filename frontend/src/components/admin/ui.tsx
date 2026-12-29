import { useEffect, useRef, type ReactNode } from 'react'
import type { Difficulty } from '../../api/mock/adminTypes'
import { CloseIcon, SearchIcon } from '../landing/icons'
import { ProblemDetailAlert } from '../ProblemDetailAlert'

// The small pieces shared by the admin pages.

export function PageHeader({ title, intro, children }: { title: string; intro: string; children?: ReactNode }) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-4">
      <div>
        <h1 className="text-[32px] font-bold leading-tight tracking-[-0.03em]">{title}</h1>
        <p className="mt-1 text-[15px] text-muted">{intro}</p>
      </div>
      {children}
    </div>
  )
}

/** Without it, an admin would believe that a blocked account is really blocked. Goes away together with `api/mock`. */
export function SampleDataNote({ children }: { children?: ReactNode }) {
  return (
    <p role="note" className="mb-5 rounded-lg bg-warning/10 px-3.5 py-2.5 text-[13.5px] text-warning">
      <b className="font-semibold">Sample data.</b> The API of this page is not ready yet: nothing is sent to the server,
      and your changes are lost when you reload. {children}
    </p>
  )
}

const TONES = {
  good: 'bg-success/10 text-success',
  bad: 'bg-error/10 text-error',
  neutral: 'bg-neutral text-muted',
}

export function Pill({ tone, children }: { tone: keyof typeof TONES; children: ReactNode }) {
  return (
    <span className={`inline-flex h-[22px] items-center whitespace-nowrap rounded-md px-2 text-[12.5px] font-medium ${TONES[tone]}`}>
      {children}
    </span>
  )
}

const DIFFICULTIES: Record<Difficulty, { label: string; color: string }> = {
  EASY: { label: 'Easy', color: 'text-success' },
  MEDIUM: { label: 'Medium', color: 'text-warning' },
  HARD: { label: 'Hard', color: 'text-error' },
}

/** The coloured dot and the name of a difficulty, or a text instead of the name (a count). */
export function DifficultyTag({ value, children }: { value: Difficulty; children?: ReactNode }) {
  const { label, color } = DIFFICULTIES[value]
  return (
    <span className={`inline-flex items-center gap-1.5 whitespace-nowrap text-[13px] font-medium tabular-nums ${color}`}>
      <span aria-hidden="true" className="size-1.5 rounded-full bg-current" />
      {children ?? label}
    </span>
  )
}

export function Kpis({ items }: { items: { label: string; value: number | undefined; color?: string }[] }) {
  return (
    <dl className="my-[26px] grid grid-cols-2 gap-3 lg:grid-cols-4">
      {items.map(({ label, value, color = '' }) => (
        <div key={label} className="rounded-box border border-line bg-base-200 px-5 py-[18px]">
          <dt className="text-sm text-muted">{label}</dt>
          <dd className={`mt-1 text-[32px] font-bold leading-tight tracking-[-0.03em] tabular-nums ${color}`}>{value ?? '–'}</dd>
        </div>
      ))}
    </dl>
  )
}

interface SegmentedProps<T extends string> {
  label: string
  value: T
  options: { value: T; label: ReactNode; disabled?: boolean }[]
  onChange: (value: T) => void
  className?: string
}

export function Segmented<T extends string>({ label, value, options, onChange, className = '' }: SegmentedProps<T>) {
  return (
    <div role="group" aria-label={label} className={`inline-flex h-9 gap-0.5 rounded-lg border border-line bg-well p-0.5 ${className}`}>
      {options.map((option) => (
        <button
          key={option.value}
          type="button"
          aria-pressed={option.value === value}
          disabled={option.disabled}
          onClick={() => onChange(option.value)}
          className="flex-1 cursor-pointer rounded-md px-3.5 text-sm font-medium text-muted hover:text-base-content disabled:cursor-not-allowed disabled:opacity-50 aria-pressed:bg-base-300 aria-pressed:text-base-content aria-pressed:shadow-[0_0_0_1px_var(--k-line-strong)] aria-pressed:opacity-100"
        >
          {option.label}
        </button>
      ))}
    </div>
  )
}

export function SearchField({ label, value, onChange }: { label: string; value: string; onChange: (value: string) => void }) {
  return (
    <label className="flex h-[38px] w-full items-center gap-2.5 rounded-lg border border-line bg-neutral px-3.5 text-subtle focus-within:border-primary sm:w-[300px]">
      <SearchIcon />
      <input
        type="search"
        value={value}
        onChange={(event) => onChange(event.target.value)}
        aria-label={label}
        placeholder={label}
        className="min-w-0 flex-1 text-[15px] text-base-content outline-hidden placeholder:text-subtle"
      />
    </label>
  )
}

/** The frame of a table. On phones every row becomes a small list: see `Cell`. */
export function TableFrame({ children }: { children: ReactNode }) {
  return (
    <div className="mt-3.5 overflow-x-auto rounded-box border border-line bg-base-200">
      <table className="w-full text-left text-sm max-md:block [&_tbody]:max-md:block [&_th]:h-11 [&_th]:whitespace-nowrap [&_th]:px-4 [&_th]:text-[13px] [&_th]:font-medium [&_th]:text-muted [&_thead]:bg-well [&_thead]:max-md:hidden">
        {children}
      </table>
    </div>
  )
}

export function Row({ isSelected, onSelect, children }: { isSelected: boolean; onSelect: () => void; children: ReactNode }) {
  return (
    // The name in the row is a real button, for the keyboard. The click on the whole row is only a larger target.
    <tr
      onClick={onSelect}
      className={`group cursor-pointer border-t border-line hover:bg-base-300 max-md:block max-md:py-3 max-md:first:border-t-0 ${isSelected ? 'bg-base-300' : ''}`}
    >
      {children}
    </tr>
  )
}

export function Cell({ label, className = '', children }: { label: string; className?: string; children: ReactNode }) {
  return (
    <td
      data-label={label}
      className={`h-14 px-4 max-md:flex max-md:h-auto max-md:py-1 max-md:text-left max-md:before:w-28 max-md:before:shrink-0 max-md:before:text-[13px] max-md:before:text-subtle max-md:before:content-[attr(data-label)] ${className}`}
    >
      {children}
    </td>
  )
}

/** What stands under a list while it loads, when it fails, when it is empty, and when it has more pages. */
export function ListState(props: {
  query: { data?: { items: unknown[]; page: number; totalPages: number }; error: unknown; refetch: () => unknown }
  empty: string
  onPage: (page: number) => void
}) {
  const { data, error, refetch } = props.query
  if (error) return <LoadError error={error} retry={refetch} />
  if (!data) return <Loading />
  if (data.items.length === 0) return <p className="mt-4 text-sm text-muted">{props.empty}</p>
  if (data.totalPages <= 1) return null
  return (
    <nav aria-label="Pages" className="mt-3 flex items-center justify-end gap-3 text-sm text-muted">
      Page {data.page + 1} of {data.totalPages}
      <MiniButton disabled={data.page === 0} onClick={() => props.onPage(data.page - 1)}>
        Previous
      </MiniButton>
      <MiniButton disabled={data.page + 1 >= data.totalPages} onClick={() => props.onPage(data.page + 1)}>
        Next
      </MiniButton>
    </nav>
  )
}

export function Loading() {
  return (
    <p role="status" className="mt-6 flex items-center gap-3 text-muted">
      <span className="loading loading-spinner loading-sm" aria-hidden="true" />
      Loading…
    </p>
  )
}

export function LoadError({ error, retry }: { error: unknown; retry: () => unknown }) {
  return (
    <div className="mt-6 space-y-4">
      <ProblemDetailAlert error={error} />
      <button type="button" className="btn btn-primary btn-sm" onClick={() => void retry()}>
        Try again
      </button>
    </div>
  )
}

export function MiniButton(props: {
  tone?: keyof typeof TONES
  disabled?: boolean
  label?: string
  onClick: () => void
  children: ReactNode
}) {
  return (
    <button
      type="button"
      disabled={props.disabled}
      aria-label={props.label}
      onClick={(event) => {
        // It can stand inside a row, which has its own click.
        event.stopPropagation()
        props.onClick()
      }}
      className={`inline-flex h-[30px] cursor-pointer items-center gap-1.5 whitespace-nowrap rounded-md px-3 text-[13px] font-medium hover:brightness-110 disabled:cursor-not-allowed disabled:opacity-50 [&_svg]:size-3.5 ${
        props.tone ? TONES[props.tone] : 'bg-neutral text-base-content'
      }`}
    >
      {props.children}
    </button>
  )
}

export function IconButton({ label, onClick, children }: { label: string; onClick: () => void; children: ReactNode }) {
  return (
    <button
      type="button"
      aria-label={label}
      title={label}
      onClick={(event) => {
        event.stopPropagation()
        onClick()
      }}
      className="grid size-8 shrink-0 cursor-pointer place-items-center rounded-lg text-muted hover:bg-neutral hover:text-base-content"
    >
      {children}
    </button>
  )
}

/** The details of the selected row: a column on the right, a sheet from the bottom on smaller screens. */
export function Inspector({ label, top, onClose, children }: { label: string; top: ReactNode; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLElement>(null)
  useEffect(() => {
    if (!ref.current?.contains(document.activeElement)) ref.current?.focus()
  }, [])

  return (
    <aside
      ref={ref}
      tabIndex={-1}
      aria-label={label}
      onKeyDown={(event) => event.key === 'Escape' && onClose()}
      className="fixed inset-x-0 bottom-0 z-30 h-[78vh] overflow-y-auto rounded-t-2xl border-t border-line-strong bg-base-200 p-6 shadow-2xl outline-hidden xl:left-auto xl:top-16 xl:h-auto xl:w-[340px] xl:rounded-none xl:border-l xl:border-t-0 xl:border-line xl:shadow-none"
    >
      <div className="flex items-center justify-between">
        {top}
        <IconButton label="Close details" onClick={onClose}>
          <CloseIcon />
        </IconButton>
      </div>
      {children}
    </aside>
  )
}

export function InspectorTitle({ children }: { children: ReactNode }) {
  return <h3 className="mb-2.5 mt-6 flex items-center justify-between text-[15px] font-semibold">{children}</h3>
}
