import { defineConfig } from 'orval'

// `clean` empties the output folder, so the two outputs need separate folders.
export default defineConfig({
  kodelingApi: {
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