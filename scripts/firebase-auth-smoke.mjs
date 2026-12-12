import { randomUUID } from 'node:crypto'

const accountsUrl = 'http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1/accounts'
const credentials = {
  email: `smoke-${randomUUID()}@example.test`,
  password: randomUUID(),
  returnSecureToken: true,
}

async function authenticate(operation) {
  const response = await fetch(`${accountsUrl}:${operation}?key=demo-key`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(credentials),
    redirect: 'error',
    signal: AbortSignal.timeout(10_000),
  })

  if (!response.ok) {
    throw new Error(`${operation} returned HTTP ${response.status}`)
  }

  // Keep the response body out of diagnostics, including JSON parsing errors.
  return response.json().catch(() => {
    throw new Error(`${operation} returned an unreadable response`)
  })
}

try {
  const registration = await authenticate('signUp')
  const signIn = await authenticate('signInWithPassword')
  if (typeof registration?.localId !== 'string' || !registration.localId.trim()
    || registration.localId !== signIn?.localId) {
    throw new Error('registration and sign-in did not return the same user ID')
  }
  if (typeof signIn.idToken !== 'string' || !signIn.idToken.trim()) {
    throw new Error('sign-in did not return an ID token')
  }
  console.log('PASS: emulator email/password sign-in')
} catch (error) {
  console.error(`FAIL: emulator email/password sign-in (${error.message})`)
  process.exitCode = 1
}
