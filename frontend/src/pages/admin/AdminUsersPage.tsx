import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import {
  blockUser,
  getAdminUser,
  getAdminUserSummary,
  listAdminUsers,
  unblockUser,
  updateUserRole,
} from '../../api/mock/adminApi'
import type { AdminUser, AdminUserDetails, UserStatus } from '../../api/mock/adminTypes'
import { useMe } from '../../auth/useMe'
import { ADMIN_KEY, useAdminAction } from '../../components/admin/adminQueries'
import {
  Cell,
  DifficultyTag,
  Inspector,
  InspectorTitle,
  Kpis,
  ListState,
  LoadError,
  Loading,
  MiniButton,
  PageHeader,
  Pill,
  Row,
  SampleDataNote,
  SearchField,
  Segmented,
  TableFrame,
} from '../../components/admin/ui'
import { LockIcon } from '../../components/landing/icons'
import { PATCHES, RANKS } from '../../components/landing/landingData'
import { PatchBadge } from '../../components/landing/PatchBadge'
import { ProblemDetailAlert } from '../../components/ProblemDetailAlert'
import { PythonBadge } from '../../components/PythonBadge'

const REASONS = ['Submission spamming', 'Cheating or shared solutions', 'Abusive content', 'Other']

const formatTime = (iso: string) =>
  new Date(iso).toLocaleString('en-US', { month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit', hour12: false })

function StatusPill({ status }: { status: UserStatus }) {
  return <Pill tone={status === 'ACTIVE' ? 'good' : 'bad'}>{status === 'ACTIVE' ? 'Active' : 'Blocked'}</Pill>
}

export function AdminUsersPage() {
  const [search, setSearch] = useState('')
  const [filter, setFilter] = useState<'ALL' | UserStatus>('ALL')
  const [page, setPage] = useState(0)
  const [selected, setSelected] = useState<{ id: string; isBlocking: boolean } | null>(null)
  const { data: me } = useMe()
  const action = useAdminAction()

  const params = { search, status: filter === 'ALL' ? undefined : filter, page }
  const list = useQuery({
    queryKey: [ADMIN_KEY, 'users', params],
    queryFn: () => listAdminUsers(params),
    placeholderData: keepPreviousData,
  })
  const { data: summary } = useQuery({ queryKey: [ADMIN_KEY, 'user-summary'], queryFn: getAdminUserSummary })

  function select(id: string, isBlocking = false) {
    action.reset()
    setSelected({ id, isBlocking })
  }
  /** Runs a change and shows its user, so an error stands next to the account it is about. */
  function run(id: string, change: () => Promise<unknown>) {
    select(id)
    action.mutate(change)
  }

  return (
    <div className={selected ? 'xl:pr-[340px]' : ''}>
      <SampleDataNote>No account is really blocked or promoted.</SampleDataNote>
      <PageHeader title="Users" intro="Find accounts, adjust roles and handle abuse." />
      <Kpis
        items={[
          { label: 'Accounts', value: summary?.accounts },
          { label: 'Active today', value: summary?.activeToday },
          { label: 'Blocked', value: summary?.blocked },
          { label: 'Admins', value: summary?.admins },
        ]}
      />
      <div className="flex flex-wrap gap-3">
        <SearchField
          label="Search by name or email"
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
            { value: 'ACTIVE', label: 'Active' },
            { value: 'BLOCKED', label: 'Blocked' },
          ]}
          onChange={(value) => {
            setFilter(value)
            setPage(0)
          }}
        />
      </div>

      {list.data && list.data.items.length > 0 && (
        <TableFrame>
          <thead>
            <tr>
              <th>User</th>
              <th>Role</th>
              <th className="text-right">Level</th>
              <th className="text-right">Stardust</th>
              <th className="text-right">Streak</th>
              <th className="text-right">Solved</th>
              <th>Status</th>
              <th className={selected ? 'xl:hidden' : ''}>
                <span className="sr-only">Actions</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {list.data.items.map((user) => (
              <Row key={user.id} isSelected={selected?.id === user.id} onSelect={() => select(user.id)}>
                <Cell label="User">
                  <div className="min-w-0">
                    <button type="button" className="block cursor-pointer font-medium">
                      {user.displayName}
                    </button>
                    <span className="text-[13px] text-subtle">{user.email}</span>
                  </div>
                </Cell>
                <Cell label="Role">
                  {user.role === 'ADMIN' ? <Pill tone="bad">Admin</Pill> : <span className="text-muted">User</span>}
                </Cell>
                <Cell label="Level" className="text-right tabular-nums">
                  {user.level}
                </Cell>
                <Cell label="Stardust" className="text-right tabular-nums">
                  {user.xp}
                </Cell>
                <Cell label="Streak" className="text-right tabular-nums">
                  {user.currentStreak}
                </Cell>
                <Cell label="Solved" className="text-right tabular-nums">
                  {user.solvedCount}
                </Cell>
                <Cell label="Status">
                  <StatusPill status={user.status} />
                </Cell>
                {/* The open details have the same actions, and the table needs the room. */}
                <Cell label="" className={selected ? 'xl:hidden' : ''}>
                  {user.id !== me?.id && (
                    <div className="flex justify-end gap-1.5 transition-opacity group-focus-within:opacity-100 group-hover:opacity-100 md:opacity-0">
                      <AccountButtons user={user} onBlock={() => select(user.id, true)} run={(change) => run(user.id, change)} />
                    </div>
                  )}
                </Cell>
              </Row>
            ))}
          </tbody>
        </TableFrame>
      )}
      <ListState query={list} empty="No users match." onPage={setPage} />

      {selected && (
        <UserInspector
          key={selected.id}
          id={selected.id}
          isMe={selected.id === me?.id}
          isBlocking={selected.isBlocking}
          onBlocking={(isBlocking) => select(selected.id, isBlocking)}
          onClose={() => setSelected(null)}
          run={(change) => run(selected.id, change)}
          error={action.error}
          isPending={action.isPending}
        />
      )}
    </div>
  )
}

type Run = (change: () => Promise<unknown>) => void

function AccountButtons({ user, onBlock, run, disabled }: { user: AdminUser; onBlock: () => void; run: Run; disabled?: boolean }) {
  const name = user.displayName
  return (
    <>
      {user.status === 'ACTIVE' ? (
        <MiniButton tone="bad" label={`Block ${name}`} disabled={disabled} onClick={onBlock}>
          Block
        </MiniButton>
      ) : (
        <MiniButton tone="good" label={`Unblock ${name}`} disabled={disabled} onClick={() => run(() => unblockUser(user.id))}>
          Unblock
        </MiniButton>
      )}
      {user.role === 'ADMIN' ? (
        <MiniButton label={`Demote ${name}`} disabled={disabled} onClick={() => run(() => updateUserRole(user.id, 'USER'))}>
          Demote
        </MiniButton>
      ) : (
        <MiniButton label={`Make ${name} an admin`} disabled={disabled} onClick={() => run(() => updateUserRole(user.id, 'ADMIN'))}>
          Make admin
        </MiniButton>
      )}
    </>
  )
}

function UserInspector(props: {
  id: string
  isMe: boolean
  isBlocking: boolean
  onBlocking: (isBlocking: boolean) => void
  onClose: () => void
  run: Run
  error: unknown
  isPending: boolean
}) {
  const { data: user, error, refetch } = useQuery({
    queryKey: [ADMIN_KEY, 'user', props.id],
    queryFn: () => getAdminUser(props.id),
  })

  return (
    <Inspector label="User details" top={user ? <StatusPill status={user.status} /> : <span />} onClose={props.onClose}>
      {!user ? (
        error ? (
          <LoadError error={error} retry={refetch} />
        ) : (
          <Loading />
        )
      ) : (
        <>
          <UserFacts user={user} />
          <InspectorTitle>Account</InspectorTitle>
          {props.error ? <ProblemDetailAlert error={props.error} className="mb-3" /> : null}
          {props.isMe ? (
            <p className="text-[13px] text-subtle">This is your account. You cannot block or demote yourself.</p>
          ) : props.isBlocking && user.status === 'ACTIVE' ? (
            <BlockForm
              onCancel={() => props.onBlocking(false)}
              onBlock={(block) => props.run(() => blockUser(user.id, block))}
              name={user.displayName}
            />
          ) : (
            <div className="flex flex-wrap gap-2">
              <AccountButtons user={user} disabled={props.isPending} onBlock={() => props.onBlocking(true)} run={props.run} />
            </div>
          )}
        </>
      )}
    </Inspector>
  )
}

const RESULTS: Record<string, string> = {
  ACCEPTED: 'Accepted',
  WRONG_ANSWER: 'Wrong answer',
  RUNTIME_ERROR: 'Runtime error',
  TIME_LIMIT_EXCEEDED: 'Time limit',
}

function UserFacts({ user }: { user: AdminUserDetails }) {
  const sum = (counts: Record<string, number>) => Object.values(counts).reduce((total, count) => total + count, 0)
  const openTotal = user.stages.filter((stage) => stage.isOpen).reduce((total, stage) => total + sum(stage.total), 0)
  const stats = [
    { label: 'Rank', value: RANKS[user.level - 1]?.name ?? '–', note: `Level ${user.level}` },
    { label: 'Stardust', value: user.xp, note: 'total' },
    { label: 'Days in orbit', value: user.currentStreak, note: 'current' },
    { label: 'Solved', value: user.solvedCount, note: `of ${openTotal}` },
  ]

  return (
    <>
      <div className="mt-2 flex items-center gap-3.5">
        <span
          aria-hidden="true"
          className="grid size-12 shrink-0 place-items-center rounded-full bg-primary text-xl font-semibold text-primary-content"
        >
          {user.displayName[0]}
        </span>
        <div className="min-w-0">
          <h2 className="truncate text-2xl font-bold tracking-[-0.02em]">{user.displayName}</h2>
          <p className="truncate font-mono text-[13px] text-subtle">{user.email}</p>
        </div>
      </div>

      {user.block && (
        <div className="mt-4 flex gap-2.5 rounded-lg bg-error/10 px-3.5 py-3 text-[13px] text-error">
          <LockIcon className="mt-0.5 size-4 shrink-0" />
          <div>
            <b className="block font-medium text-base-content">
              Blocked {formatTime(user.block.at)} by {user.block.by}
            </b>
            <span className="text-muted">
              Reason: {user.block.reason}
              {user.block.note && ` · ${user.block.note}`}
            </span>
          </div>
        </div>
      )}

      <dl className="mt-4 grid grid-cols-2 gap-1.5">
        {stats.map(({ label, value, note }) => (
          <div key={label} className="rounded-lg bg-neutral px-3 py-2.5">
            <dt className="text-xs text-subtle">{label}</dt>
            <dd className="text-xl font-semibold tracking-[-0.02em] tabular-nums">
              {value}
              <small className="block text-xs font-normal tracking-normal text-subtle">{note}</small>
            </dd>
          </div>
        ))}
      </dl>

      <InspectorTitle>Progress by stage</InspectorTitle>
      <div className="space-y-1.5">
        {user.stages.map((stage) => (
          <div key={stage.position} className={`rounded-lg border border-line px-3.5 py-3 ${stage.isOpen ? '' : 'text-subtle'}`}>
            <div className="flex items-center gap-2 text-[13.5px]">
              {stage.isOpen ? <PythonBadge /> : <LockIcon />}
              <b className="font-medium">
                Stage {stage.position} · {stage.name}
              </b>
              <span className="ml-auto text-[12.5px] tabular-nums text-subtle">
                {stage.isOpen ? `${sum(stage.solved)}/${sum(stage.total)}` : 'Locked'}
              </span>
            </div>
            {stage.isOpen && (
              <>
                <progress
                  aria-label={`Stage ${stage.position} progress`}
                  className="progress progress-primary mt-2 h-1.5 bg-neutral"
                  value={sum(stage.solved)}
                  max={sum(stage.total) || 1}
                />
                <div className="mt-1.5 flex justify-between [&>span]:text-xs">
                  {(['EASY', 'MEDIUM', 'HARD'] as const).map((difficulty) => (
                    <DifficultyTag key={difficulty} value={difficulty}>
                      {{ EASY: 'Easy', MEDIUM: 'Medium', HARD: 'Hard' }[difficulty]} {stage.solved[difficulty]}/{stage.total[difficulty]}
                    </DifficultyTag>
                  ))}
                </div>
              </>
            )}
          </div>
        ))}
      </div>

      <InspectorTitle>
        Mission patches
        <span className="text-[13px] font-normal text-muted">
          {user.badges.length} of {PATCHES.length}
        </span>
      </InspectorTitle>
      <ul className="flex flex-wrap gap-1.5">
        {PATCHES.map((name, index) => {
          const isEarned = user.badges.includes(`KD-0${index + 1}`)
          return (
            <li key={name} title={name} className={isEarned ? '' : 'opacity-45 grayscale-[0.9]'}>
              <PatchBadge index={index} size={34} />
              <span className="sr-only">
                {name}: {isEarned ? 'earned' : 'not earned'}
              </span>
            </li>
          )
        })}
      </ul>

      <InspectorTitle>Recent submissions</InspectorTitle>
      {user.recentSubmissions.length === 0 && <p className="text-[13px] text-muted">No submissions yet.</p>}
      <ul className="divide-y divide-line">
        {user.recentSubmissions.map((submission) => {
          const color = submission.status === 'ACCEPTED' ? 'text-success' : 'text-error'
          return (
            <li key={submission.id} className="flex gap-2.5 py-2 text-[13px]">
              <span aria-hidden="true" className={`mt-[7px] size-1.5 shrink-0 rounded-full bg-current ${color}`} />
              <span className="min-w-0 flex-1">
                <b className="block truncate font-medium">{submission.problemTitle}</b>
                <span className="text-xs text-subtle">{formatTime(submission.submittedAt)}</span>
              </span>
              <span className={`text-[12.5px] ${color}`}>{RESULTS[submission.status] ?? submission.status}</span>
            </li>
          )
        })}
      </ul>
    </>
  )
}

function BlockForm(props: { name: string; onCancel: () => void; onBlock: (block: { reason: string; note: string }) => void }) {
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const data = new FormData(event.currentTarget)
    props.onBlock({ reason: String(data.get('reason')), note: String(data.get('note')) })
  }

  return (
    <form onSubmit={submit} className="space-y-3">
      <label className="block text-[13px] font-medium text-muted">
        Reason
        <select name="reason" autoFocus className="select mt-1.5 w-full rounded-lg border-line bg-base-100 text-[14.5px] text-base-content">
          {REASONS.map((reason) => (
            <option key={reason}>{reason}</option>
          ))}
        </select>
      </label>
      <label className="block text-[13px] font-medium text-muted">
        Note <span className="font-normal text-subtle">optional, only admins see it</span>
        <textarea
          name="note"
          rows={2}
          maxLength={500}
          placeholder="What happened?"
          className="textarea mt-1.5 w-full rounded-lg border-line bg-base-100 text-[14.5px] text-base-content"
        />
      </label>
      <p className="text-[13px] text-subtle">They are signed out on their next request and cannot submit or earn Stardust.</p>
      <div className="flex gap-2">
        <button type="button" onClick={props.onCancel} className="btn btn-ghost btn-sm rounded-lg">
          Cancel
        </button>
        <button type="submit" aria-label={`Block the account of ${props.name}`} className="btn btn-error btn-sm rounded-lg">
          Block account
        </button>
      </div>
    </form>
  )
}
