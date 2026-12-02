import { describe, expect, it } from 'vitest'
import { idleState } from './session'

const MIN = 60_000

describe('idleState', () => {
  it('is quiet until one minute before the timeout, then warns with a countdown', () => {
    expect(idleState(8 * MIN, 0, 10 * MIN, MIN)).toEqual({ warn: false, expired: false, secondsLeft: 120 })
    expect(idleState(9.5 * MIN, 0, 10 * MIN, MIN)).toEqual({ warn: true, expired: false, secondsLeft: 30 })
  })

  it('is expired at the timeout', () => {
    expect(idleState(10 * MIN, 0, 10 * MIN, MIN)).toEqual({ warn: false, expired: true, secondsLeft: 0 })
  })
})