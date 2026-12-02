import createClient, { type Middleware } from 'openapi-fetch'
import { ensureCsrfToken, refreshCsrfToken } from './csrf'
import { ApiError, toProblem } from './errors'
import type { paths } from './schema'

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS'])
export const REQUEST_TIMEOUT_MS = 15_000

/** When the server last received a request from us. Its idle timer restarts on every request. */
let lastServerActivity = Date.now()

export function getLastServerActivity(): number {
  return lastServerActivity
}

/** Every write carries the CSRF header (value from the XSRF-TOKEN cookie). */
const csrfHeader: Middleware = {
  async onRequest({ request }) {
    if (!SAFE_METHODS.has(request.method)) {
      request.headers.set('X-XSRF-TOKEN', await ensureCsrfToken())
    }
    return request
  },
}

/**
 * Typed client: paths, path params, bodies and responses all come from schema.d.ts.
 * Always use it through call(...), which turns failures into ApiError.
 */
export const api = createClient<paths>({
  baseUrl: window.location.origin,                   // same origin: the dev proxy / Nginx route /api
  credentials: 'same-origin',
  // Looked up per call (lets tests stub fetch). No request may hang: 15 s, then NETWORK_ERROR.
  fetch: (request) => globalThis.fetch(request, { signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS) }),
})
api.use(csrfHeader)

// ---- "session ended" notifications (File 6 sends the user to the login page) -------------

const unauthenticatedListeners = new Set<() => void>()

export function onUnauthenticated(listener: () => void): () => void {
  unauthenticatedListeners.add(listener)
  return () => {
    unauthenticatedListeners.delete(listener)
  }
}

// ---- call ---------------------------------------------------------------------------------

type Result<T> = { data?: T; error?: unknown; response: Response }

/**
 * Runs an api.GET/POST/... call: returns the data, or throws ApiError with our code.
 *  - CSRF_TOKEN_INVALID → fetch a fresh token and retry ONCE.
 *  - UNAUTHENTICATED → tell listeners (session gone). INVALID_CREDENTIALS (wrong password) does not.
 * Usage: const company = await call(() => api.GET('/api/v1/companies/{companyId}', { params: { path: { companyId } } }))
 */
export async function call<T>(send: () => Promise<Result<T>>, isRetry = false): Promise<T> {
  let result: Result<T>
  try {
    result = await send()
  } catch (networkFailure) {
    throw new ApiError({ status: 0, code: 'NETWORK_ERROR', detail: String(networkFailure) })
  }
  lastServerActivity = Date.now()

  if (result.response.ok) {
    return result.data as T
  }

  const problem = toProblem(result.response.status, result.error)
  if (problem.code === 'CSRF_TOKEN_INVALID' && !isRetry) {
    await refreshCsrfToken()
    return call(send, true)
  }
  if (problem.code === 'UNAUTHENTICATED') {
    unauthenticatedListeners.forEach((listener) => listener())
  }
  throw new ApiError(problem)
}