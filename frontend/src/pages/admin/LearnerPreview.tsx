import { useEffect, useRef, useState } from 'react'
import type { DryRun } from '../../api/mock/adminTypes'
import type { useRewardRules } from '../../components/admin/adminQueries'
import { DifficultyTag } from '../../components/admin/ui'
import { BulbIcon, ChevronLeftIcon, CircleCheckIcon, CloseIcon, DocIcon, EyeIcon, LockIcon, PlayIcon, StarIcon } from '../../components/landing/icons'
import { Markdown } from '../../components/Markdown'
import { PythonBadge } from '../../components/PythonBadge'
import { DryRunSummary } from './DryRunSummary'
import type { ProblemForm } from './problemForm'

interface LearnerPreviewProps {
  form: ProblemForm
  crumb: string
  sectorName: string
  rules: ReturnType<typeof useRewardRules>
  dryRun: { data?: DryRun; error: unknown; isPending: boolean }
  /** Undefined when it cannot run now. */
  onDryRun?: () => void
  onClose: () => void
}

/**
 * The problem as a learner sees it, with what is typed in the editor, saved or not.
 * shortcut: the code is read-only and there is no Run; use the problem page of #35 here when it exists.
 */
export function LearnerPreview({ form, crumb, sectorName, rules, dryRun, onDryRun, onClose }: LearnerPreviewProps) {
  const ref = useRef<HTMLDialogElement>(null)
  const [revealed, setRevealed] = useState(0)
  useEffect(() => ref.current?.showModal(), [])

  const hints = form.hints.filter((hint) => hint.trim())
  const tests = form.tests.filter((test) => test.args.trim())
  const reward = (hintCount: number) => (rules ? rules.reward(form.difficulty, hintCount) : '–')

  return (
    <dialog
      ref={ref}
      aria-label="Learner preview"
      onClose={onClose}
      className="fixed inset-0 m-0 h-dvh max-h-none w-screen max-w-none bg-base-100 text-base-content"
    >
      <div className="flex h-full flex-col">
        <div className="flex flex-wrap items-center gap-3.5 border-b border-line bg-base-200 px-5 py-2.5">
          <span className="inline-flex h-[26px] items-center gap-1.5 rounded-md bg-warning/10 px-2.5 text-[13px] font-semibold text-warning">
            <EyeIcon />
            Learner preview
          </span>
          <span className="text-[13px] text-muted max-[900px]:hidden">
            Draft content. It gives no Stardust, streak or patch. A dry run saves the draft first.
          </span>
          <span className="flex gap-2 min-[900px]:ml-auto">
            <button type="button" disabled={!onDryRun} onClick={onDryRun} className="btn btn-sm h-9 rounded-lg border-line-strong bg-base-300">
              <PlayIcon />
              {dryRun.isPending ? 'Running…' : 'Dry run reference'}
            </button>
            <button type="button" onClick={onClose} className="btn btn-ghost btn-sm h-9 rounded-lg">
              <ChevronLeftIcon />
              Back to editor
            </button>
          </span>
        </div>

        <div className="grid min-h-0 flex-1 max-[900px]:overflow-y-auto min-[900px]:grid-cols-2">
          <section aria-label="Problem" className="border-line px-[clamp(16px,3vw,32px)] pb-14 pt-7 min-[900px]:overflow-y-auto min-[900px]:border-r">
            <p className="mb-3 flex items-center gap-2 text-[13px] text-subtle">
              <PythonBadge />
              {crumb}
            </p>
            <h1 className="text-[34px] font-bold leading-tight tracking-[-0.03em]">{form.title || 'Untitled problem'}</h1>
            <p className="mb-6 mt-2 flex flex-wrap items-center gap-4 text-[13px]">
              <DifficultyTag value={form.difficulty} />
              <span className="inline-flex items-center gap-1.5 font-semibold text-accent">
                <StarIcon />
                {reward(revealed)} Stardust
              </span>
              <span className="text-subtle">
                {sectorName} · Mission {String(form.position).padStart(2, '0')}
              </span>
            </p>
            {form.statementMarkdown.trim() ? (
              <Markdown>{form.statementMarkdown}</Markdown>
            ) : (
              <p className="text-muted">No statement yet.</p>
            )}

            <h2 className="mb-2 mt-9 text-[17px] font-semibold">Tests</h2>
            {tests.length === 0 ? (
              <p className="text-muted">No tests yet.</p>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm [&_td]:py-3 [&_td]:pr-4 [&_th]:py-2 [&_th]:pr-4 [&_th]:text-[13px] [&_th]:font-medium [&_th]:text-muted [&_tr]:border-b [&_tr]:border-line">
                  <thead>
                    <tr>
                      <th>Input</th>
                      <th>Expected</th>
                      <th>What it checks</th>
                    </tr>
                  </thead>
                  <tbody>
                    {tests.map((test, index) => (
                      <tr key={index}>
                        {/* The arguments without the brackets of the list around them. */}
                        <td className="font-mono text-[13px]">{test.args.trim().replace(/^\[([\s\S]*)\]$/, '$1')}</td>
                        <td className="font-mono text-[13px]">{test.expected}</td>
                        <td>{test.description}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}

            <h2 className="mb-2 mt-9 text-[17px] font-semibold">Hints</h2>
            {hints.length === 0 && <p className="text-muted">No hints.</p>}
            <ol className="space-y-2">
              {hints.map((hint, index) => (
                <li key={index} className="rounded-[10px] border border-line">
                  {index === revealed ? (
                    <details>
                      <summary className="flex h-[50px] cursor-pointer list-none items-center gap-3 px-4 text-[15px] font-medium">
                        <BulbIcon /> Hint {index + 1}
                        <span className="ml-auto text-[13px] font-normal text-subtle">Costs {rules?.hintCost ?? '–'}% of the Stardust</span>
                      </summary>
                      <div className="flex flex-wrap items-center gap-3 px-4 pb-4 text-sm">
                        <p className="min-w-[200px] flex-1">
                          This mission will award {reward(revealed + 1)} Stardust instead of {reward(revealed)}.
                        </p>
                        <button type="button" onClick={() => setRevealed(revealed + 1)} className="btn btn-primary btn-xs rounded-md">
                          Reveal hint {index + 1}
                        </button>
                      </div>
                    </details>
                  ) : (
                    <>
                      <p className={`flex h-[50px] items-center gap-3 px-4 text-[15px] font-medium ${index > revealed ? 'text-muted' : ''}`}>
                        {index > revealed ? <LockIcon /> : <BulbIcon />} Hint {index + 1}
                        <span className="ml-auto text-[13px] font-normal text-subtle">
                          {index > revealed ? `Reveal hint ${index} first` : 'Revealed'}
                        </span>
                      </p>
                      {index < revealed && (
                        <div className="px-4 pb-4 text-sm">
                          <Markdown>{hint}</Markdown>
                        </div>
                      )}
                    </>
                  )}
                </li>
              ))}
            </ol>
          </section>

          <section aria-label="Starter code" className="flex min-h-0 flex-col bg-code">
            <p className="flex h-[42px] shrink-0 items-center gap-2 border-b border-line px-4 font-mono text-[13px]">
              <DocIcon className="size-4 text-primary" />
              solution.py
            </p>
            <pre className="flex-1 overflow-auto whitespace-pre-wrap px-5 py-[18px] font-mono text-[13.5px] leading-[1.7]">{form.starterCode}</pre>
            <div className="max-h-[50%] overflow-y-auto border-t border-line bg-base-200 px-5 py-[18px]">
              <h2 className="mb-1.5 text-sm font-semibold">Dry run</h2>
              <DryRunSummary run={dryRun} />
              <ul className="mt-2.5 space-y-1 text-[13.5px]">
                {dryRun.data?.results.map((result) => (
                  <li key={result.index} className="flex items-center gap-2">
                    {result.status === 'PASSED' ? (
                      <CircleCheckIcon className="size-4 text-success" />
                    ) : (
                      <CloseIcon className="size-4 text-error" />
                    )}
                    Test {result.index}
                    <span className="text-subtle">{result.description}</span>
                    {result.error && <span className="text-[12.5px] text-error">{result.error.message}</span>}
                  </li>
                ))}
              </ul>
            </div>
          </section>
        </div>
      </div>
    </dialog>
  )
}
