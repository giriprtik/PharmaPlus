import { QueryClient } from '@tanstack/react-query'
import { ApiError } from '../api/errors'

/** Retry only what can succeed on retry: network errors and 5xx. Never 4xx (auth, validation, not found). */
function shouldRetry(failureCount: number, error: unknown): boolean {
  if (error instanceof ApiError && error.status >= 400 && error.status < 500) {
    return false
  }
  return failureCount < 2
}

export function createQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: shouldRetry, staleTime: 30_000 },
      mutations: { retry: false },          // a write is never repeated automatically
    },
  })
}