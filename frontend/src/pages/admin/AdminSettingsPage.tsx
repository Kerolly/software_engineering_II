import { useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent, type ReactNode } from 'react'
import {
  getListAdminSettingsQueryKey,
  updateAdminBadge,
  updateAdminSetting,
  useListAdminSettings,
} from '../../api/generated/client/admin-settings/admin-settings'
import type { AdminSettingsResponse } from '../../api/generated/client/model'
import { toProblemDetail } from '../../api/problemDetail'
import { PatchBadge } from '../../components/landing/PatchBadge'
import { PATCH_ART } from '../../components/landing/patchArt'
import { ProblemDetailAlert } from '../../components/ProblemDetailAlert'
import { applyChange, describeRange, GROUPS, NO_EDITS, planChanges, SETTING_TEXTS, settingsOf } from './settingsForm'

const INTRO = 'Game rules and platform limits. Changes apply to new submissions.'

export function AdminSettingsPage() {
  const { data, error, refetch, isFetching } = useListAdminSettings()

  if (data) return <SettingsForm data={data} />

  return (
    <>
      <h1 className="text-[32px] font-bold leading-tight tracking-[-0.03em]">Settings</h1>
      <p className="mt-1 text-[15px] text-muted">{INTRO}</p>
      <div className="mt-8 space-y-4">
        {error && !isFetching ? (
          <>
            <ProblemDetailAlert error={error} />
            <button type="button" className="btn btn-primary btn-sm" onClick={() => void refetch()}>
              Try again
            </button>
          </>
        ) : (
          <p role="status" className="flex items-center gap-3 text-muted">
            <span className="loading loading-spinner loading-sm" aria-hidden="true" />
            Loading the settings…
          </p>
        )}
      </div>
    </>
  )
}

function SettingsForm({ data }: { data: AdminSettingsResponse }) {
  const queryClient = useQueryClient()
  const [edits, setEdits] = useState(NO_EDITS)
  const [serverErrors, setServerErrors] = useState<Record<string, string>>({})
  const [saving, setSaving] = useState(false)
  const [saved, setSaved] = useState(false)
  const plan = planChanges(data, edits)
  const errors = { ...serverErrors, ...plan.errors }

  function edit(id: string, value: string | boolean) {
    setSaved(false)
    setServerErrors(({ [id]: _fixed, ...others }) => others)
    setEdits((current) =>
      typeof value === 'string'
        ? { ...current, numbers: { ...current.numbers, [id]: value } }
        : { ...current, switches: { ...current.switches, [id]: value } },
    )
  }

  async function save(event: FormEvent) {
    event.preventDefault()
    if (saving || plan.changes.length === 0 || Object.keys(plan.errors).length > 0) return

    setSaving(true)
    const failed: Record<string, string> = {}
    // One after the other: the order matters for the ranks (see planChanges).
    for (const change of plan.changes) {
      try {
        if (change.kind === 'setting') await updateAdminSetting(change.id, { value: change.value })
        else await updateAdminBadge(change.id, { threshold: change.threshold, enabled: change.enabled })
        queryClient.setQueryData<AdminSettingsResponse>(
          getListAdminSettingsQueryKey(),
          (current) => current && applyChange(current, change),
        )
      } catch (error) {
        const problem = toProblemDetail(error)
        failed[change.id] = problem.detail ?? problem.title
      }
    }
    // What failed stays typed in its field, next to the reason.
    setEdits((current) => ({
      numbers: Object.fromEntries(Object.entries(current.numbers).filter(([id]) => id in failed)),
      switches: Object.fromEntries(Object.entries(current.switches).filter(([id]) => id in failed)),
    }))
    setServerErrors(failed)
    setSaved(Object.keys(failed).length === 0)
    setSaving(false)
    void queryClient.invalidateQueries({ queryKey: getListAdminSettingsQueryKey() })
  }

  const field = (id: string, current: number, min?: number | null, max?: number | null) => ({
    id,
    min: min ?? 0,
    max: max ?? undefined,
    value: edits.numbers[id] ?? String(current),
    error: errors[id],
    onChange: (value: string) => edit(id, value),
  })

  return (
    <form onSubmit={save} noValidate>
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-[32px] font-bold leading-tight tracking-[-0.03em]">Settings</h1>
          <p className="mt-1 text-[15px] text-muted">{INTRO}</p>
        </div>
        <div className="flex items-center gap-3 max-sm:flex-row-reverse">
          <p role="status" className="text-sm text-success">
            {saved && 'Changes saved.'}
          </p>
          <button
            type="submit"
            disabled={saving || !plan.isDirty || Object.keys(plan.errors).length > 0}
            className="btn btn-primary h-9 min-h-9 rounded-lg px-3.5 text-sm font-semibold"
          >
            {saving ? 'Saving…' : 'Save changes'}
          </button>
        </div>
      </div>
      {Object.keys(serverErrors).length > 0 && (
        <p role="alert" className="mt-4 text-sm text-error">
          Some changes were not saved. The reason is next to each one.
        </p>
      )}

      <fieldset disabled={saving} className="grid gap-x-6 lg:grid-cols-2">
        {GROUPS.map(({ group, title }) => (
          <Group key={group} title={title}>
            {settingsOf(group, data)
              // A fixed value (Cadet always starts at 0) is not a setting to edit.
              .filter((setting) => setting.maxValue == null || setting.minValue !== setting.maxValue)
              .map(({ key, value, minValue, maxValue }) => {
                const id = key!
                const { label, hint, unit } = SETTING_TEXTS[id] ?? { label: id }
                const isEdited = id in edits.numbers && edits.numbers[id] !== String(value)
                return (
                  <Row key={id}>
                    <label htmlFor={id} className="min-w-0 flex-1">
                      <b className="block text-[15px] font-medium">{label}</b>
                      <span className="text-[13px] text-subtle">
                        {[hint, describeRange(minValue, maxValue), isEdited && `now ${value}`]
                          .filter(Boolean)
                          .join(' · ')}
                      </span>
                    </label>
                    <NumberField {...field(id, value!, minValue, maxValue)} unit={unit} />
                  </Row>
                )
              })}
          </Group>
        ))}

        <Group
          wide
          title="Mission patches"
          description="Each patch is a rule the server checks after every verdict. A patch is awarded once; changing a threshold does not take patches back."
        >
          {(data.badges ?? []).map((badge) => {
            const id = badge.code!
            const art = Number(id.slice(-2)) - 1
            return (
              <Row key={id}>
                {art in PATCH_ART && (
                  <span className="shrink-0 -rotate-[4deg]">
                    <PatchBadge index={art} size={40} />
                  </span>
                )}
                <label htmlFor={id} className="min-w-[160px] flex-1">
                  <b className="flex items-center gap-2 text-[15px] font-medium">
                    {badge.name}
                    <span className="font-mono text-[10.5px] tracking-[0.08em] text-subtle">{id}</span>
                  </b>
                  <span className="text-[13px] text-subtle">{badge.description}</span>
                </label>
                <div className="flex items-center gap-3.5 max-sm:w-full max-sm:justify-end">
                  <code className="whitespace-nowrap rounded-md bg-neutral px-2 py-1 font-mono text-xs text-muted">
                    {badge.ruleType} ≥
                  </code>
                  <NumberField {...field(id, badge.threshold!, 1)} />
                  <input
                    type="checkbox"
                    role="switch"
                    aria-label={`${badge.name} active`}
                    checked={edits.switches[id] ?? badge.enabled ?? false}
                    onChange={(event) => edit(id, event.target.checked)}
                    className="toggle border-transparent bg-subtle/40 text-white checked:border-transparent checked:bg-success checked:text-white"
                  />
                </div>
              </Row>
            )
          })}
        </Group>
      </fieldset>
    </form>
  )
}

function Group(props: { title: string; description?: string; wide?: boolean; children: ReactNode }) {
  return (
    <section className={`mt-[30px] ${props.wide ? 'lg:col-span-2' : ''}`}>
      <h2 className="mb-2.5 ml-1 text-[15px] font-semibold text-muted">{props.title}</h2>
      {props.description && (
        <p className="-mt-1 mb-3 ml-1 max-w-[640px] text-[13.5px] leading-normal text-muted">{props.description}</p>
      )}
      <div className="rounded-box border border-line bg-base-200">{props.children}</div>
    </section>
  )
}

function Row({ children }: { children: ReactNode }) {
  return (
    <div className="ml-[18px] flex min-h-14 flex-wrap items-center gap-x-4 gap-y-2 border-t border-line py-2 pr-[18px] first:border-t-0">
      {children}
    </div>
  )
}

interface NumberFieldProps {
  id: string
  value: string
  min: number
  max?: number
  unit?: string
  error?: string
  onChange: (value: string) => void
}

function NumberField({ id, value, min, max, unit, error, onChange }: NumberFieldProps) {
  return (
    <div>
      <div className="flex items-center justify-end gap-1.5 text-sm text-subtle">
        <input
          id={id}
          type="number"
          inputMode="numeric"
          min={min}
          max={max}
          value={value}
          onChange={(event) => onChange(event.target.value)}
          aria-invalid={error ? true : undefined}
          aria-describedby={error ? `${id}-error` : undefined}
          className={`input h-9 w-24 rounded-lg bg-neutral text-right text-base tabular-nums focus:outline-hidden focus:ring-4 ${
            error ? 'border-error focus:ring-error/20' : 'border-line focus:border-primary focus:ring-primary/20'
          }`}
        />
        {unit}
      </div>
      {error && (
        <p id={`${id}-error`} className="mt-1 max-w-[220px] text-right text-[13px] text-error">
          {error}
        </p>
      )}
    </div>
  )
}
