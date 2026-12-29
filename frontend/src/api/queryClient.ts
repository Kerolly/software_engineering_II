import { QueryClient } from '@tanstack/react-query'
import { toProblemDetail } from './problemDetail'

export function createAppQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        // A 4xx is an answer, not a failure: asking again gives the same one.
        retry: (failures, error) => {
          const { status = 0 } = toProblemDetail(error)
          return failures < 1 && !(status >= 400 && status < 500)
        },
        refetchOnWindowFocus: false,
      },
    },
  })
}

export const queryClient = createAppQueryClient()