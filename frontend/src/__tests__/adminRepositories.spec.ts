import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import {
  AdminUnavailableError,
  getAdminRepositories,
  SessionExpiredError,
} from '../services/adminRepositories'
import { installFakeXhr, type FakeXhr, type Reply } from './fakeXhr'
import { caught, expectNothingKept, SENTINEL, track } from './serviceErrors'

// The real axios runs against a fake XMLHttpRequest: only the real one builds
// the url and applies the timeout.

const repositories = [
  {
    id: 1,
    name: 'one',
    description: 'The first one',
    language: 'TypeScript',
    pushedAt: '2026-01-02T00:00:00Z',
    selected: true,
  },
  { id: 2, name: 'two', description: null, language: null, pushedAt: null, selected: false },
]

// Valid, with the sentinel in two fields: it is still there when one of them
// is replaced by an invalid value.
const witness = { ...repositories[0], name: SENTINEL, description: SENTINEL }

let fakeXhr: FakeXhr
let reply: Reply

function summary(): string[] {
  return fakeXhr.requests.map(({ method, url }) => `${method} ${url}`)
}

beforeEach(() => {
  reply = { status: 200, body: repositories }
  fakeXhr = installFakeXhr(() => () => reply)
})

afterEach(() => {
  vi.useRealTimers()
  fakeXhr.uninstall()
})

describe('getAdminRepositories', () => {
  it('sends GET /api/admin/repositories with a relative url and no body', async () => {
    await getAdminRepositories()

    expect(summary()).toEqual(['GET /api/admin/repositories'])
    expect(fakeXhr.requests[0]?.body).toBeNull()
  })

  it('returns the repositories in order, null fields included', async () => {
    await expect(getAdminRepositories()).resolves.toStrictEqual(repositories)
  })

  it('returns an empty list', async () => {
    reply = { status: 200, body: [] }

    await expect(getAdminRepositories()).resolves.toStrictEqual([])
  })

  it('returns only the six fields of each repository', async () => {
    reply = {
      status: 200,
      body: repositories.map((repository) => ({ ...repository, extra: SENTINEL })),
    }

    await expect(getAdminRepositories()).resolves.toStrictEqual(repositories)
  })

  it('rejects a 401 with SessionExpiredError', async () => {
    reply = { status: 401, body: { error: 'unauthorized', message: SENTINEL } }

    const error = await caught(getAdminRepositories())

    expect(error).toBeInstanceOf(SessionExpiredError)
    expectNothingKept(error)
  })

  it.each<[string, Reply]>([
    ['403', { status: 403, body: { status: 403, error: 'Forbidden', path: SENTINEL } }],
    ['500', { status: 500, body: { error: SENTINEL } }],
    ['502', { status: 502, body: { error: 'github_error', message: SENTINEL } }],
    ['503', { status: 503, body: { error: 'github_unavailable', message: SENTINEL } }],
    ['a network error', 'network-error'],
  ])('rejects with AdminUnavailableError on %s', async (_label, failure) => {
    reply = failure

    const error = await caught(getAdminRepositories())

    expect(error).toBeInstanceOf(AdminUnavailableError)
    expectNothingKept(error)
  })

  it.each<[string, unknown]>([
    ['an object body', { error: SENTINEL }],
    ['a string body', SENTINEL],
    ['a null entry', [witness, null]],
    ['a string id', [{ ...witness, id: '1' }]],
    ['a zero id', [{ ...witness, id: 0 }]],
    // JSON.parse rounds such an id: it could name another repository.
    ['an id above the safe integers', [{ ...witness, id: Number.MAX_SAFE_INTEGER + 1 }]],
    ['a numeric name', [{ ...witness, name: 42 }]],
    ['a numeric description', [{ ...witness, description: 42 }]],
    ['a numeric language', [{ ...witness, language: 42 }]],
    ['a numeric pushedAt', [{ ...witness, pushedAt: 42 }]],
    ['a string selected', [{ ...witness, selected: 'false' }]],
    ['an invalid entry after a valid one', [witness, { ...witness, id: '2' }]],
  ])('rejects with AdminUnavailableError on a 200 with %s', async (_label, body) => {
    reply = { status: 200, body }

    const error = await caught(getAdminRepositories())

    expect(error).toBeInstanceOf(AdminUnavailableError)
    expectNothingKept(error)
  })

  // The backend waits for GitHub up to 15 s by default before its 503: a
  // shorter limit here would hide that answer.
  it('gives up on a silent list at 20 s, not before', async () => {
    vi.useFakeTimers()
    reply = 'silent'

    const outcome = track(getAdminRepositories())
    await vi.advanceTimersByTimeAsync(0)
    expect(summary(), 'the silent request is sent').toEqual(['GET /api/admin/repositories'])

    await vi.advanceTimersByTimeAsync(19_999)
    expect(outcome.state, 'after 19 999 ms').toBe('pending')

    await vi.advanceTimersByTimeAsync(1)
    expect(outcome.state, 'after 20 000 ms').toBe('rejected')
    expect(outcome.error).toBeInstanceOf(AdminUnavailableError)
    expectNothingKept(outcome.error)
  })
})
