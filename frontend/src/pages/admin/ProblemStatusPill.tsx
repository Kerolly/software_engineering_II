import type { ProblemStatus } from '../../api/mock/adminTypes'
import { Pill } from '../../components/admin/ui'

export function ProblemStatusPill({ status }: { status: ProblemStatus }) {
  if (status === 'PUBLISHED') return <Pill tone="good">Published</Pill>
  return status === 'DRAFT' ? <Pill tone="neutral">Draft</Pill> : <Pill tone="bad">Archived</Pill>
}
