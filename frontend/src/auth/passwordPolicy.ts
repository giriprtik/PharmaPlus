import { ApiError } from '../api/errors'

/** Rule codes the backend's PasswordPolicy can report (must match PasswordPolicy.java). */
export const PASSWORD_RULES = ['BLANK', 'TOO_SHORT', 'TOO_LONG', 'CONTAINS_USERNAME', 'SAME_AS_CURRENT'] as const
export type PasswordRule = (typeof PASSWORD_RULES)[number]

export interface PolicyFailure {
  rules: PasswordRule[]
  minLength?: number
  maxBytes?: number
}

function isRule(value: unknown): value is PasswordRule {
  return typeof value === 'string' && (PASSWORD_RULES as readonly string[]).includes(value)
}

function numberOrUndefined(value: unknown): number | undefined {
  return typeof value === 'number' ? value : undefined
}

/** The broken rules from a 422 PASSWORD_POLICY_VIOLATION, or null for any other error. Unknown codes are ignored. */
export function policyFailure(error: unknown): PolicyFailure | null {
  if (!(error instanceof ApiError) || error.code !== 'PASSWORD_POLICY_VIOLATION') {
    return null
  }
  const raw = Array.isArray(error.problem.violations) ? error.problem.violations : []
  return {
    rules: raw.filter(isRule),
    minLength: numberOrUndefined(error.problem.minLength),
    maxBytes: numberOrUndefined(error.problem.maxBytes),
  }
}