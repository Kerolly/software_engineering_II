import { describe, expect, it } from 'vitest'
import { describeAuthError } from './authErrors'

const withCode = (code: string) => Object.assign(new Error(`Firebase: Error (${code}).`), { code })

describe('describeAuthError', () => {
  it.each(['auth/invalid-credential', 'auth/invalid-login-credentials', 'auth/wrong-password', 'auth/user-not-found'])(
    'gives the same "wrong email or password" message for %s, so the page does not reveal which emails exist',
    (code) => {
      expect(describeAuthError(withCode(code))).toEqual({ message: 'Wrong email or password.' })
    },
  )

  it('says when the email already has an account, and points at the email field', () => {
    expect(describeAuthError(withCode('auth/email-already-in-use'))).toEqual({
      message: 'This email already has an account. Try signing in instead.',
      field: 'email',
    })
  })

  it('points at the email field for an invalid email', () => {
    expect(describeAuthError(withCode('auth/invalid-email')).field).toBe('email')
  })

  it('points at the password field for a weak password', () => {
    const error = describeAuthError(withCode('auth/weak-password'))

    expect(error.field).toBe('password')
    expect(error.message).toContain('at least 8 characters')
  })

  it('says there is no connection when the network fails', () => {
    expect(describeAuthError(withCode('auth/network-request-failed')).message).toBe(
      'No connection. Check your internet and try again.',
    )
  })

  it('asks to wait after too many attempts', () => {
    expect(describeAuthError(withCode('auth/too-many-requests')).message).toContain('Too many attempts')
  })

  it('says when the account is disabled', () => {
    expect(describeAuthError(withCode('auth/user-disabled')).message).toBe('This account has been disabled.')
  })

  it('gives a general message for an unknown code, without showing the raw text', () => {
    const error = describeAuthError(withCode('auth/some-new-code'))

    expect(error.message).toBe('Something went wrong. Please try again.')
    expect(error.message).not.toContain('Firebase')
    expect(error.field).toBeUndefined()
  })

  it.each([new Error('boom'), 'text', null, undefined, 42, { code: 7 }])(
    'gives the general message for something that is not a provider error (%s)',
    (value) => {
      expect(describeAuthError(value).message).toBe('Something went wrong. Please try again.')
    },
  )
})
