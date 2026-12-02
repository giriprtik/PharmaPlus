/**
 * Must match the backend's pharmaplus.security.session-idle-timeout (default 10m).
 * F-FE6: read it from the settings API once the settings module exists (Step 7).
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