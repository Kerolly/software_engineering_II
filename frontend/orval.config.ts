import { globSync, readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { defineConfig } from 'orval'

// Orval's tag files can end with an extra blank line. Keep repeated generations Git-clean.
function normalizeFileEndings(directory: string) {
  for (const name of globSync('**/*.ts', { cwd: directory })) {
    const path = join(directory, name)
    const source = readFileSync(path, 'utf8')
    const normalized = source.replace(/(?:\r?\n){2,}$/, '\n')
    if (normalized !== source) writeFileSync(path, normalized)
  }
}

// `clean` empties the output folder, so the two outputs need separate folders.
export default defineConfig({
  kodelingApi: {
    hooks: { afterAllFilesWrite: () => normalizeFileEndings('src/api/generated/client') },
    input: {
      target: '../backend/openapi.json',
    },
    output: {
      mode: 'tags-split',
      target: './src/api/generated/client/endpoints.ts',
      schemas: './src/api/generated/client/model',
      client: 'react-query',
      httpClient: 'axios',
      clean: true,
      override: {
        mutator: {
          path: './src/api/httpClient.ts',
          name: 'customInstance',
        },
      },
    },
  },
  kodelingZod: {
    hooks: { afterAllFilesWrite: () => normalizeFileEndings('src/api/generated/zod') },
    input: {
      target: '../backend/openapi.json',
    },
    output: {
      mode: 'tags-split',
      target: './src/api/generated/zod/zod.ts',
      client: 'zod',
      clean: true,
    },
  },
})
