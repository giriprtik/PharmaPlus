/** RFC 7807 problem JSON as our backend sends it: always with a stable "code". */
export interface Problem {
    status: number
    code: string
    title?: string
    detail?: string
    instance?: string
    [extra: string]: unknown          // e.g. "violations", "currentVersion"
  }
  
  /** Every failed API call throws this. Screens switch on `code`, never on message text. */
  export class ApiError extends Error {
    readonly problem: Problem
  
    constructor(problem: Problem) {
      super(problem.detail ?? problem.code)
      this.name = 'ApiError'
      this.problem = problem
    }
  
    get status(): number {
      return this.problem.status
    }
  
    get code(): string {
      return this.problem.code
    }
  }
  
  /** Our problem JSON if the body is one; otherwise a synthetic problem so callers always get a code. */
  export function toProblem(status: number, body: unknown): Problem {
    if (body && typeof body === 'object' && typeof (body as { code?: unknown }).code === 'string') {
      return { ...(body as Problem), status }
    }
    return { status, code: `HTTP_${status}` }
  }