import { cleanup, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { httpClient } from '../api/httpClient'
import { ana } from '../test/fakeAuthService'
import { learner, renderApp } from '../test/renderApp'
import { minAdminPasswordLength } from './validation'

afterEach(() => {
  cleanup()
  vi.unstubAllEnvs()
})

describe('the first password of an admin', () => {
  it('must be changed before any page opens', async () => {
    vi.stubEnv('VITE_FIREBASE_AUTH_EMULATOR_URL', '')
    const { report, service } = renderApp('/leaderboard', learner)
    let changed = false
    const sent: string[] = []
    httpClient.defaults.adapter = async (config: InternalAxiosRequestConfig) => {
      if (config.url === '/api/v1/me/password') {
        sent.push(config.data)
        changed = true
      } else if (!changed) {
        const type = 'https://kodeling/errors/password-change-required'
        const data = { type, title: 'Password change is required', status: 403 }
        throw new AxiosError('403', undefined, config, null, { data, status: 403, statusText: '', headers: {}, config })
      }
      return { data: { ...learner, role: 'ADMIN' }, status: 200, statusText: 'OK', headers: {}, config }
    }
    report(ana)
    expect(screen.getByText('Checking your session…')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Leaderboard' })).not.toBeInTheDocument()
    const user = userEvent.setup()

    const password = await screen.findByLabelText('New password')
    expect(screen.queryByRole('heading', { name: 'Leaderboard' })).not.toBeInTheDocument()

    await user.type(password, 'too-short{Enter}')
    expect(password).toHaveAccessibleDescription('Use at least 12 characters.')
    vi.stubEnv('VITE_FIREBASE_AUTH_EMULATOR_URL', 'http://127.0.0.1:9099')
    expect(minAdminPasswordLength()).toBe(6)
    vi.stubEnv('VITE_FIREBASE_AUTH_EMULATOR_URL', '')
    await user.type(password, '-but-now-long')
    await user.type(screen.getByLabelText('Repeat the new password'), 'something else{Enter}')
    expect(screen.getByLabelText('Repeat the new password')).toHaveAccessibleDescription(/not the same/)
    expect(sent).toEqual([])

    await user.clear(screen.getByLabelText('Repeat the new password'))
    await user.type(screen.getByLabelText('Repeat the new password'), 'too-short-but-now-long{Enter}')

    expect(await screen.findByRole('heading', { name: 'Leaderboard' })).toBeInTheDocument()
    expect(sent).toEqual(['{"newPassword":"too-short-but-now-long"}'])
    expect(service.signIn).toHaveBeenCalledWith(ana.email, 'too-short-but-now-long')
  })
})
