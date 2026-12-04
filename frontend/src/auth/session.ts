/**
 * Fallback only: the real value is this session's idle timeout from /me (`idleTimeoutSeconds`),
 * fixed by the server at sign-in from the admin setting (Step 7, F-FE6).
 */
export const SESSION_IDLE_MS = 10 * 60_000
export const IDLE_WARNING_MS = 60_000

export interface IdleState {
  warn: boolean
  expired: boolean
  secondsLeft: number
}

/** Where we are in the server's idle window, given the time of our last request. Pure, for easy testing. */
export function idleState(now: number, lastActivity: number, idleMs = SESSION_IDLE_MS, warnMs = IDLE_WARNING_MS): IdleState {
  const idleFor = now - lastActivity
  return {
    warn: idleFor >= idleMs - warnMs && idleFor < idleMs,
    expired: idleFor >= idleMs,
    secondsLeft: Math.max(0, Math.ceil((idleMs - idleFor) / 1000)),
  }
}