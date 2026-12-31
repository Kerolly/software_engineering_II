import { describe, expect, it } from 'vitest'
import { validateSignIn, validateSignUp } from './validation'

describe('validateSignIn', () => {
  it('accepts an email and a password', () => {
    expect(validateSignIn({ email: 'ana@example.test', password: 'x' })).toEqual({})
  })

  it('asks for both fields when they are empty', () => {
    expect(validateSignIn({ email: '  ', password: '' })).toEqual({
      email: 'Enter your email.',
      password: 'Enter your password.',
    })
  })

  it.each(['ana', 'ana@', '@example.test', 'ana@example', 'an a@example.test'])('rejects the email "%s"', (email) => {
    expect(validateSignIn({ email, password: 'secret' }).email).toBe('Enter a valid email address.')
  })

  it('does not check the length of the password, because an old account may have a shorter one', () => {
    expect(validateSignIn({ email: 'ana@example.test', password: 'abc' }).password).toBeUndefined()
  })
})

describe('validateSignUp', () => {
  const valid = { displayName: 'CosmicCoder', email: 'ana@example.test', password: 'long-enough' }

  it('accepts valid values', () => {
    expect(validateSignUp(valid)).toEqual({})
  })

  it('asks for a display name, ignoring spaces', () => {
    expect(validateSignUp({ ...valid, displayName: '   ' }).displayName).toBe('Choose a display name.')
  })

  it('limits the display name to 30 characters', () => {
    expect(validateSignUp({ ...valid, displayName: 'a'.repeat(31) }).displayName).toBe('Use at most 30 characters.')
    expect(validateSignUp({ ...valid, displayName: 'a'.repeat(30) }).displayName).toBeUndefined()
  })

  it('wants a password of at least 8 characters', () => {
    expect(validateSignUp({ ...valid, password: '1234567' }).password).toBe('Use at least 8 characters.')
    expect(validateSignUp({ ...valid, password: '12345678' }).password).toBeUndefined()
  })

  it('reports every wrong field at once', () => {
    expect(validateSignUp({ displayName: '', email: 'nope', password: '1' })).toEqual({
      displayName: 'Choose a display name.',
      email: 'Enter a valid email address.',
      password: 'Use at least 8 characters.',
    })
  })
})
