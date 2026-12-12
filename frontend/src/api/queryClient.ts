import { QueryClient } from '@tanstack/react-query'
import { isProblem } from './problem'

/** Retrying a 4xx never helps, so only network failures and 5xx are retried, and only once. */
export function createQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: 30_000,
        retry: (count, error) => count < 1 && !(isProblem(error) && error.status < 500),
        refetchOnWindowFocus: false,
      },
      mutations: { retry: false },
    },
  })
}
