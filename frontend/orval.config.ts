import { defineConfig } from 'orval'

export default defineConfig({
  kodelingApi: {
    input: {
      target: '../backend/openapi.json',
    },
    output: {
      mode: 'tags-split',
      target: './src/api/generated/endpoints.ts',
      schemas: './src/api/generated/model',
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
      target: './src/api/generated/zod.ts',
      client: 'zod',
      clean: true,
    },
  },
})