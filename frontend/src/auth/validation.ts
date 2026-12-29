export const MIN_PASSWORD_LENGTH = 8
/** The same rule as in the API: 12 characters in production, the minimum of Firebase with the local emulator. */
export const minAdminPasswordLength = () => (import.meta.env.VITE_FIREBASE_AUTH_EMULATOR_URL ? 6 : 12)
export const MAX_DISPLAY_NAME_LENGTH = 30

/** One message per field that is not valid. An empty object means the form can be sent. */
export interface FieldErrors {
  displayName?: string
  email?: string
  password?: string
}

// Not a full check of the email standard: only "something@something.something", the rest is Firebase's job.
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

function checkEmail(email: string): string | undefined {
  if (!email.trim()) return 'Enter your email.'
  if (!EMAIL_PATTERN.test(email.trim())) return 'Enter a valid email address.'
  return undefined
}

/** Sign in only asks for something in both fields: an old account may have a shorter password than the sign up rule. */
export function validateSignIn(values: { email: string; password: string }): FieldErrors {
  const errors: FieldErrors = {}
  const email = checkEmail(values.email)
  if (email) errors.email = email
  if (!values.password) errors.password = 'Enter your password.'
  return errors
}

export function validateSignUp(values: { displayName: string; email: string; password: string }): FieldErrors {
  const errors: FieldErrors = {}
  const name = values.displayName.trim()
  if (!name) errors.displayName = 'Choose a display name.'
  else if (name.length > MAX_DISPLAY_NAME_LENGTH) {
    errors.displayName = `Use at most ${MAX_DISPLAY_NAME_LENGTH} characters.`
  }
  const email = checkEmail(values.email)
  if (email) errors.email = email
  if (values.password.length < MIN_PASSWORD_LENGTH) {
    errors.password = `Use at least ${MIN_PASSWORD_LENGTH} characters.`
  }
  return errors
}
