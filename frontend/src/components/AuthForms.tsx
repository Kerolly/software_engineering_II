import { useQueryClient } from '@tanstack/react-query'
import { useRef, useState, type FormEvent } from 'react'
import { changePassword, getGetMeQueryKey } from '../api/generated/client/users/users'
import { toProblemDetail } from '../api/problemDetail'
import { describeAuthError } from '../auth/authErrors'
import { useAuth } from '../auth/AuthContext'
import {
  MIN_ADMIN_PASSWORD_LENGTH,
  MIN_PASSWORD_LENGTH,
  validateSignIn,
  validateSignUp,
  type FieldErrors,
} from '../auth/validation'
import { AuthField } from './AuthField'

function FormAlert({ message }: { message: string }) {
  return (
    <div role="alert" className="alert alert-error alert-soft mb-3.5 text-sm">
      {message}
    </div>
  )
}

function SubmitButton({ idle, busy, submitting }: { idle: string; busy: string; submitting: boolean }) {
  return (
    <button type="submit" disabled={submitting} className="btn btn-primary mt-2 h-[50px] w-full text-base">
      {submitting && <span className="loading loading-spinner loading-sm" aria-hidden="true" />}
      {submitting ? busy : idle}
    </button>
  )
}

/** Email and password. After a successful sign in the screen around it sends the person on (see AuthScreen). */
export function SignInForm() {
  const { signIn } = useAuth()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const emailRef = useRef<HTMLInputElement>(null)
  const passwordRef = useRef<HTMLInputElement>(null)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (submitting) return

    const errors = validateSignIn({ email, password })
    setFieldErrors(errors)
    setFormError(null)
    if (errors.email) return emailRef.current?.focus()
    if (errors.password) return passwordRef.current?.focus()

    setSubmitting(true)
    try {
      await signIn(email.trim(), password)
    } catch (error) {
      const { message, field } = describeAuthError(error)
      if (field) setFieldErrors({ [field]: message })
      else setFormError(message)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate>
      {formError && <FormAlert message={formError} />}
      <AuthField
        id="email"
        ref={emailRef}
        label="Email"
        type="email"
        autoComplete="email"
        autoFocus
        placeholder="you@example.com"
        value={email}
        error={fieldErrors.email}
        onChange={(event) => setEmail(event.target.value)}
      />
      <AuthField
        id="password"
        ref={passwordRef}
        label="Password"
        type="password"
        autoComplete="current-password"
        placeholder={`At least ${MIN_PASSWORD_LENGTH} characters`}
        value={password}
        error={fieldErrors.password}
        onChange={(event) => setPassword(event.target.value)}
      />
      <SubmitButton idle="Sign in" busy="Signing in…" submitting={submitting} />
    </form>
  )
}

/** Display name, email and password. */
export function SignUpForm() {
  const { signUp } = useAuth()
  const [displayName, setDisplayName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const nameRef = useRef<HTMLInputElement>(null)
  const emailRef = useRef<HTMLInputElement>(null)
  const passwordRef = useRef<HTMLInputElement>(null)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (submitting) return

    const errors = validateSignUp({ displayName, email, password })
    setFieldErrors(errors)
    setFormError(null)
    if (errors.displayName) return nameRef.current?.focus()
    if (errors.email) return emailRef.current?.focus()
    if (errors.password) return passwordRef.current?.focus()

    setSubmitting(true)
    try {
      await signUp(displayName.trim(), email.trim(), password)
    } catch (error) {
      const { message, field } = describeAuthError(error)
      if (field) setFieldErrors({ [field]: message })
      else setFormError(message)
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate>
      {formError && <FormAlert message={formError} />}
      <AuthField
        id="displayName"
        ref={nameRef}
        label="Display name"
        autoComplete="nickname"
        autoFocus
        placeholder="CosmicCoder"
        value={displayName}
        error={fieldErrors.displayName}
        onChange={(event) => setDisplayName(event.target.value)}
      />
      <AuthField
        id="email"
        ref={emailRef}
        label="Email"
        type="email"
        autoComplete="email"
        placeholder="you@example.com"
        value={email}
        error={fieldErrors.email}
        onChange={(event) => setEmail(event.target.value)}
      />
      <AuthField
        id="password"
        ref={passwordRef}
        label="Password"
        type="password"
        autoComplete="new-password"
        placeholder={`At least ${MIN_PASSWORD_LENGTH} characters`}
        value={password}
        error={fieldErrors.password}
        onChange={(event) => setPassword(event.target.value)}
      />
      <SubmitButton idle="Create account" busy="Creating account…" submitting={submitting} />
    </form>
  )
}

/** The forced password change of a first admin. The API changes the password and closes every session. */
export function ChangePasswordForm() {
  const { user, signIn } = useAuth()
  const queryClient = useQueryClient()
  const [password, setPassword] = useState('')
  const [repeated, setRepeated] = useState('')
  const [errors, setErrors] = useState<{ password?: string; repeated?: string }>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const passwordRef = useRef<HTMLInputElement>(null)
  const repeatedRef = useRef<HTMLInputElement>(null)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (submitting) return

    setErrors({})
    setFormError(null)
    if (password.length < MIN_ADMIN_PASSWORD_LENGTH) {
      setErrors({ password: `Use at least ${MIN_ADMIN_PASSWORD_LENGTH} characters.` })
      return passwordRef.current?.focus()
    }
    // Nobody can reset this password from the app, so a typing mistake would lock the admin out.
    if (password !== repeated) {
      setErrors({ repeated: 'The two passwords are not the same.' })
      return repeatedRef.current?.focus()
    }

    setSubmitting(true)
    try {
      await changePassword({ newPassword: password })
    } catch (error) {
      const { title, detail, errors: fields } = toProblemDetail(error)
      if (fields?.length) setErrors({ password: fields.map((field) => field.message).join(' ') })
      else setFormError(detail ?? title)
      setSubmitting(false)
      return
    }
    try {
      // The old session is closed now: open a new one, then ask the API again who this is.
      await signIn(user?.email ?? '', password)
      await queryClient.invalidateQueries({ queryKey: getGetMeQueryKey() })
    } catch {
      setFormError('Your password was changed. Sign out, then sign in with the new one.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={handleSubmit} noValidate>
      {formError && <FormAlert message={formError} />}
      <AuthField
        id="newPassword"
        ref={passwordRef}
        label="New password"
        type="password"
        autoComplete="new-password"
        placeholder={`At least ${MIN_ADMIN_PASSWORD_LENGTH} characters`}
        value={password}
        error={errors.password}
        onChange={(event) => setPassword(event.target.value)}
      />
      <AuthField
        id="repeatedPassword"
        ref={repeatedRef}
        label="Repeat the new password"
        type="password"
        autoComplete="new-password"
        value={repeated}
        error={errors.repeated}
        onChange={(event) => setRepeated(event.target.value)}
      />
      <SubmitButton idle="Set password" busy="Setting password…" submitting={submitting} />
    </form>
  )
}
