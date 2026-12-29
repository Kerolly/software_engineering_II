import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render } from '@testing-library/react'
import type { InternalAxiosRequestConfig } from 'axios'
import { MemoryRouter } from 'react-router-dom'
import type { MeResponse } from '../api/generated/client/model'
import { httpClient } from '../api/httpClient'
import { AppRoutes } from '../App'
import { AuthProvider } from '../auth/AuthProvider'
import { fakeAuthService } from './fakeAuthService'

export const learner: MeResponse = { displayName: 'Ana', role: 'USER', level: 2, xp: 90, currentStreak: 12 }

/** The whole app at `path`, with a fake login service and a fake API that answers `me` (null: it cannot be reached). */
export function renderApp(path: string, me: MeResponse | null = learner) {
  const requests: InternalAxiosRequestConfig[] = []
  httpClient.defaults.adapter = async (config) => {
    requests.push(config)
    if (!me) throw new Error('Network Error')
    return { data: me, status: 200, statusText: 'OK', headers: {}, config }
  }
  const auth = fakeAuthService()
  render(
    <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}>
      <MemoryRouter initialEntries={[path]}>
        <AuthProvider service={auth.service}>
          <AppRoutes />
        </AuthProvider>
      </MemoryRouter>
    </QueryClientProvider>,
  )
  return { ...auth, requests }
}
