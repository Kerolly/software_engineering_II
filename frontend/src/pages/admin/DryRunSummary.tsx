import type { DryRun } from '../../api/mock/adminTypes'
import { ProblemDetailAlert } from '../../components/ProblemDetailAlert'

/** One line about a dry run: not run yet, how many tests pass, or why it could not run. */
export function DryRunSummary({ run }: { run: { data?: unknown; error: unknown } }) {
  if (run.error) return <ProblemDetailAlert error={run.error} />
  const results = (run.data as DryRun | undefined)?.results
  if (!results) {
    return <p className="text-[12.5px] text-muted">Simulated for now: the code is not executed. Not saved as a submission, no Stardust.</p>
  }
  const passed = results.filter((result) => result.status === 'PASSED').length
  const isGood = results.length > 0 && passed === results.length
  return (
    <p role="status" className={`text-[12.5px] ${isGood ? 'text-success' : 'text-error'}`}>
      {passed} of {results.length} tests pass (simulated, the code was not executed)
    </p>
  )
}
