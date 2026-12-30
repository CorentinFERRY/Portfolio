import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { installFakeXhr, type FakeXhr, type Reply } from './fakeXhr'
import { caught, expectNothingKept, SENTINEL, track } from './serviceErrors'

// The real axios runs against a fake XMLHttpRequest: axios adds the
// X-XSRF-TOKEN header inside its xhr adapter.

type Method = 'PUT' | 'DELETE'

const METHODS: Method[] = ['PUT', 'DELETE']
const CSRF_COOKIE = '__Host-XSRF-TOKEN'
const CSRF = 'GET /api/auth/csrf'

// Loaded again before each test, so that no state of the module goes from one
// test to the next. Its error classes are then new ones too.
let service: typeof import('../services/adminRepositories')
let fakeXhr: FakeXhr
let csrfReply: Reply
let changeReply: Reply

function change(method: Method, id = 42): Promise<void> {
  return method === 'PUT' ? service.selectRepository(id) : service.deselectRepository(id)
}

function selectionOf(method: Method, id = 42): string {
  return `${method} /api/admin/repositories/${id}/selection`
}

function summary(): string[] {
  return fakeXhr.requests.map(({ method, url }) => `${method} ${url}`)
}

function clearCookie(name: string, attributes: string): void {
  document.cookie = `${name}=; ${attributes}; Expires=Thu, 01 Jan 1970 00:00:00 GMT`
}

// Like the backend, gives a token only to a browser that has none.
function answerCsrf(): Reply {
  if (!document.cookie.includes(`${CSRF_COOKIE}=`)) {
    document.cookie = `${CSRF_COOKIE}=token-1; Path=/; Secure; SameSite=Strict`
  }
  return csrfReply
}

beforeEach(async () => {
  vi.resetModules()
  service = await import('../services/adminRepositories')
  csrfReply = { status: 204 }
  changeReply = { status: 204 }
  fakeXhr = installFakeXhr(
    () => (request) => (request.url === '/api/auth/csrf' ? answerCsrf() : changeReply),
  )
})

afterEach(() => {
  vi.useRealTimers()
  clearCookie(CSRF_COOKIE, 'Path=/; Secure')
  clearCookie('XSRF-TOKEN', 'Path=/')
  fakeXhr.uninstall()
})

describe('request', () => {
  it.each(METHODS)('fetches a csrf token, then sends %s without a body', async (method) => {
    await change(method)

    expect(summary()).toEqual([CSRF, selectionOf(method)])
    expect(fakeXhr.requests[1]?.body).toBeNull()
  })

  it.each(METHODS)(
    'sends X-XSRF-TOKEN on %s from the __Host-XSRF-TOKEN cookie, not from XSRF-TOKEN',
    async (method) => {
      document.cookie = 'XSRF-TOKEN=wrong-cookie; Path=/'

      await change(method)

      expect(fakeXhr.requests[1]?.headers['x-xsrf-token']).toBe('token-1')
    },
  )

  it.each<[Method, number]>([
    ['PUT', 1.5],
    ['DELETE', NaN],
  ])('sends nothing at all for %s %s', async (method, id) => {
    const outcome = track(change(method, id))
    // Long enough for every request to be sent and answered, even one that the
    // service would not wait for.
    await vi.waitUntil(() => outcome.state !== 'pending')
    await new Promise((resolve) => setTimeout(resolve))

    // First, so that it is checked even when the call succeeds.
    expect(summary(), 'requests sent').toEqual([])
    expect(outcome.error).toBeInstanceOf(service.AdminUnavailableError)
    expectNothingKept(outcome.error)
  })

  it.each(METHODS)('does not send %s when the csrf fetch fails', async (method) => {
    csrfReply = { status: 500, body: { error: SENTINEL } }

    const error = await caught(change(method))

    expect(error).toBeInstanceOf(service.AdminUnavailableError)
    expectNothingKept(error)
    expect(summary()).toEqual([CSRF])
  })
})

describe('csrf fetch of several changes', () => {
  it('sends two simultaneous changes one after the other, each after its own csrf fetch', async () => {
    await Promise.all([change('PUT', 1), change('DELETE', 2)])

    expect(summary()).toEqual([CSRF, selectionOf('PUT', 1), CSRF, selectionOf('DELETE', 2)])
  })

  it('rejects each change whose own csrf fetch fails, then fetches again', async () => {
    csrfReply = { status: 500, body: { error: SENTINEL } }

    const errors = await Promise.all([caught(change('PUT', 1)), caught(change('DELETE', 2))])

    expect(summary(), 'requests of the two failed changes').toEqual([CSRF, CSRF])
    // Together, so that neither check can hide the other.
    expect(
      errors.map((error) => (error as Error).constructor),
      'errors of the PUT and of the DELETE',
    ).toEqual([service.AdminUnavailableError, service.AdminUnavailableError])

    csrfReply = { status: 204 }
    // Settled, not awaited: a failure must not hide the check of the requests.
    await Promise.allSettled([change('PUT', 3)])

    expect(summary(), 'requests once a new change is made').toEqual([
      CSRF,
      CSRF,
      CSRF,
      selectionOf('PUT', 3),
    ])
  })

  it('fetches again for a later change', async () => {
    await change('PUT', 1)
    await Promise.allSettled([change('DELETE', 2)])

    expect(summary()).toEqual([CSRF, selectionOf('PUT', 1), CSRF, selectionOf('DELETE', 2)])
  })
})

// Each test also checks that the change was sent once: no automatic retry.
describe('refused change', () => {
  it.each(METHODS)('rejects a 401 on %s with SessionExpiredError', async (method) => {
    changeReply = { status: 401, body: { error: 'unauthorized', message: SENTINEL } }

    const error = await caught(change(method))

    expect(error).toBeInstanceOf(service.SessionExpiredError)
    expectNothingKept(error)
    expect(summary()).toEqual([CSRF, selectionOf(method)])
  })

  it.each(METHODS)('rejects a 403 on %s with RequestForbiddenError', async (method) => {
    changeReply = { status: 403, body: { status: 403, error: 'Forbidden', path: SENTINEL } }

    const error = await caught(change(method))

    expect(error).toBeInstanceOf(service.RequestForbiddenError)
    expectNothingKept(error)
    expect(summary()).toEqual([CSRF, selectionOf(method)])
  })

  it('rejects repository_not_found on PUT with RepositoryNotFoundError', async () => {
    changeReply = { status: 404, body: { error: 'repository_not_found', message: SENTINEL } }

    const error = await caught(change('PUT'))

    expect(error).toBeInstanceOf(service.RepositoryNotFoundError)
    expectNothingKept(error)
    expect(summary()).toEqual([CSRF, selectionOf('PUT')])
  })

  it.each<[Method, number, string]>([
    ['PUT', 400, 'invalid_request'],
    ['DELETE', 400, 'invalid_request'],
    ['PUT', 502, 'github_error'],
    ['PUT', 503, 'github_unavailable'],
  ])('rejects with AdminUnavailableError on %s %i %s', async (method, status, code) => {
    changeReply = { status, body: { error: code, message: SENTINEL } }

    const error = await caught(change(method))

    expect(error).toBeInstanceOf(service.AdminUnavailableError)
    expectNothingKept(error)
    expect(summary()).toEqual([CSRF, selectionOf(method)])
  })
})

describe.each(METHODS)('unknown outcome of %s', (method) => {
  it.each<[string, Reply]>([
    ['500', { status: 500, body: { error: SENTINEL } }],
    ['a 502 without a known code', { status: 502, body: SENTINEL }],
    ['a 404 without a known code', { status: 404, body: { error: 'Not Found', path: SENTINEL } }],
    ['a 200', { status: 200, body: SENTINEL }],
    ['a network error', 'network-error'],
  ])(`rejects ${method} with UnknownOutcomeError on %s`, async (_label, reply) => {
    changeReply = reply

    const error = await caught(change(method))

    expect(error).toBeInstanceOf(service.UnknownOutcomeError)
    expectNothingKept(error)
    expect(summary()).toEqual([CSRF, selectionOf(method)])
  })

  // The backend waits for GitHub up to 15 s by default before its 503: a
  // shorter limit here would turn that clear refusal into an unknown outcome.
  it(`gives up on a silent ${method} at 20 s, not before`, async () => {
    vi.useFakeTimers()
    changeReply = 'silent'

    const outcome = track(change(method))
    await vi.advanceTimersByTimeAsync(0)
    expect(summary(), 'the silent request is sent').toEqual([CSRF, selectionOf(method)])

    await vi.advanceTimersByTimeAsync(19_999)
    expect(outcome.state, 'after 19 999 ms').toBe('pending')

    await vi.advanceTimersByTimeAsync(1)
    expect(outcome.state, 'after 20 000 ms').toBe('rejected')
    expect(outcome.error).toBeInstanceOf(service.UnknownOutcomeError)
    expectNothingKept(outcome.error)
  })
})
