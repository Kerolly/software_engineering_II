import { readFileSync } from 'node:fs'
import { join } from 'node:path'

const HEADERS_FILE = join(import.meta.dirname, 'public/_headers')

/**
 * The headers of `public/_headers` for all paths, which Cloudflare sends in production.
 * `localSources` adds what exists only on a developer's computer to the content security policy.
 */
export function securityHeaders(localSources: Record<string, string> = {}): Record<string, string> {
  const [, rule = ''] = /^\/\*\r?\n((?: {2}.*\r?\n?)+)/m.exec(readFileSync(HEADERS_FILE, 'utf8')) ?? []
  const headers = Object.fromEntries(Array.from(rule.matchAll(/^ {2}([\w-]+): (.+?)\r?$/gm), ([, name, value]) => [name, value]))
  for (const [directive, sources] of Object.entries(localSources)) {
    headers['Content-Security-Policy'] = headers['Content-Security-Policy'].replace(`${directive} 'self'`, `$& ${sources}`.trim())
  }
  return headers
}
