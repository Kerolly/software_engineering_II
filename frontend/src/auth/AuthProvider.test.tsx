import { act, cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { AuthContext, useAuth, type AuthContextValue } from './AuthContext'
import { AuthProvider } from './AuthProvider'
import type { AuthService, AuthUser } from './authService'

afterEach(() => {
  cleanup()
})

const ana: AuthUser = { uid: 'u1', email: 'ana@example.test', displayName: 'Ana' }

/** A fake login service: the test decides when and what the subscription reports. */
function fakeService(overrides: Partial<AuthService> = {}) {
  let listener: ((user: AuthUser | null) => void) | null = null
  const service: AuthService = {
    subscribe: vi.fn((next) => {
      listener = next
      return () => {
        listener = null
      }
    }),
    signIn: vi.fn(async () => ana),
    signUp: vi.fn(async () => ana),
    signOut: vi.fn(async () => undefined),
    getIdToken: vi.fn(async () => 'token-123'),
    ...overrides,
  }
  return { service, report: (user: AuthUser | null) => act(() => listener?.(user)) }
}

/** Shows the state as text and keeps the latest context value so the test can call its functions. */
function renderProvider(service: AuthService) {
  const latest: { current: AuthContextValue | null } = { current: null }
  function Probe() {
    const auth = useAuth()
    latest.current = auth
    return (
      <p>
        {auth.status} | {auth.user?.displayName ?? 'nobody'} | {auth.configError ?? 'no error'}
      </p>
    )
  }
  render(
    <AuthProvider service={service}>
      <Probe />
    </AuthProvider>,
  )
  return latest as { current: AuthContextValue }
}

describe('AuthProvider', () => {
  it('is loading until the service reports who is signed in', () => {
    const { service } = fakeService()
    renderProvider(service)

    expect(screen.getByText('loading | nobody | no error')).toBeInTheDocument()
  })

  it('becomes anonymous when nobody is signed in', () => {
    const { service, report } = fakeService()
    renderProvider(service)

    report(null)

    expect(screen.getByText('anonymous | nobody | no error')).toBeInTheDocument()
  })

  it('becomes authenticated when the service reports a user, and anonymous again after sign out', () => {
    const { service, report } = fakeService()
    renderProvider(service)

    report(ana)
    expect(screen.getByText('authenticated | Ana | no error')).toBeInTheDocument()

    report(null)
    expect(screen.getByText('anonymous | nobody | no error')).toBeInTheDocument()
  })

  it('signs in with the email and password and shows the user', async () => {
    const { service } = fakeService()
    const auth = renderProvider(service)

    await act(() => auth.current.signIn('ana@example.test', 'secret-pass'))

    expect(service.signIn).toHaveBeenCalledWith('ana@example.test', 'secret-pass')
    expect(screen.getByText('authenticated | Ana | no error')).toBeInTheDocument()
  })

  it('signs up with the display name and shows that name', async () => {
    const { service } = fakeService()
    const auth = renderProvider(service)

    await act(() => auth.current.signUp('Ana', 'ana@example.test', 'secret-pass'))

    expect(service.signUp).toHaveBeenCalledWith('Ana', 'ana@example.test', 'secret-pass')
    expect(screen.getByText('authenticated | Ana | no error')).toBeInTheDocument()
  })

  it('lets the error of a failed sign in reach the caller and stays anonymous', async () => {
    const { service, report } = fakeService({
      signIn: vi.fn(async () => {
        throw Object.assign(new Error('bad'), { code: 'auth/invalid-credential' })
      }),
    })
    const auth = renderProvider(service)
    report(null)

    await expect(auth.current.signIn('ana@example.test', 'wrong')).rejects.toMatchObject({
      code: 'auth/invalid-credential',
    })
    expect(screen.getByText('anonymous | nobody | no error')).toBeInTheDocument()
  })

  it('signs out and gives the ID token through the service', async () => {
    const { service } = fakeService()
    const auth = renderProvider(service)

    await act(() => auth.current.signOut())
    expect(service.signOut).toHaveBeenCalled()
    await expect(auth.current.getIdToken()).resolves.toBe('token-123')
  })

  it('shows the reason when the service cannot start, instead of failing', () => {
    const { service } = fakeService({
      subscribe: vi.fn((_listener, onError) => {
        onError('Firebase is not configured.')
        return () => undefined
      }),
    })
    renderProvider(service)

    expect(screen.getByText('anonymous | nobody | Firebase is not configured.')).toBeInTheDocument()
  })

  it('stops listening when it is removed', () => {
    const unsubscribe = vi.fn()
    const { service } = fakeService({ subscribe: vi.fn(() => unsubscribe) })
    renderProvider(service)

    cleanup()

    expect(unsubscribe).toHaveBeenCalledOnce()
  })
})

describe('useAuth', () => {
  it('explains the mistake when it is used outside the provider', () => {
    const error = vi.spyOn(console, 'error').mockImplementation(() => undefined)
    function Lonely() {
      useAuth()
      return null
    }

    expect(() => render(<Lonely />)).toThrow('useAuth must be used inside <AuthProvider>')
    error.mockRestore()
  })

  it('uses the value given by the context', () => {
    const value: AuthContextValue = {
      status: 'authenticated',
      user: ana,
      configError: null,
      signIn: vi.fn(),
      signUp: vi.fn(),
      signOut: vi.fn(),
      getIdToken: vi.fn(),
    }
    function Name() {
      return <p>{useAuth().user?.displayName}</p>
    }

    render(
      <AuthContext.Provider value={value}>
        <Name />
      </AuthContext.Provider>,
    )

    expect(screen.getByText('Ana')).toBeInTheDocument()
  })
})
