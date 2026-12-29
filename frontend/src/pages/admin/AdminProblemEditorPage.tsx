import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState, type ReactNode } from 'react'
import { useNavigate, useParams, useSearchParams } from 'react-router-dom'
import {
  createAdminProblem,
  dryRunAdminProblem,
  getAdminProblem,
  publishAdminProblem,
  updateAdminProblem,
} from '../../api/mock/adminApi'
import type { AdminLanguage, AdminProblem, DryRun } from '../../api/mock/adminTypes'
import { ADMIN_KEY, useRewardRules } from '../../components/admin/adminQueries'
import { placeCode, placeSectors, useCurriculum } from '../../components/admin/curriculum'
import { DifficultyTag, IconButton, LoadError, Loading, MiniButton, SampleDataNote, Segmented } from '../../components/admin/ui'
import { CheckIcon, ChevronLeftIcon, CloseIcon, EyeIcon, PlayIcon, PlusIcon, StarIcon } from '../../components/landing/icons'
import { ProblemDetailAlert } from '../../components/ProblemDetailAlert'
import { PythonBadge } from '../../components/PythonBadge'
import { DryRunSummary } from './DryRunSummary'
import { LearnerPreview } from './LearnerPreview'
import { checkJson, emptyForm, isBlank, publishChecks, toContent, toForm, toSlug, type ProblemForm } from './problemForm'
import { ProblemStatusPill } from './ProblemStatusPill'

export function AdminProblemEditorPage() {
  const { id = 'new' } = useParams()
  const curriculum = useCurriculum()
  const problem = useQuery({
    queryKey: [ADMIN_KEY, 'problem', id],
    queryFn: () => getAdminProblem(id),
    enabled: id !== 'new',
  })
  const error = curriculum.error ?? problem.error

  if (curriculum.data && (id === 'new' || problem.data)) {
    // No key: after the first save the address changes from "new" to the id, and the editor must stay as it is.
    return <Editor languages={curriculum.data} initial={problem.data ?? null} />
  }
  if (error) return <LoadError error={error} retry={() => Promise.all([curriculum.refetch(), problem.refetch()])} />
  return <Loading />
}

/** What was typed and not saved, by problem id. It survives going to another page of the app, not a reload. */
const unsavedForms = new Map<string, ProblemForm>()

const FIELD =
  'w-full rounded-lg border border-line bg-base-100 px-3 text-[14.5px] font-normal text-base-content outline-hidden placeholder:text-subtle focus:border-primary focus:ring-4 focus:ring-primary/20 aria-invalid:border-error'
const INPUT = `${FIELD} h-[38px]`
const AREA = `${FIELD} py-2.5 leading-relaxed`

function Editor({ languages, initial }: { languages: AdminLanguage[]; initial: AdminProblem | null }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [query, setQuery] = useSearchParams()
  const rules = useRewardRules()
  const maxHints = Math.min(rules?.maxHints ?? 3, 3)

  const sectors = placeSectors(languages)
  const [saved, setSaved] = useState(initial)
  const [savedForm, setSavedForm] = useState<ProblemForm>(() => {
    if (initial) return toForm(initial.content)
    const open = sectors.filter((sector) => sector.number !== null)
    const sector = open.find((item) => item.id === query.get('sector')) ?? open[0]
    return emptyForm(sector?.id ?? '', sector?.nextPosition ?? 1)
  })
  const key = saved?.id ?? 'new'
  const [form, setForm] = useState(() => {
    const unsaved = unsavedForms.get(key)
    if (!unsaved) return savedForm
    // "+ Problem" of another sector keeps the unfinished text, but puts it in the sector that was asked for.
    const isMoved = !saved && query.has('sector') && unsaved.sectorId !== savedForm.sectorId
    return isMoved ? { ...unsaved, sectorId: savedForm.sectorId, position: savedForm.position } : unsaved
  })
  const isDirty = JSON.stringify(form) !== JSON.stringify(savedForm)

  useEffect(() => {
    if (!isDirty) {
      unsavedForms.delete(key)
      return
    }
    unsavedForms.set(key, form)
    const warn = (event: BeforeUnloadEvent) => event.preventDefault()
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [form, isDirty, key])

  async function save(): Promise<AdminProblem> {
    // Saving the same content again would leave a draft with no changes on a published problem.
    if (saved && !isDirty) return saved
    const content = toContent(form)
    if (!content) throw new Error('Fix the tests that are not valid JSON first.')
    const problem = saved ? await updateAdminProblem(saved.id, content) : await createAdminProblem(content)
    keep(problem)
    if (!saved) {
      unsavedForms.delete('new')
      navigate({ pathname: `/admin/problems/${problem.id}`, search: query.has('preview') ? '?preview' : '' }, { replace: true })
    }
    return problem
  }
  function keep(problem: AdminProblem) {
    setSaved(problem)
    // The text stays exactly as typed: only what counts as "saved" moves.
    setSavedForm(form)
    queryClient.setQueryData([ADMIN_KEY, 'problem', problem.id], problem)
    void queryClient.invalidateQueries({ queryKey: [ADMIN_KEY], refetchType: 'none' })
  }

  const saving = useMutation({ mutationFn: save })
  /** The grader runs what is saved, so the draft is saved first. */
  const dryRun = useMutation({
    mutationFn: async (): Promise<DryRun> => {
      const problem = await save()
      const run = await dryRunAdminProblem(problem.id, problem.content.referenceSolution)
      keep(await getAdminProblem(problem.id))
      return run
    },
  })
  const publishing = useMutation({
    mutationFn: async () => {
      const problem = await save()
      await publishAdminProblem(problem.id)
      await queryClient.invalidateQueries({ queryKey: [ADMIN_KEY] })
      navigate('/admin/problems')
    },
  })
  const isBusy = saving.isPending || dryRun.isPending || publishing.isPending

  function edit(changes: Partial<ProblemForm>) {
    setForm((current) => ({ ...current, ...changes }))
    saving.reset()
    publishing.reset()
    // The results are about the old tests and the old solution.
    if ('tests' in changes || 'referenceSolution' in changes) dryRun.reset()
  }
  const editTest = (index: number, changes: Partial<ProblemForm['tests'][number]>) =>
    edit({ tests: form.tests.map((test, i) => (i === index ? { ...test, ...changes } : test)) })

  const checkedPart = ({ tests, referenceSolution }: ProblemForm) => JSON.stringify([tests, referenceSolution])
  const isCheckedContent = checkedPart(form) === checkedPart(savedForm)
  const checks = publishChecks(form, Boolean(saved?.isReferenceValidated) && isCheckedContent, maxHints)
  const status = saved?.status ?? 'DRAFT'
  const sector = sectors.find((item) => item.id === form.sectorId)
  const stages = languages.flatMap((language) => language.stages)
  const stageLabel = (stageId: string) => {
    const number = sectors.find((item) => item.stage.id === stageId)?.stageNumber
    const name = stages.find((stage) => stage.id === stageId)?.name
    return number ? `Stage ${number} · ${name}` : `${name}`
  }
  const move = (sectorId: string) =>
    edit({
      sectorId,
      position:
        sectorId === savedForm.sectorId ? savedForm.position : (sectors.find((item) => item.id === sectorId)?.nextPosition ?? 1),
    })
  // An archived place is offered only while the problem still stands there.
  const choices = sectors.filter((item) => item.number !== null || item.id === form.sectorId)
  const error = saving.error ?? publishing.error
  const canRun = form.referenceSolution.trim() !== '' && !isBusy

  return (
    <>
      <SampleDataNote />
      <div className="flex flex-wrap items-center gap-2.5">
        <MiniButton onClick={() => navigate('/admin/problems')}>
          <ChevronLeftIcon />
          Problems
        </MiniButton>
        <ProblemStatusPill status={status} />
        <span className="text-muted">{saved ? <span className="font-mono">{saved.slug ?? ''}</span> : 'New problem'}</span>
      </div>
      <h1 className="mt-3.5 text-[30px] font-bold tracking-[-0.035em]">{form.title || 'Untitled problem'}</h1>

      <fieldset disabled={isBusy} className="mt-[22px] grid items-start gap-5 min-[1101px]:grid-cols-[minmax(0,1fr)_300px]">
        <div className="min-w-0 space-y-3.5">
          <Card title="Basics">
            <div className="grid gap-3 md:grid-cols-2">
              <Field label="Title">
                <input
                  className={INPUT}
                  value={form.title}
                  maxLength={120}
                  placeholder="Sum of even numbers"
                  onChange={(event) => {
                    const title = event.target.value
                    // The slug follows the title until it is written by hand. A published address never changes by itself.
                    const follows = status === 'DRAFT' && form.slug === toSlug(form.title)
                    edit({ title, ...(follows && { slug: toSlug(title) }) })
                  }}
                />
              </Field>
              <Field label="Slug" note="used in the URL">
                <input
                  className={`${INPUT} font-mono text-[13px]`}
                  value={form.slug}
                  placeholder="sum-of-evens"
                  onChange={(event) => edit({ slug: event.target.value })}
                />
              </Field>
            </div>
            <div className="mt-3 grid items-end gap-3 md:grid-cols-[1.5fr_1.2fr_80px_auto]">
              <Field label="Stage">
                <select
                  className={INPUT}
                  value={sector?.stage.id}
                  onChange={(event) => move(choices.find((item) => item.stage.id === event.target.value)!.id)}
                >
                  {[...new Set(choices.map((item) => item.stage.id))].map((stageId) => (
                    <option key={stageId} value={stageId}>
                      {stageLabel(stageId)}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Sector">
                <select className={INPUT} value={form.sectorId} onChange={(event) => move(event.target.value)}>
                  {choices
                    .filter((item) => item.stage.id === sector?.stage.id)
                    .map((item) => (
                      <option key={item.id} value={item.id}>
                        {item.number ? `${item.number} · ${item.name}` : `${item.name} (archived)`}
                      </option>
                    ))}
                </select>
              </Field>
              <Field label="Position">
                <input
                  className={INPUT}
                  type="number"
                  min={1}
                  value={form.position || ''}
                  onChange={(event) => edit({ position: Math.max(0, Math.trunc(Number(event.target.value))) })}
                  onBlur={() => form.position < 1 && edit({ position: 1 })}
                />
              </Field>
              <div className="text-[13px] font-medium text-muted">
                Difficulty
                <Segmented
                  label="Difficulty"
                  className="mt-1.5 h-[38px]! w-full [&_button]:px-2"
                  value={form.difficulty}
                  options={(['EASY', 'MEDIUM', 'HARD'] as const).map((value) => ({ value, label: <DifficultyTag value={value} /> }))}
                  onChange={(difficulty) => edit({ difficulty })}
                />
              </div>
            </div>
            {rules && (
              <p className="mt-3 text-[13px] text-muted">
                <StarIcon className="mr-1.5 inline size-4 text-accent" />
                Worth <b className="text-base-content">{rules.reward(form.difficulty)} Stardust</b>. Each hint revealed before solving takes{' '}
                {rules.hintCost}% off.
              </p>
            )}
          </Card>

          <Card title="Statement" note="Markdown · rendered sanitized, no HTML">
            <textarea
              aria-label="Statement"
              className={AREA}
              rows={6}
              value={form.statementMarkdown}
              placeholder="Write a function `solve(numbers)` that…"
              onChange={(event) => edit({ statementMarkdown: event.target.value })}
            />
            <label className="mt-3 block text-[13px] font-medium text-muted">
              Function
              <span className="mt-1.5 flex items-center gap-1 font-mono text-[13px] text-base-content">
                def solve(
                <input
                  aria-label="Parameters of solve"
                  className={`${INPUT} max-w-[200px] text-[13px]`}
                  value={form.parameterSignature}
                  placeholder="numbers"
                  onChange={(event) => edit({ parameterSignature: event.target.value })}
                />
                ):
              </span>
            </label>
          </Card>

          <Card title="Tests" note="all visible to learners · args is the list of arguments, in JSON">
            <TestRows
              tests={form.tests}
              results={dryRun.data?.results}
              onEdit={editTest}
              onRemove={(index) => edit({ tests: form.tests.filter((_, i) => i !== index) })}
            />
            <MiniButton onClick={() => edit({ tests: [...form.tests, { args: '', expected: '', description: '' }] })}>
              <PlusIcon />
              Add test
            </MiniButton>
          </Card>

          <Card title="Hints" note={`up to ${maxHints}, from a nudge to almost the answer`}>
            {form.hints.map((hint, index) => (
              <div key={index} className="mb-2 grid grid-cols-[20px_minmax(0,1fr)_32px] items-center gap-2">
                <span className="text-center font-mono text-xs text-subtle">{index + 1}</span>
                <input
                  aria-label={`Hint ${index + 1}`}
                  className={INPUT}
                  value={hint}
                  placeholder={['A gentle nudge', 'A clearer pointer', 'Almost the solution'][index]}
                  onChange={(event) => edit({ hints: form.hints.map((old, i) => (i === index ? event.target.value : old)) })}
                />
                <IconButton label={`Remove hint ${index + 1}`} onClick={() => edit({ hints: form.hints.filter((_, i) => i !== index) })}>
                  <CloseIcon />
                </IconButton>
              </div>
            ))}
            {form.hints.length < maxHints && (
              <MiniButton onClick={() => edit({ hints: [...form.hints, ''] })}>
                <PlusIcon />
                Add hint
              </MiniButton>
            )}
          </Card>

          <Card title="Code">
            <p className="mb-3 inline-flex h-8 items-center gap-2 rounded-lg border border-line bg-neutral px-3 text-[13.5px] font-medium">
              <PythonBadge />
              Python
            </p>
            <Field label="Starter code" note="what the editor opens with">
              <textarea
                className={`${AREA} bg-code! font-mono text-[13px]`}
                rows={5}
                spellCheck={false}
                value={form.starterCode}
                onChange={(event) => edit({ starterCode: event.target.value })}
              />
            </Field>
            <div className="h-3" />
            <Field label="Reference solution" note="never shown to learners">
              <textarea
                className={`${AREA} bg-code! font-mono text-[13px]`}
                rows={7}
                spellCheck={false}
                value={form.referenceSolution}
                placeholder={'def solve(numbers):\n    ...'}
                onChange={(event) => edit({ referenceSolution: event.target.value })}
              />
            </Field>
          </Card>
        </div>

        <div className="space-y-3.5 min-[1101px]:sticky min-[1101px]:top-20">
          <Card title="Ready to publish?">
            <ul className="mb-4 space-y-2">
              {checks.map(({ label, isDone }) => (
                <li key={label} className={`grid grid-cols-[18px_1fr] gap-2 text-[13.5px] leading-snug ${isDone ? '' : 'text-muted'}`}>
                  <span
                    className={`grid size-[18px] place-items-center rounded-full ${isDone ? 'bg-success text-success-content' : 'border-[1.5px] border-line-strong'}`}
                  >
                    {isDone && <CheckIcon className="size-3" />}
                  </span>
                  <span>
                    {label}
                    <span className="sr-only">: {isDone ? 'done' : 'missing'}</span>
                  </span>
                </li>
              ))}
            </ul>
            <button
              type="button"
              disabled={!canRun}
              onClick={() => dryRun.mutate()}
              className="btn btn-sm mb-2 h-9 w-full rounded-lg border-line-strong bg-base-300"
            >
              <PlayIcon />
              {dryRun.isPending ? 'Running…' : 'Dry run reference'}
            </button>
            <DryRunSummary run={dryRun} />
            <div className="mb-2 mt-3 grid grid-cols-2 gap-2">
              <button type="button" disabled={!isDirty} onClick={() => saving.mutate()} className="btn btn-ghost btn-sm rounded-lg">
                {saving.isPending ? 'Saving…' : 'Save draft'}
              </button>
              <button type="button" onClick={() => setQuery({ preview: '' }, { replace: true })} className="btn btn-ghost btn-sm rounded-lg">
                <EyeIcon />
                Preview
              </button>
            </div>
            <div role="status" className="mb-2 flex min-h-5 items-center justify-between text-[13px] text-subtle">
              {isDirty ? (
                <>
                  Unsaved changes
                  <button type="button" className="cursor-pointer underline" onClick={() => edit(savedForm)}>
                    Discard
                  </button>
                </>
              ) : (
                saving.isSuccess && <span className="text-success">Draft saved.</span>
              )}
            </div>
            {error && <ProblemDetailAlert error={error} className="mb-3" />}
            <button
              type="button"
              disabled={!checks.every((check) => check.isDone)}
              onClick={() => publishing.mutate()}
              className="btn btn-primary w-full rounded-lg"
            >
              {publishing.isPending ? 'Publishing…' : status === 'PUBLISHED' ? 'Publish changes' : 'Publish'}
            </button>
            {status === 'PUBLISHED' && (
              <p className="mt-2.5 text-[13px] text-subtle">Old submissions keep their results; changes apply to new ones.</p>
            )}
          </Card>
          <Card title="Learners will find it in">
            <p className="text-[13.5px] leading-relaxed text-muted">
              {sector
                ? [sector.language.name, stageLabel(sector.stage.id), sector.name, placeCode(sector, form.position)].join(' › ')
                : 'Choose a sector.'}
            </p>
            {sector && sector.stage.status !== 'LIVE' && (
              <p className="mt-2 text-[13px] text-subtle">This stage is not live, so learners will not see it yet.</p>
            )}
          </Card>
        </div>
      </fieldset>

      {query.has('preview') && (
        <LearnerPreview
          form={form}
          crumb={sector ? [sector.language.name, stageLabel(sector.stage.id), sector.name].join(' › ') : ''}
          sectorName={sector?.name ?? ''}
          rules={rules}
          dryRun={dryRun}
          onDryRun={canRun ? () => dryRun.mutate() : undefined}
          onClose={() => setQuery({}, { replace: true })}
        />
      )}
    </>
  )
}

function Card({ title, note, children }: { title: string; note?: string; children: ReactNode }) {
  return (
    <section className="rounded-box border border-line bg-base-200 p-5">
      <h2 className="mb-3.5 text-[15px] font-semibold">
        {title}
        {note && <span className="ml-2.5 text-[12.5px] font-normal text-subtle">{note}</span>}
      </h2>
      {children}
    </section>
  )
}

function Field({ label, note, children }: { label: string; note?: string; children: ReactNode }) {
  return (
    <label className="block min-w-0 text-[13px] font-medium text-muted">
      <span className="mb-1.5 block">
        {label} {note && <span className="text-[12.5px] font-normal text-subtle">{note}</span>}
      </span>
      {children}
    </label>
  )
}

function TestRows(props: {
  tests: ProblemForm['tests']
  results?: DryRun['results']
  onEdit: (index: number, changes: Partial<ProblemForm['tests'][number]>) => void
  onRemove: (index: number) => void
}) {
  const columns = 'grid gap-2 md:grid-cols-[26px_1.1fr_0.7fr_1.4fr_32px] grid-cols-[26px_minmax(0,1fr)_32px] items-center'
  return (
    <div className="mb-2.5 space-y-1.5">
      <div aria-hidden="true" className={`${columns} text-xs text-subtle max-md:hidden`}>
        <span>#</span>
        <span>args</span>
        <span>expected</span>
        <span>description</span>
      </div>
      {props.tests.map((test, index) => {
        const result = isBlank(test) ? undefined : props.results?.[props.tests.slice(0, index).filter((row) => !isBlank(row)).length]
        const argsError = checkJson(test.args, true)
        const expectedError = checkJson(test.expected, false)
        const message = argsError ?? expectedError ?? result?.error?.message
        const messageId = `test-${index}-message`
        return (
          <div key={index} className={`${columns} max-md:border-b max-md:border-line max-md:pb-3`}>
            <span className="grid place-items-center font-mono text-xs text-subtle">
              {!result ? (
                index + 1
              ) : result.status === 'PASSED' ? (
                <CheckIcon className="size-4 text-success" />
              ) : (
                <CloseIcon className="size-4 text-error" />
              )}
            </span>
            <input
              aria-label={`args of test ${index + 1}`}
              aria-invalid={argsError ? true : undefined}
              aria-describedby={argsError ? messageId : undefined}
              className={`${INPUT} font-mono text-[13px] max-md:col-start-2`}
              value={test.args}
              placeholder="[[1, 2, 3, 4]]"
              spellCheck={false}
              onChange={(event) => props.onEdit(index, { args: event.target.value })}
            />
            <input
              aria-label={`expected of test ${index + 1}`}
              aria-invalid={expectedError ? true : undefined}
              aria-describedby={expectedError ? messageId : undefined}
              className={`${INPUT} font-mono text-[13px] max-md:col-start-2`}
              value={test.expected}
              placeholder="6"
              spellCheck={false}
              onChange={(event) => props.onEdit(index, { expected: event.target.value })}
            />
            <input
              aria-label={`description of test ${index + 1}`}
              className={`${INPUT} max-md:col-start-2`}
              value={test.description}
              placeholder="the example from the statement"
              onChange={(event) => props.onEdit(index, { description: event.target.value })}
            />
            <span className="max-md:col-start-3 max-md:row-start-1">
              <IconButton label={`Remove test ${index + 1}`} onClick={() => props.onRemove(index)}>
                <CloseIcon />
              </IconButton>
            </span>
            {message && (
              <p id={messageId} className="col-start-2 text-[12.5px] text-error md:col-span-3">
                {message}
              </p>
            )}
          </div>
        )
      })}
    </div>
  )
}
