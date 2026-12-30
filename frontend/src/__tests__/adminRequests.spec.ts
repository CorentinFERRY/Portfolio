import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import {
  installFakeXhr,
  type FakeXhr,
  type Handler,
  type RecordedRequest,
  type Reply,
} from './fakeXhr'
import { track, type Outcome } from './serviceErrors'

// The admin requests share one queue: the backend clears the CSRF cookie when
// it answers any authenticated request (ADR 0021), so a change sent while
// another admin request is in flight can lose its token. The queue is seen
// through the repository service, with the real axios.

const CSRF_COOKIE = '__Host-XSRF-TOKEN'
const CSRF = 'GET /api/auth/csrf'
const LIST = 'GET /api/admin/repositories'
const PUBLISH = 'PUT /api/admin/repositories/1/selection'
const UNPUBLISH = 'DELETE /api/admin/repositories/2/selection'

// The timeline of each operation that succeeds, alone.
const READ_DONE = [`sent ${LIST}`, `200 ${LIST}`]
const PUBLISH_DONE = [`sent ${CSRF}`, `204 ${CSRF}`, `sent ${PUBLISH}`, `204 ${PUBLISH}`]
const UNPUBLISH_DONE = [`sent ${CSRF}`, `204 ${CSRF}`, `sent ${UNPUBLISH}`, `204 ${UNPUBLISH}`]

// Loaded again before each test, so that no queue goes from one test to the next.
let service: typeof import('../services/adminRepositories')
let fakeXhr: FakeXhr
let events: { index: number; what: string }[]
// Answers of each request, in order; a success once they are used up.
let replies: Record<string, Reply[]>
let issuedTokens: number

const read = () => service.getAdminRepositories()
const publish = () => service.selectRepository(1)
const unpublish = () => service.deselectRepository(2)

function nameOf({ method, url }: RecordedRequest): string {
  return `${method} ${url}`
}

function csrfCookie(): string | undefined {
  const prefix = `${CSRF_COOKIE}=`
  return document.cookie
    .split('; ')
    .find((cookie) => cookie.startsWith(prefix))
    ?.slice(prefix.length)
}

function setCsrfCookie(value: string): void {
  document.cookie = `${CSRF_COOKIE}=${value}; Path=/; Secure; SameSite=Strict`
}

function clearCsrfCookie(): void {
  document.cookie = `${CSRF_COOKIE}=; Path=/; Secure; Expires=Thu, 01 Jan 1970 00:00:00 GMT`
}

/**
 * Answers like the backend. The cookie is the one the request was sent with:
 * - the csrf route gives a token only to a request that carried none;
 * - a change is refused without a header equal to its cookie;
 * - the answer to any other authenticated request clears the cookie.
 */
function replyTo(request: RecordedRequest, cookieSent: string | undefined): Reply {
  const name = nameOf(request)
  const planned = replies[name]?.shift()
  if (name === CSRF) {
    if (planned === undefined && cookieSent === undefined) {
      issuedTokens += 1
      setCsrfCookie(`token-${issuedTokens}`)
    }
    return planned ?? { status: 204 }
  }
  const isRead = request.method === 'GET'
  if (!isRead && (cookieSent === undefined || request.headers['x-xsrf-token'] !== cookieSent)) {
    return { status: 403 }
  }
  // Without an answer, the browser has no header to clear the cookie from.
  if (typeof planned !== 'string') {
    clearCsrfCookie()
  }
  return planned ?? (isRead ? { status: 200, body: [] } : { status: 204 })
}

// Called by the fake when a request is sent, just before it is recorded.
function onSend(): Handler {
  const index = fakeXhr.requests.length
  const cookieSent = csrfCookie()
  events.push({ index, what: 'sent' })
  return (request) => {
    const reply = replyTo(request, cookieSent)
    if (reply !== 'silent') {
      events.push({ index, what: typeof reply === 'string' ? reply : String(reply.status) })
    }
    return reply
  }
}

/** Every request sent and every answer given, in order. */
function timeline(): string[] {
  return events.map(({ index, what }) => `${what} ${nameOf(fakeXhr.requests[index]!)}`)
}

/** 'pending', 'resolved', or the name of the error. */
function resultOf({ state, error }: Outcome): string {
  return state === 'rejected' ? (error as Error).name : state
}

/** The X-XSRF-TOKEN header of each change sent, in order. */
function tokensSent(): (string | undefined)[] {
  return fakeXhr.requests
    .filter(({ method }) => method !== 'GET')
    .map(({ headers }) => headers['x-xsrf-token'])
}

/**
 * Starts an operation from a timer, without moving the clock. The fake answers
 * a request 1 ms after it was sent by a timer, but at once when it was sent
 * between two moves of the clock, so before the requests already in flight.
 */
async function start(operation: () => Promise<unknown>): Promise<Outcome> {
  const started = new Promise<Outcome>((resolve) => {
    setTimeout(() => resolve(track(operation())))
  })
  await vi.advanceTimersByTimeAsync(0)
  return started
}

/** Far more than every answer needs, far less than a timeout. */
async function settle(): Promise<void> {
  await vi.advanceTimersByTimeAsync(100)
}

beforeEach(async () => {
  vi.resetModules()
  service = await import('../services/adminRepositories')
  events = []
  replies = {}
  issuedTokens = 0
  vi.useFakeTimers()
  fakeXhr = installFakeXhr(onSend)
})

// The clock first: uninstall throws when a request is still pending.
afterEach(() => {
  vi.useRealTimers()
  clearCsrfCookie()
  fakeXhr.uninstall()
})

describe('csrf token of a change', () => {
  it('is its own when another change is in flight', async () => {
    const first = await start(publish)
    await vi.advanceTimersByTimeAsync(1)
    expect(timeline(), 'the first change is in flight').toEqual([
      `sent ${CSRF}`,
      `204 ${CSRF}`,
      `sent ${PUBLISH}`,
    ])

    const second = await start(unpublish)
    await settle()

    expect({
      results: [first, second].map(resultOf),
      tokens: tokensSent(),
      timeline: timeline(),
    }).toEqual({
      results: ['resolved', 'resolved'],
      tokens: ['token-1', 'token-2'],
      timeline: [
        `sent ${CSRF}`,
        `204 ${CSRF}`,
        `sent ${PUBLISH}`,
        `204 ${PUBLISH}`,
        `sent ${CSRF}`,
        `204 ${CSRF}`,
        `sent ${UNPUBLISH}`,
        `204 ${UNPUBLISH}`,
      ],
    })
  })

  // A login leaves such a cookie: it fetches a token after its success.
  it('is not lost to a read in flight', async () => {
    setCsrfCookie('token-of-the-login')
    const list = await start(read)
    expect(timeline(), 'the read is in flight').toEqual([`sent ${LIST}`])

    const change = await start(publish)
    await settle()

    expect({
      results: [list, change].map(resultOf),
      tokens: tokensSent(),
      timeline: timeline(),
    }).toEqual({
      results: ['resolved', 'resolved'],
      tokens: ['token-1'],
      timeline: [
        `sent ${LIST}`,
        `200 ${LIST}`,
        `sent ${CSRF}`,
        `204 ${CSRF}`,
        `sent ${PUBLISH}`,
        `204 ${PUBLISH}`,
      ],
    })
  })
})

describe('one operation at a time', () => {
  // The second one is started before the first request of the first is
  // answered, so between the csrf fetch of a change and the change itself.
  it.each([
    ['two reads', read, read, [...READ_DONE, ...READ_DONE]],
    ['a read, then a change', read, publish, [...READ_DONE, ...PUBLISH_DONE]],
    ['a change, then a read', publish, read, [...PUBLISH_DONE, ...READ_DONE]],
    ['two changes', publish, unpublish, [...PUBLISH_DONE, ...UNPUBLISH_DONE]],
  ])('never has two requests in flight for %s', async (_label, first, second, expected) => {
    const outcomes = [await start(first), await start(second)]
    await settle()

    expect({ results: outcomes.map(resultOf), timeline: timeline() }).toEqual({
      results: ['resolved', 'resolved'],
      timeline: expected,
    })
  })

  it('keeps the order of three operations', async () => {
    const outcomes = [await start(publish), await start(read), await start(unpublish)]
    await settle()

    expect({ results: outcomes.map(resultOf), timeline: timeline() }).toEqual({
      results: ['resolved', 'resolved', 'resolved'],
      timeline: [...PUBLISH_DONE, ...READ_DONE, ...UNPUBLISH_DONE],
    })
  })
})

// The timelines also prove that nothing is sent again after a failure.
describe('after a failure', () => {
  it.each<[string, () => Promise<unknown>, string, Reply, string, string[]]>([
    [
      'a read that gets a 500',
      read,
      LIST,
      { status: 500 },
      'AdminUnavailableError',
      [`sent ${LIST}`, `500 ${LIST}`],
    ],
    [
      'a csrf fetch that gets a 500',
      publish,
      CSRF,
      { status: 500 },
      'AdminUnavailableError',
      [`sent ${CSRF}`, `500 ${CSRF}`],
    ],
    [
      'a change that gets a network error',
      publish,
      PUBLISH,
      'network-error',
      'UnknownOutcomeError',
      [`sent ${CSRF}`, `204 ${CSRF}`, `sent ${PUBLISH}`, `network-error ${PUBLISH}`],
    ],
  ])('sends the next change after %s', async (_label, first, failing, reply, error, failed) => {
    replies = { [failing]: [reply] }

    const outcomes = [await start(first), await start(unpublish)]
    await settle()

    expect({ results: outcomes.map(resultOf), timeline: timeline() }).toEqual({
      results: [error, 'resolved'],
      timeline: [...failed, ...UNPUBLISH_DONE],
    })
  })

  // The csrf fetch is answered 1 ms after its sending, and the change follows.
  it.each([
    ['csrf fetch', CSRF, 10_000, 'AdminUnavailableError', [`sent ${CSRF}`]],
    [
      'change',
      PUBLISH,
      20_001,
      'UnknownOutcomeError',
      [`sent ${CSRF}`, `204 ${CSRF}`, `sent ${PUBLISH}`],
    ],
  ])('sends the next change once a silent %s is given up', async (_label, silent, limit, error, before) => {
    replies = { [silent]: ['silent'] }

    const outcomes = [await start(publish), await start(unpublish)]
    await vi.advanceTimersByTimeAsync(limit - 1)
    const waiting = { results: outcomes.map(resultOf), timeline: timeline() }
    await vi.advanceTimersByTimeAsync(1)
    await settle()

    expect({ waiting, results: outcomes.map(resultOf), timeline: timeline() }).toEqual({
      waiting: { results: ['pending', 'pending'], timeline: before },
      results: [error, 'resolved'],
      timeline: [...before, ...UNPUBLISH_DONE],
    })
  })
})

describe('time limit', () => {
  // One assertion for the four instants, so that none can hide the next ones.
  it('starts when a request is sent, not when it enters the queue', async () => {
    replies = { [LIST]: ['silent', 'silent'] }
    const outcomes = [await start(read), await start(read)]
    const snapshot = () => ({ results: outcomes.map(resultOf), sent: fakeXhr.requests.length })

    await vi.advanceTimersByTimeAsync(19_999)
    const at19999 = snapshot()
    await vi.advanceTimersByTimeAsync(1)
    const at20000 = snapshot()
    await vi.advanceTimersByTimeAsync(19_999)
    const at39999 = snapshot()
    await vi.advanceTimersByTimeAsync(1)
    const at40000 = snapshot()

    expect({ at19999, at20000, at39999, at40000 }).toEqual({
      at19999: { results: ['pending', 'pending'], sent: 1 },
      at20000: { results: ['AdminUnavailableError', 'pending'], sent: 2 },
      at39999: { results: ['AdminUnavailableError', 'pending'], sent: 2 },
      at40000: { results: ['AdminUnavailableError', 'AdminUnavailableError'], sent: 2 },
    })
  })
})
