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