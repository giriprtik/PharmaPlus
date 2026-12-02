/** Helpers for tests that stub fetch. */
export function json(status: number, body: unknown): Response {
    return new Response(JSON.stringify(body), {
      status,
      headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
    })
  }
  
  export function setCsrfCookie(value = 'token-1') {
    document.cookie = `XSRF-TOKEN=${value}; path=/`
  }
  
  export function clearCsrfCookie() {
    document.cookie = 'XSRF-TOKEN=; path=/; expires=Thu, 01 Jan 1970 00:00:00 GMT'
  }

/** Answer stubbed fetch calls by "METHOD /path". Anything unmatched → 404 problem. */
export function routeFetch(fetchMock: { mockImplementation: (fn: (input: unknown) => Promise<Response>) => unknown },
routes: Record<string, () => Response>) {
fetchMock.mockImplementation(async (input: unknown) => {
const request = input as Request
const key = `${request.method ?? 'GET'} ${new URL(typeof input === 'string' ? input : request.url, 'http://x').pathname}`
return routes[key]?.() ?? json(404, { status: 404, code: 'NOT_FOUND' })
})
}