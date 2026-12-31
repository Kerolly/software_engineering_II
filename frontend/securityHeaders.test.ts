import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { expect, it } from 'vitest'
import { securityHeaders } from './securityHeaders.ts'

function directives(policy: string) {
  return Object.fromEntries(policy.split('; ').map((part) => [part.split(' ')[0], part.split(' ').slice(1)]))
}

it('lets only our own scripts run, and sends data only to us and to Firebase', () => {
  expect(directives(securityHeaders()['Content-Security-Policy'])).toMatchObject({
    'default-src': ["'none'"],
    'script-src': ["'self'"],
    'connect-src': ["'self'", 'https://identitytoolkit.googleapis.com', 'https://securetoken.googleapis.com'],
    'form-action': ["'none'"],
    'base-uri': ["'none'"],
    'frame-ancestors': ["'none'"],
  })
})

it('has no script written in the page, because the policy would block it', () => {
  const page = readFileSync(join(import.meta.dirname, 'index.html'), 'utf8')

  expect(page.match(/<script(?![^>]*\bsrc=)|\son\w+=|javascript:/i)).toBeNull()
})

it('adds the local addresses without changing the other rules', () => {
  const policy = directives(securityHeaders({ 'connect-src': 'http://127.0.0.1:9099' })['Content-Security-Policy'])

  expect(policy['connect-src']).toContain('http://127.0.0.1:9099')
  expect(policy['script-src']).toEqual(["'self'"])
})
