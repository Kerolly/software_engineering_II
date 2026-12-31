import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  archiveCurriculumItem,
  createCurriculumItem,
  moveCurriculumItem,
  openStage,
  renameCurriculumItem,
} from '../../api/mock/adminApi'
import type { AdminLanguage, CurriculumKind } from '../../api/mock/adminTypes'
import { useAdminAction } from '../../components/admin/adminQueries'
import { placeSectors, useCurriculum, type PlacedSector } from '../../components/admin/curriculum'
import { DifficultyTag, LoadError, Loading, MiniButton, PageHeader, Pill, SampleDataNote } from '../../components/admin/ui'
import { MoreIcon, PlusIcon } from '../../components/landing/icons'
import { SECTORS } from '../../components/landing/landingData'
import { SectorPlanet } from '../../components/landing/SectorPlanet'
import { ProblemDetailAlert } from '../../components/ProblemDetailAlert'
import { PythonBadge } from '../../components/PythonBadge'

type Editing =
  | { action: 'create'; kind: CurriculumKind; parentId?: string }
  | { action: 'rename' | 'archive'; kind: CurriculumKind; id: string; name: string }

export function AdminCurriculumPage() {
  const { data: languages, error, refetch } = useCurriculum()
  const [languageId, setLanguageId] = useState<string>()
  const [editing, setEditing] = useState<Editing | null>(null)
  const action = useAdminAction()
  const language = languages?.find((item) => item.id === languageId) ?? languages?.[0]

  const menu = (kind: CurriculumKind, item: { id: string; name: string }, isArchived: boolean, siblings: { id: string }[]) => (
    <ItemMenu
      name={item.name}
      actions={[
        { label: 'Rename', run: () => setEditing({ action: 'rename', kind, id: item.id, name: item.name }) },
        {
          label: 'Move up',
          isDisabled: siblings[0]?.id === item.id,
          run: () => action.mutate(() => moveCurriculumItem(kind, item.id, -1)),
        },
        {
          label: 'Move down',
          isDisabled: siblings.at(-1)?.id === item.id,
          run: () => action.mutate(() => moveCurriculumItem(kind, item.id, 1)),
        },
        isArchived
          ? { label: 'Restore', run: () => action.mutate(() => archiveCurriculumItem(kind, item.id, false)) }
          : { label: 'Archive', run: () => setEditing({ action: 'archive', kind, id: item.id, name: item.name }) },
      ]}
    />
  )

  return (
    <>
      <SampleDataNote />
      <PageHeader title="Curriculum" intro="Languages, stages and sectors. Problems are placed inside a sector.">
        {language && (
          <button
            type="button"
            onClick={() => setEditing({ action: 'create', kind: 'stage', parentId: language.id })}
            className="btn h-9 min-h-9 rounded-lg border-line-strong bg-base-300 px-3.5 text-sm font-semibold"
          >
            <PlusIcon />
            New stage
          </button>
        )}
      </PageHeader>

      {error && !languages && <LoadError error={error} retry={refetch} />}
      {!error && !languages && <Loading />}
      {action.error && <ProblemDetailAlert error={action.error} className="mt-5" />}

      {languages && (
        <div role="group" aria-label="Language" className="mt-6 flex flex-wrap items-center gap-2">
          {languages.map((item) => (
            <button
              key={item.id}
              type="button"
              aria-pressed={item === language}
              onClick={() => setLanguageId(item.id)}
              className="flex h-10 cursor-pointer items-center gap-2 rounded-[10px] border border-line bg-base-200 px-3.5 text-sm font-medium aria-pressed:border-primary aria-pressed:bg-primary/10"
            >
              {item.id === 'python' && <PythonBadge />}
              {item.name}
              <small className="text-xs font-normal text-subtle">
                {item.isArchived ? 'Archived' : item.isEnabled ? 'Enabled' : 'Needs a runner'}
              </small>
            </button>
          ))}
          {language && menu('language', language, language.isArchived, languages)}
          <MiniButton onClick={() => setEditing({ action: 'create', kind: 'language' })}>
            <PlusIcon />
            Language
          </MiniButton>
        </div>
      )}

      {language && !language.isEnabled && (
        <div className="mt-4 max-w-[640px] rounded-box border border-dashed border-line-strong p-7">
          <b>{language.name} is not enabled yet</b>
          <p className="mt-1.5 text-sm leading-relaxed text-muted">
            You can prepare its stages, but learners cannot open it. The grader needs a runner for this language first.
          </p>
        </div>
      )}
      {language && (
        <Stages
          language={language}
          menu={menu}
          onAddSector={(parentId) => setEditing({ action: 'create', kind: 'sector', parentId })}
          onGoLive={(id) => action.mutate(() => openStage(id))}
        />
      )}

      {editing && <EditDialog editing={editing} onClose={() => setEditing(null)} />}
    </>
  )
}

type Menu = (kind: CurriculumKind, item: { id: string; name: string }, isArchived: boolean, siblings: { id: string }[]) => React.ReactNode

function Stages(props: { language: AdminLanguage; menu: Menu; onAddSector: (stageId: string) => void; onGoLive: (stageId: string) => void }) {
  const { language, menu } = props
  const placed = placeSectors([language])
  const shown = language.stages.filter((stage) => stage.status !== 'ARCHIVED')

  if (language.stages.length === 0) return <p className="mt-4 text-sm text-muted">No stages yet.</p>

  return language.stages.map((stage) => {
    const sectors = placed.filter((sector) => sector.stage === stage)
    const number = shown.indexOf(stage) + 1
    const problemCount = sectors.reduce((sum, sector) => sum + countOf(sector), 0)
    const [tone, status] = { LIVE: ['good', 'Live'], DRAFT: ['neutral', 'Draft'], ARCHIVED: ['bad', 'Archived'] }[stage.status] as [
      'good' | 'neutral' | 'bad',
      string,
    ]
    return (
      <section key={stage.id} aria-label={stage.name} className="mt-4 rounded-box border border-line bg-base-200">
        <header className="flex flex-wrap items-center gap-2.5 border-b border-line px-[18px] py-3.5">
          {number > 0 && <span className="font-mono text-[11px] uppercase tracking-[0.08em] text-primary">Stage {number}</span>}
          <h2 className="font-semibold">{stage.name}</h2>
          <Pill tone={tone}>{status}</Pill>
          <span className="text-[13px] text-subtle">
            {sectors.length} {sectors.length === 1 ? 'sector' : 'sectors'} · {problemCount} {problemCount === 1 ? 'problem' : 'problems'}
          </span>
          <span className="ml-auto flex gap-1.5">
            {stage.status !== 'ARCHIVED' && (
              <MiniButton label={`Add a sector to ${stage.name}`} onClick={() => props.onAddSector(stage.id)}>
                <PlusIcon />
                Sector
              </MiniButton>
            )}
            {stage.status === 'DRAFT' && (
              <MiniButton label={`Open ${stage.name} for learners`} onClick={() => props.onGoLive(stage.id)}>
                Go live
              </MiniButton>
            )}
            {menu('stage', stage, stage.status === 'ARCHIVED', language.stages)}
          </span>
        </header>
        <ol className="p-1.5">
          {sectors.map((sector) => (
            <SectorRow key={sector.id} sector={sector}>
              {menu('sector', sector, sector.isArchived, stage.sectors)}
            </SectorRow>
          ))}
          {sectors.length === 0 && <li className="px-3 py-2 text-[13px] text-muted">No sectors yet.</li>}
        </ol>
        {number > 1 && <p className="px-[18px] pb-3.5 text-[13px] text-subtle">Opens for learners after Stage {number - 1} is complete.</p>}
      </section>
    )
  })
}

const countOf = ({ problemCounts: { EASY, MEDIUM, HARD } }: PlacedSector) => EASY + MEDIUM + HARD

function SectorRow({ sector, children }: { sector: PlacedSector; children: React.ReactNode }) {
  const navigate = useNavigate()
  const isLive = sector.stage.status === 'LIVE' && sector.number !== null
  const look = SECTORS[(Number(sector.number ?? 1) - 1) % SECTORS.length].planet

  return (
    <li className="flex items-center gap-3 rounded-lg px-3 py-2 hover:bg-base-300">
      <span className={isLive ? '' : 'opacity-60 grayscale'}>
        <SectorPlanet look={look} size={28} />
      </span>
      <span className="w-7 font-mono text-[12.5px] text-subtle max-sm:hidden">{sector.number ?? '–'}</span>
      <b className="min-w-0 flex-1 truncate text-[14.5px] font-medium">{sector.name}</b>
      {sector.isArchived ? (
        <Pill tone="bad">Archived</Pill>
      ) : (
        <>
          <span className="flex gap-3 text-[13px] text-muted max-sm:hidden">
            {countOf(sector) === 0
              ? 'No problems yet'
              : (['EASY', 'MEDIUM', 'HARD'] as const).map((difficulty) => (
                  <DifficultyTag key={difficulty} value={difficulty}>
                    <span className="sr-only">{difficulty.toLowerCase()}: </span>
                    {sector.problemCounts[difficulty]}
                  </DifficultyTag>
                ))}
          </span>
          {sector.number && (
            <MiniButton
              label={`Add a problem to ${sector.name}`}
              onClick={() => navigate(`/admin/problems/new?sector=${encodeURIComponent(sector.id)}`)}
            >
              <PlusIcon />
              Problem
            </MiniButton>
          )}
        </>
      )}
      {children}
    </li>
  )
}

function ItemMenu({ name, actions }: { name: string; actions: { label: string; isDisabled?: boolean; run: () => void }[] }) {
  const ref = useRef<HTMLDetailsElement>(null)
  const close = () => {
    if (ref.current) ref.current.open = false
  }

  return (
    <details
      ref={ref}
      onBlur={(event) => !event.currentTarget.contains(event.relatedTarget) && close()}
      onKeyDown={(event) => event.key === 'Escape' && close()}
      className="dropdown dropdown-end"
    >
      <summary
        aria-label={`More actions for ${name}`}
        className="grid size-[30px] cursor-pointer list-none place-items-center rounded-md text-muted hover:bg-neutral hover:text-base-content"
      >
        <MoreIcon />
      </summary>
      {/* tabIndex: a click between two buttons must not count as leaving the menu. */}
      <ul tabIndex={-1} className="dropdown-content z-10 mt-1 w-36 rounded-lg border border-line-strong bg-base-200 p-1 shadow-xl outline-hidden">
        {actions.map(({ label, isDisabled, run }) => (
          <li key={label}>
            <button
              type="button"
              disabled={isDisabled}
              onClick={() => {
                close()
                run()
              }}
              className="w-full cursor-pointer rounded-md px-2.5 py-1.5 text-left text-sm hover:bg-base-300 disabled:cursor-not-allowed disabled:opacity-40"
            >
              {label}
            </button>
          </li>
        ))}
      </ul>
    </details>
  )
}

/** One window for the three kinds: the name of a new or renamed item, or the confirmation of an archive. */
function EditDialog({ editing, onClose }: { editing: Editing; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null)
  const action = useAdminAction()
  const { kind } = editing
  const isArchive = editing.action === 'archive'
  const title =
    editing.action === 'create' ? `New ${kind}` : isArchive ? `Archive ${editing.name}?` : `Rename ${editing.name}`

  useEffect(() => ref.current?.showModal(), [])

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const name = String(new FormData(event.currentTarget).get('name') ?? '')
    action.mutate(
      () =>
        editing.action === 'create'
          ? createCurriculumItem(kind, name, editing.parentId)
          : editing.action === 'rename'
            ? renameCurriculumItem(kind, editing.id, name)
            : archiveCurriculumItem(kind, editing.id, true),
      { onSuccess: onClose },
    )
  }

  return (
    <dialog
      ref={ref}
      aria-label={title}
      onClose={onClose}
      className="m-auto w-[min(420px,calc(100%-32px))] rounded-box border border-line-strong bg-base-200 p-5 text-base-content shadow-2xl backdrop:bg-black/50"
    >
      <form onSubmit={submit}>
        <h2 className="text-lg font-semibold">{title}</h2>
        {isArchive ? (
          <p className="mt-2 text-sm text-muted">Learners will no longer see it or the problems inside. You can restore it later.</p>
        ) : (
          <label className="mt-3 block text-[13px] font-medium text-muted">
            Name
            <input
              name="name"
              required
              autoFocus
              maxLength={60}
              defaultValue={editing.action === 'rename' ? editing.name : ''}
              className="input mt-1.5 w-full rounded-lg border-line bg-base-100 text-[15px] text-base-content"
            />
          </label>
        )}
        {action.error && <ProblemDetailAlert error={action.error} className="mt-3" />}
        <div className="mt-5 flex justify-end gap-2">
          <button type="button" onClick={onClose} className="btn btn-ghost btn-sm rounded-lg">
            Cancel
          </button>
          <button type="submit" disabled={action.isPending} className={`btn btn-sm rounded-lg ${isArchive ? 'btn-error' : 'btn-primary'}`}>
            {isArchive ? 'Archive' : 'Save'}
          </button>
        </div>
      </form>
    </dialog>
  )
}
