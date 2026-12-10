import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { installFakeXhr, type Handler } from './fakeXhr'

// The service tests rely on this fake: a fake that lets a request leak into
// the next test, or that invents a timeout, would make them prove nothing.

const SECRET_BODY = 'SECRET_REQUEST_BODY'

interface Outcome {
  answered: number
  timedOut: number
  status: number
}

function send(method: string, url: string, timeout = 0): Outcome {
  const outcome: Outcome = { answered: 0, timedOut: 0, status: 0 }
  const xhr = new XMLHttpRequest()
  xhr.open(method, url)
  xhr.timeout = timeout
  xhr.onloadend = () => {
    outcome.answered += 1
    outcome.status = xhr.status
  }
  xhr.ontimeout = () => {
    outcome.timedOut += 1
  }
  xhr.send(JSON.stringify({ password: SECRET_BODY }))
  return outcome
}

function thrownBy(action: () => void): unknown {
  try {
    action()
  } catch (error) {
    return error
  }
  return undefined
}

beforeEach(() => {
  vi.useFakeTimers()
})

afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('installFakeXhr', () => {
  it('answers with the handler in place when the request was sent', () => {
    let handler: Handler = () => ({ status: 204 })
    installFakeXhr(() => handler)

    const outcome = send('GET', '/first')
    handler = () => ({ status: 500 })
    vi.runAllTimers()

    expect(outcome.answered, 'number of answers').toBe(1)
    expect(outcome.status, 'status given by the handler of the send').toBe(204)
  })

  it('fails the teardown when a request is still pending', () => {
    const fake = installFakeXhr(() => () => ({ status: 204 }))
    send('GET', '/answered')
    vi.runAllTimers()
    send('POST', '/left-pending')

    const error = thrownBy(fake.uninstall)

    expect(error, 'teardown error').toBeInstanceOf(Error)
    const message = (error as Error).message
    expect(message).toContain('POST /left-pending')
    expect(message).not.toContain('/answered')
    expect(message, 'a body may hold credentials').not.toContain(SECRET_BODY)
  })

  it('restores XMLHttpRequest and drops late answers even when the teardown fails', () => {
    const original = globalThis.XMLHttpRequest
    const fake = installFakeXhr(() => () => ({ status: 204 }))
    expect(globalThis.XMLHttpRequest, 'the fake is installed').not.toBe(original)
    const outcome = send('GET', '/left-pending')

    thrownBy(fake.uninstall)
    vi.runAllTimers()

    expect(globalThis.XMLHttpRequest === original, 'XMLHttpRequest is restored').toBe(true)
    expect(outcome.answered, 'answers after the teardown').toBe(0)
  })

  it('times out a silent request only when a timeout is set', () => {
    installFakeXhr(() => () => 'silent')
    const bounded = send('GET', '/bounded', 50)
    const unbounded = send('GET', '/unbounded')

    vi.advanceTimersByTime(49)
    expect(bounded, 'bounded request before its timeout').toMatchObject({ answered: 0, timedOut: 0 })

    vi.advanceTimersByTime(1)
    expect(bounded, 'bounded request at its timeout').toMatchObject({ answered: 0, timedOut: 1 })

    vi.advanceTimersByTime(3_600_000)
    expect(bounded.timedOut, 'a request times out once').toBe(1)
    expect(unbounded, 'request without a timeout').toMatchObject({ answered: 0, timedOut: 0 })
  })
})
