import { describe, expect, it } from 'vitest'
import { idleState } from './session'

const MIN = 60_000
describe('idleState with the session timeout from the server', () => {
  it('warns a minute before a 30-minute timeout, not after 9 minutes', () => {
    const thirty = 30 * 60_000
    expect(idleState(9 * 60_000, 0, thirty).warn).toBe(false)
    expect(idleState(29 * 60_000, 0, thirty).warn).toBe(true)
    expect(idleState(30 * 60_000, 0, thirty).expired).toBe(true)
  })

  it('warns in time for a short 5-minute timeout', () => {
    const five = 5 * 60_000
    expect(idleState(4 * 60_000 + 1, 0, five).warn).toBe(true)
    expect(idleState(5 * 60_000, 0, five).expired).toBe(true)
  })
})

describe('idleState', () => {
  it('is quiet until one minute before the timeout, then warns with a countdown', () => {
    expect(idleState(8 * MIN, 0, 10 * MIN, MIN)).toEqual({ warn: false, expired: false, secondsLeft: 120 })
    expect(idleState(9.5 * MIN, 0, 10 * MIN, MIN)).toEqual({ warn: true, expired: false, secondsLeft: 30 })
  })

  it('is expired at the timeout', () => {
    expect(idleState(10 * MIN, 0, 10 * MIN, MIN)).toEqual({ warn: false, expired: true, secondsLeft: 0 })
  })
})