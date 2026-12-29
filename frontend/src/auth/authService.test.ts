import { createUserWithEmailAndPassword, onAuthStateChanged, updateProfile, type User } from 'firebase/auth'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createFirebaseAuthService } from './authService'

vi.mock('./firebase', () => ({ getFirebaseAuth: () => ({}) }))
vi.mock('firebase/auth', () => ({
  createUserWithEmailAndPassword: vi.fn(),
  onAuthStateChanged: vi.fn(),
  updateProfile: vi.fn(),
}))

const user = { uid: 'u1', email: 'ana@example.test', displayName: 'Ana', getIdToken: vi.fn(), delete: vi.fn() }

/** Firebase reports the new user before the name is saved, as the real one does. */
function service() {
  const listener = vi.fn()
  let report: (user: User | null) => void = () => undefined
  vi.mocked(onAuthStateChanged).mockImplementation((_auth, next) => {
    report = next as typeof report
    return () => undefined
  })
  vi.mocked(createUserWithEmailAndPassword).mockImplementation(async () => {
    report(user as unknown as User)
    return { user } as never
  })
  const auth = createFirebaseAuthService()
  auth.subscribe(listener, vi.fn())
  return { auth, listener }
}

beforeEach(() => {
  vi.resetAllMocks()
  user.delete.mockResolvedValue(undefined)
})

describe('signUp', () => {
  it('reports nobody before the name is in the token', async () => {
    const { auth, listener } = service()

    await auth.signUp('Ana', 'ana@example.test', 'secret-pass')

    expect(listener).not.toHaveBeenCalled()
    expect(user.getIdToken).toHaveBeenCalledWith(true)
    expect(user.getIdToken.mock.invocationCallOrder[0]).toBeGreaterThan(
      vi.mocked(updateProfile).mock.invocationCallOrder[0],
    )
  })

  it('removes the account when the name cannot be saved', async () => {
    const { auth } = service()
    vi.mocked(updateProfile).mockRejectedValue(new Error('offline'))

    await expect(auth.signUp('Ana', 'ana@example.test', 'secret-pass')).rejects.toThrow('offline')
    expect(user.delete).toHaveBeenCalled()
  })
})
