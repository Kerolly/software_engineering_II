import {
  createUserWithEmailAndPassword,
  onAuthStateChanged,
  signInWithEmailAndPassword,
  signOut,
  updateProfile,
  type User,
} from 'firebase/auth'
import { getFirebaseAuth } from './firebase'

/** What the app knows about the signed-in person. Roles come later, from our own API. */
export interface AuthUser {
  uid: string
  email: string | null
  displayName: string | null
}

/**
 * Everything the app needs from the login provider. The screens and the AuthProvider only use this
 * interface, so tests can pass a fake one and nothing else has to know that Firebase is behind it.
 * Failed calls reject with the provider's error (for Firebase, an error with a `code`).
 */
export interface AuthService {
  /**
   * Calls `listener` with the current user (or null) now and after every sign in or sign out.
   * Calls `onError` with a readable reason if the service cannot start (for example, missing settings).
   * Returns the unsubscribe function.
   */
  subscribe(listener: (user: AuthUser | null) => void, onError: (message: string) => void): () => void
  signIn(email: string, password: string): Promise<AuthUser>
  signUp(displayName: string, email: string, password: string): Promise<AuthUser>
  signOut(): Promise<void>
  /** The ID token to send to our API as `Authorization: Bearer <token>`, or null when nobody is signed in. */
  getIdToken(): Promise<string | null>
}

function toAuthUser(user: User): AuthUser {
  return { uid: user.uid, email: user.email, displayName: user.displayName }
}

/** The real implementation, on top of Firebase Authentication (email and password). */
export function createFirebaseAuthService(): AuthService {
  return {
    subscribe(listener, onError) {
      try {
        return onAuthStateChanged(getFirebaseAuth(), (user) => listener(user ? toAuthUser(user) : null))
      } catch (error) {
        onError(error instanceof Error ? error.message : 'The login service could not start.')
        return () => undefined
      }
    },

    async signIn(email, password) {
      const credential = await signInWithEmailAndPassword(getFirebaseAuth(), email, password)
      return toAuthUser(credential.user)
    },

    async signUp(displayName, email, password) {
      const credential = await createUserWithEmailAndPassword(getFirebaseAuth(), email, password)
      // The name is a field of the Firebase profile, so it is set after the account exists.
      await updateProfile(credential.user, { displayName })
      return toAuthUser(credential.user)
    },

    signOut() {
      return signOut(getFirebaseAuth())
    },

    async getIdToken() {
      const user = getFirebaseAuth().currentUser
      return user ? user.getIdToken() : null
    },
  }
}
