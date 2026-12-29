import { getApp, getApps, initializeApp } from 'firebase/app'
import { browserLocalPersistence, connectAuthEmulator, initializeAuth, type Auth } from 'firebase/auth'

let auth: Auth | undefined

/**
 * The Firebase Auth instance of the app, created on first use.
 *
 * The settings come from the VITE_FIREBASE_* variables (see .env.example). When
 * VITE_FIREBASE_AUTH_EMULATOR_URL is set, the app talks to the local Auth emulator instead of Google.
 * Production must leave that variable out.
 *
 * It is created lazily so that a missing configuration shows a clear message on the sign in page
 * instead of breaking the whole app when the page loads.
 */
export function getFirebaseAuth(): Auth {
  if (auth) return auth

  const env = import.meta.env
  const apiKey = env.VITE_FIREBASE_API_KEY
  const authDomain = env.VITE_FIREBASE_AUTH_DOMAIN
  const projectId = env.VITE_FIREBASE_PROJECT_ID
  const appId = env.VITE_FIREBASE_APP_ID

  if (!apiKey || !authDomain || !projectId || !appId) {
    throw new Error(
      'Firebase is not configured. Copy the Firebase block of .env.example into .env and restart the dev server.',
    )
  }

  const app = getApps().length > 0 ? getApp() : initializeApp({ apiKey, authDomain, projectId, appId })
  // Not getAuth(): it keeps the session in IndexedDB, which the user's code in the Run worker could read (finding F-02).
  const instance = initializeAuth(app, { persistence: browserLocalPersistence })

  const emulatorUrl = env.VITE_FIREBASE_AUTH_EMULATOR_URL
  if (emulatorUrl) {
    connectAuthEmulator(instance, emulatorUrl, { disableWarnings: true })
  }

  auth = instance
  return instance
}
