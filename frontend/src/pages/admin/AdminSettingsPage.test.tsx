import { cleanup, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { afterEach, describe, expect, it } from 'vitest'
import { ana } from '../../test/fakeAuthService'
import { learner, renderApp } from '../../test/renderApp'

afterEach(() => {
  cleanup()
})

const admin = { ...learner, role: 'ADMIN' as const }

/** A small server: it keeps the values, and refuses the settings listed in `refused`. */
function fakeServer(refused: Record<string, string> = {}) {
  const settings = [
    { key: 'easyXp', group: 'SCORING', value: 10, minValue: 0, maxValue: 10000 },
    { key: 'cadetTotalXp', group: 'RANKS', value: 0, minValue: 0, maxValue: 0 },
    { key: 'submissionsPerUserPerMinute', group: 'LIMITS', value: 5, minValue: 1, maxValue: 10 },
  ]
  const badge = { code: 'KD-01', name: 'First Launch', ruleType: 'SOLVED_COUNT', threshold: 1, enabled: true }
  const patches: string[] = []
  const api = (config: InternalAxiosRequestConfig) => {
    if (config.method !== 'patch') return { settings: settings.map((row) => ({ ...row })), badges: [{ ...badge }] }
    const id = config.url!.split('/').pop()!
    patches.push(`${id} ${config.data}`)
    if (refused[id]) {
      const data = { title: 'Bad Request', status: 400, detail: refused[id] }
      throw new AxiosError('400', undefined, config, null, { data, status: 400, statusText: '', headers: {}, config })
    }
    const setting = settings.find((row) => row.key === id)
    if (setting) setting.value = JSON.parse(config.data).value
    else Object.assign(badge, JSON.parse(config.data))
  }
  return { api, patches }
}

describe('admin area', () => {
  it('is closed to a normal user, who sends no admin request', async () => {
    const { report, requests } = renderApp('/admin/settings')
    report(ana)

    expect(await screen.findByRole('heading', { name: 'Admins only' })).toBeInTheDocument()
    expect(requests.map((request) => request.url)).toEqual(['/api/v1/me'])
  })

  it('says why when the access cannot be checked', async () => {
    renderApp('/admin', null).report(ana)

    expect(await screen.findByRole('button', { name: 'Try again' })).toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Admin' })).not.toBeInTheDocument()
  })
})

describe('settings page', () => {
  it('saves only what changed, and keeps it on the page', async () => {
    const { api, patches } = fakeServer()
    renderApp('/admin/settings', admin, api).report(ana)
    const user = userEvent.setup()

    const easy = await screen.findByRole('spinbutton', { name: /Easy mission/ })
    const save = screen.getByRole('button', { name: 'Save changes' })
    expect(save).toBeDisabled()
    expect(screen.queryByText('Cadet')).not.toBeInTheDocument()

    await user.clear(easy)
    await user.type(easy, '15')
    await user.click(screen.getByRole('switch', { name: 'First Launch active' }))
    await user.click(save)

    expect(await screen.findByText('Changes saved.')).toBeInTheDocument()
    expect(patches).toEqual(['easyXp {"value":15}', 'KD-01 {"enabled":false}'])
    expect(easy).toHaveValue(15)
    expect(screen.getByRole('switch', { name: 'First Launch active' })).not.toBeChecked()
    expect(save).toBeDisabled()
  })

  it('shows the allowed range and sends nothing when a value is outside it', async () => {
    const { api, patches } = fakeServer()
    renderApp('/admin/settings', admin, api).report(ana)
    const user = userEvent.setup()

    const limit = await screen.findByRole('spinbutton', { name: /Submissions per minute/ })
    await user.clear(limit)
    await user.type(limit, '20{Enter}')

    expect(limit).toHaveAccessibleDescription('Allowed: 1 to 10.')
    expect(screen.getByRole('button', { name: 'Save changes' })).toBeDisabled()
    expect(patches).toEqual([])
  })

  it('keeps a refused value in its field with the reason, and saves the rest', async () => {
    const { api } = fakeServer({ easyXp: 'Refused by the server' })
    renderApp('/admin/settings', admin, api).report(ana)
    const user = userEvent.setup()

    const easy = await screen.findByRole('spinbutton', { name: /Easy mission/ })
    const limit = screen.getByRole('spinbutton', { name: /Submissions per minute/ })
    await user.clear(easy)
    await user.type(easy, '15')
    await user.clear(limit)
    await user.type(limit, '7')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    await waitFor(() => expect(easy).toHaveAccessibleDescription('Refused by the server'))
    expect(easy).toHaveValue(15)
    expect(limit).toHaveValue(7)
    expect(limit).toBeValid()
    expect(screen.queryByText('Changes saved.')).not.toBeInTheDocument()
  })
})
