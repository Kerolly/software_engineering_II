/** A message for the person, and the form field it is about (when there is one). */
export interface AuthFormError {
  message: string
  field?: 'email' | 'password'
}

const GENERIC: AuthFormError = { message: 'Something went wrong. Please try again.' }

// Messages are short and say what to do next (design system: "Voice and words").
// For a failed sign in, a wrong password and an unknown email give the same message on purpose:
// the page must not tell a stranger which emails have an account.
const BY_CODE: Record<string, AuthFormError> = {
  'auth/invalid-credential': { message: 'Wrong email or password.' },
  'auth/invalid-login-credentials': { message: 'Wrong email or password.' },
  'auth/wrong-password': { message: 'Wrong email or password.' },
  'auth/user-not-found': { message: 'Wrong email or password.' },
  'auth/email-already-in-use': {
    message: 'This email already has an account. Try signing in instead.',
    field: 'email',
  },
  'auth/invalid-email': { message: 'Enter a valid email address.', field: 'email' },
  'auth/weak-password': {
    message: 'This password is too weak. Use at least 8 characters.',
    field: 'password',
  },
  'auth/network-request-failed': { message: 'No connection. Check your internet and try again.' },
  'auth/too-many-requests': { message: 'Too many attempts. Wait a few minutes and try again.' },
  'auth/user-disabled': { message: 'This account has been disabled.' },
}

function errorCode(error: unknown): string | undefined {
  if (typeof error === 'object' && error !== null && 'code' in error) {
    const { code } = error
    return typeof code === 'string' ? code : undefined
  }
  return undefined
}

/**
 * Turns an error from the login provider into something a person can read.
 * Unknown errors get a general message: the raw text of an error is never shown.
 */
export function describeAuthError(error: unknown): AuthFormError {
  const code = errorCode(error)
  return (code && BY_CODE[code]) || GENERIC
}
