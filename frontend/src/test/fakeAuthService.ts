import { act } from '@testing-library/react'
import { vi } from 'vitest'
import type { AuthService, AuthUser } from '../auth/authService'

export const ana: AuthUser = { uid: 'u1', email: 'ana@example.test', displayName: 'Ana' }

/** A login service for tests: nothing leaves the test, and the test decides what the subscription reports. */
export function fakeAuthService(overrides: Partial<AuthService> = {}) {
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

/** An error like the ones Firebase throws: it has a `code`. */
export function providerError(code: string) {
  return Object.assign(new Error(`Firebase: Error (${code}).`), { code })
}
