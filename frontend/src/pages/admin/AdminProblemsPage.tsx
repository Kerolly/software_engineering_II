import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  archiveAdminProblem,
  dryRunAdminProblem,
  getAdminProblem,
  getAdminProblemCounts,
  listAdminProblems,
  publishAdminProblem,
} from '../../api/mock/adminApi'
import type { ProblemStatus } from '../../api/mock/adminTypes'
import { ADMIN_KEY, useAdminAction, useRewardRules } from '../../components/admin/adminQueries'
import { placeCode, placeSectors, useCurriculum } from '../../components/admin/curriculum'
import {
  Cell,
  DifficultyTag,
  IconButton,
  Inspector,
  InspectorTitle,
  Kpis,
  ListState,
  LoadError,
  Loading,
  PageHeader,
  Row,
  SampleDataNote,
  SearchField,
  Segmented,
  TableFrame,
} from '../../components/admin/ui'
import { CircleCheckIcon, EditIcon, EyeIcon, PlayIcon, PlusIcon, StarIcon } from '../../components/landing/icons'
import { ProblemDetailAlert } from '../../components/ProblemDetailAlert'
import { PythonBadge } from '../../components/PythonBadge'
import { DryRunSummary } from './DryRunSummary'
import { ProblemStatusPill } from './ProblemStatusPill'

export function AdminProblemsPage() {
  const navigate = useNavigate()
  const [search, setSearch] = useState('')
  const [filter, setFilter] = useState<'ALL' | ProblemStatus>('ALL')
  const [page, setPage] = useState(0)
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const dryRun = useAdminAction()

  const params = { search, status: filter === 'ALL' ? undefined : filter, page }
  const list = useQuery({
    queryKey: [ADMIN_KEY, 'problems', params],
    queryFn: () => listAdminProblems(params),
    placeholderData: keepPreviousData,
  })
  const { data: counts } = useQuery({ queryKey: [ADMIN_KEY, 'problem-counts'], queryFn: getAdminProblemCounts })
  const { data: languages } = useCurriculum()
  const sectors = new Map(placeSectors(languages ?? []).map((sector) => [sector.id, sector]))

  function select(id: string) {
    dryRun.reset()
    setSelectedId(id)
  }
  function runReference(id: string) {
    select(id)
    dryRun.mutate(async () => dryRunAdminProblem(id, (await getAdminProblem(id)).content.referenceSolution))
  }

  return (
    <div className={selectedId ? 'xl:pr-[340px]' : ''}>
      <SampleDataNote />
      <PageHeader title="Problems" intro="Write, validate and publish missions.">
        <button
          type="button"
          onClick={() => navigate('/admin/problems/new')}
          className="btn btn-primary h-9 min-h-9 rounded-lg px-3.5 text-sm font-semibold"
        >
          <PlusIcon />
          New problem
        </button>
      </PageHeader>
      <Kpis
        items={[
          { label: 'Problems', value: counts?.all },
          { label: 'Published', value: counts?.published, color: 'text-success' },
          { label: 'Drafts', value: counts?.drafts },
          { label: 'Archived', value: counts?.archived, color: 'text-subtle' },
        ]}
      />
      <div className="flex flex-wrap gap-3">
        <SearchField
          label="Search problems"
          value={search}
          onChange={(value) => {
            setSearch(value)
            setPage(0)
          }}
        />
        <Segmented
          label="Status"
          value={filter}
          options={[
            { value: 'ALL', label: 'All' },
            { value: 'PUBLISHED', label: 'Published' },
            { value: 'DRAFT', label: 'Drafts' },
            { value: 'ARCHIVED', label: 'Archived' },
          ]}
          onChange={(value) => {
            setFilter(value)
            setPage(0)
          }}
          className="max-sm:w-full max-sm:[&_button]:px-1"
        />
      </div>

      {list.data && list.data.items.length > 0 && (
        <TableFrame>
          <thead>
            <tr>
              {!selectedId && <th>Slug</th>}
              <th>Title</th>
              <th>Placement</th>
              <th>Difficulty</th>
              <th>Status</th>
              <th>Reference</th>
              <th className="text-right">Solves</th>
              <th className={selectedId ? 'xl:hidden' : ''}>
                <span className="sr-only">Actions</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {list.data.items.map((problem) => {
              const sector = sectors.get(problem.sectorId)
              const title = problem.title || 'Untitled problem'
              return (
                <Row key={problem.id} isSelected={problem.id === selectedId} onSelect={() => select(problem.id)}>
                  {!selectedId && (
                    <Cell label="Slug" className="font-mono text-[13px] text-subtle">
                      {problem.slug ?? '–'}
                    </Cell>
                  )}
                  <Cell label="Title">
                    <button type="button" className="cursor-pointer text-left font-medium">
                      {title}
                    </button>
                  </Cell>
                  <Cell label="Placement" className="text-muted">
                    <span className="flex items-center gap-2 whitespace-nowrap">
                      {sector?.language.id === 'python' && <PythonBadge />}
                      <span className="font-mono text-[13px]">{placeCode(sector, problem.position)}</span>
                      {sector?.name}
                    </span>
                  </Cell>
                  <Cell label="Difficulty">
                    <DifficultyTag value={problem.difficulty} />
                  </Cell>
                  <Cell label="Status">
                    <ProblemStatusPill status={problem.status} />
                    {problem.hasDraftChanges && <span className="ml-2 text-xs text-subtle">+ draft</span>}
                  </Cell>
                  <Cell label="Reference">
                    <Reference isValidated={problem.isReferenceValidated} />
                  </Cell>
                  <Cell label="Solves" className="text-right tabular-nums">
                    {problem.solveCount}
                  </Cell>
                  {/* The open details have the same actions, and the table needs the room. */}
                  <Cell label="" className={selectedId ? 'xl:hidden' : ''}>
                    <div className="flex justify-end gap-0.5 transition-opacity group-focus-within:opacity-100 group-hover:opacity-100 md:opacity-0">
                      <IconButton label={`Preview ${title}`} onClick={() => navigate(`/admin/problems/${problem.id}?preview`)}>
                        <EyeIcon />
                      </IconButton>
                      <IconButton label={`Dry run ${title}`} onClick={() => runReference(problem.id)}>
                        <PlayIcon />
                      </IconButton>
                      <IconButton label={`Edit ${title}`} onClick={() => navigate(`/admin/problems/${problem.id}`)}>
                        <EditIcon />
                      </IconButton>
                    </div>
                  </Cell>
                </Row>
              )
            })}
          </tbody>
        </TableFrame>
      )}
      <ListState query={list} empty="No problems match." onPage={setPage} />

      {selectedId && (
        <ProblemInspector
          key={selectedId}
          id={selectedId}
          place={(sectorId, position) => {
            const sector = sectors.get(sectorId)
            return sector ? `${sector.language.name} · Stage ${sector.stageNumber ?? '–'} · ${sector.name} · #${position}` : '–'
          }}
          onClose={() => setSelectedId(null)}
          onDryRun={() => runReference(selectedId)}
          dryRun={dryRun}
        />
      )}
    </div>
  )
}

function Reference({ isValidated }: { isValidated: boolean }) {
  return isValidated ? (
    <span className="inline-flex items-center gap-1.5 text-success">
      <CircleCheckIcon />
      Validated
    </span>
  ) : (
    <span className="text-muted">Not run</span>
  )
}

function ProblemInspector(props: {
  id: string
  place: (sectorId: string, position: number) => string
  onClose: () => void
  onDryRun: () => void
  dryRun: ReturnType<typeof useAdminAction>
}) {
  const navigate = useNavigate()
  const change = useAdminAction()
  const rules = useRewardRules()
  const { data: problem, error, refetch } = useQuery({
    queryKey: [ADMIN_KEY, 'problem', props.id],
    queryFn: () => getAdminProblem(props.id),
  })

  if (!problem) {
    return (
      <Inspector label="Problem details" top={<span />} onClose={props.onClose}>
        {error ? <LoadError error={error} retry={refetch} /> : <Loading />}
      </Inspector>
    )
  }

  const { status } = problem
  const canPublish = status !== 'PUBLISHED' && problem.isReferenceValidated
  const facts: [string, React.ReactNode][] = [
    ['Placement', props.place(problem.sectorId, problem.position)],
    ['Difficulty', <DifficultyTag key="d" value={problem.difficulty} />],
    [
      'Reward',
      <span key="r" className="inline-flex items-center gap-1.5 font-semibold">
        <StarIcon className="size-4 text-accent" />
        {rules ? `${rules.reward(problem.difficulty)} Stardust` : '–'}
      </span>,
    ],
    ['Tests', problem.testCount],
    ['Solves', problem.solveCount],
    ['Reference solution', <Reference key="v" isValidated={problem.isReferenceValidated} />],
  ]

  return (
    <Inspector label="Problem details" top={<ProblemStatusPill status={status} />} onClose={props.onClose}>
      <h2 className="mt-3.5 text-2xl font-bold tracking-[-0.02em]">{problem.title || 'Untitled problem'}</h2>
      <p className="mt-1 font-mono text-[13px] text-subtle">{problem.slug ?? 'no slug yet'}</p>
      <dl className="mt-5 divide-y divide-line rounded-xl bg-neutral text-sm">
        {facts.map(([label, value]) => (
          <div key={label} className="flex min-h-[46px] items-center justify-between gap-3 px-3.5 py-2">
            <dt className="shrink-0 text-muted">{label}</dt>
            <dd className="text-right">{value}</dd>
          </div>
        ))}
      </dl>

      <InspectorTitle>Status</InspectorTitle>
      {/* The allowed steps are the ones of docs/design/states.md: a published problem never becomes a draft again. */}
      <Segmented
        label="Problem status"
        value={status}
        className="flex w-full [&_button]:px-1"
        options={[
          { value: 'DRAFT', label: 'Draft', disabled: status !== 'DRAFT' },
          { value: 'PUBLISHED', label: 'Published', disabled: status !== 'PUBLISHED' && !canPublish },
          { value: 'ARCHIVED', label: 'Archived', disabled: status === 'DRAFT' },
        ]}
        onChange={(value) => {
          if (value === status || change.isPending) return
          change.mutate(() => (value === 'ARCHIVED' ? archiveAdminProblem(problem.id) : publishAdminProblem(problem.id)))
        }}
      />
      {status !== 'PUBLISHED' && !problem.isReferenceValidated && (
        <p className="mt-2.5 text-[13px] text-subtle">Run the reference solution before publishing.</p>
      )}
      {problem.hasDraftChanges && (
        <p className="mt-2.5 text-[13px] text-subtle">It has draft changes that learners do not see. Publish them from the editor.</p>
      )}
      {change.error && <ProblemDetailAlert error={change.error} className="mt-3" />}

      <div className="mt-6 space-y-2">
        <button
          type="button"
          disabled={props.dryRun.isPending || !problem.content.referenceSolution.trim()}
          onClick={props.onDryRun}
          className="btn w-full rounded-lg border-line-strong bg-base-300"
        >
          <PlayIcon />
          {props.dryRun.isPending ? 'Running…' : 'Dry run reference'}
        </button>
        <DryRunSummary run={props.dryRun} />
        <button type="button" onClick={() => navigate(`/admin/problems/${problem.id}`)} className="btn btn-ghost w-full rounded-lg">
          <EditIcon />
          Edit content
        </button>
        <button
          type="button"
          onClick={() => navigate(`/admin/problems/${problem.id}?preview`)}
          className="btn btn-ghost w-full rounded-lg"
        >
          <EyeIcon />
          Preview
        </button>
      </div>
    </Inspector>
  )
}
