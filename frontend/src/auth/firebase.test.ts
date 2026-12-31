import { browserLocalPersistence, initializeAuth } from 'firebase/auth'
import { afterEach, expect, it, vi } from 'vitest'
import { getFirebaseAuth } from './firebase'

vi.mock('firebase/app', () => ({ getApp: vi.fn(), getApps: () => [], initializeApp: vi.fn(() => 'app') }))
vi.mock('firebase/auth', () => ({
  browserLocalPersistence: { type: 'LOCAL' },
  connectAuthEmulator: vi.fn(),
  initializeAuth: vi.fn(() => ({})),
}))

afterEach(() => {
  vi.unstubAllEnvs()
})

// Security finding F-02: a worker can read IndexedDB, the default of getAuth(), but not localStorage.
it('keeps the session only in localStorage, out of reach of the Run worker', () => {
  for (const name of ['API_KEY', 'AUTH_DOMAIN', 'PROJECT_ID', 'APP_ID']) vi.stubEnv(`VITE_FIREBASE_${name}`, 'test')

  getFirebaseAuth()

  expect(initializeAuth).toHaveBeenCalledWith('app', { persistence: browserLocalPersistence })
})
