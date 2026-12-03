import { type ProblemDetail, toProblemDetail } from '../api/problemDetail'

interface ProblemDetailAlertProps {
  problem?: ProblemDetail | null
  error?: unknown
  className?: string
}

export function ProblemDetailAlert({
  problem,
  error,
  className = '',
}: ProblemDetailAlertProps) {
  const resolved = problem ?? (error ? toProblemDetail(error) : null)

  if (!resolved) {
    return null
  }

  return (
    <div role="alert" className={`alert alert-error shadow-sm ${className}`.trim()}>
      <div className="w-full space-y-1">
        <div className="flex items-center gap-2">
          <h3 className="font-bold">{resolved.title}</h3>
          {resolved.status !== undefined && (
            <span className="badge badge-outline badge-sm">{resolved.status}</span>
          )}
        </div>

        {resolved.detail && <p className="text-sm">{resolved.detail}</p>}

        {resolved.errors && resolved.errors.length > 0 && (
          <ul className="mt-2 list-disc space-y-1 pl-5 text-sm">
            {resolved.errors.map((item, idx) => (
              <li key={`${item.field}-${idx}`}>
                <span className="font-mono font-semibold">{item.field}</span>: {item.message}
              </li>
            ))}
          </ul>
        )}
      </div>
    </div>
  )
}