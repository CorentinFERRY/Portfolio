import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import {
  AuthUnavailableError,
  fetchCsrf,
  InvalidCredentialsError,
  login,
  logout,
  me,
} from '../services/auth'

// The real axios runs against a fake XMLHttpRequest: axios adds the
// X-XSRF-TOKEN header inside its xhr adapter, so mocking axios itself would
// prove nothing about that header.

const SENTINEL = 'SECRET_SERVER_DETAIL'
const CSRF_COOKIE = '__Host-XSRF-TOKEN'

type Reply = { status: number; body?: unknown } | 'network-error'

interface RecordedRequest {
  method: string
  url: string
  headers: Record<string, string>
  body: unknown
}

let requests: RecordedRequest[]
let handler: (request: RecordedRequest) => Reply
let issuedCsrfTokens: number

function setCsrfCookie(value: string): void {
  document.cookie = `${CSRF_COOKIE}=${value}; Path=/; Secure; SameSite=Strict`
}

function clearCookie(name: string, attributes = '; Path=/; Secure'): void {
  document.cookie = `${name}=${attributes}; Expires=Thu, 01 Jan 1970 00:00:00 GMT`
}

function is(request: RecordedRequest, method: string, url: string): boolean {
  return request.method === method && request.url === url
}

// Behaves like the backend of group C: GET /api/auth/csrf issues a new token,
// a successful login or logout clears it.
function realisticBackend(request: RecordedRequest): Reply {
  if (is(request, 'GET', '/api/auth/csrf')) {
    issuedCsrfTokens += 1
    setCsrfCookie(`token-${issuedCsrfTokens}`)
    return { status: 204 }
  }
  if (is(request, 'POST', '/api/auth/login') || is(request, 'POST', '/api/auth/logout')) {
    clearCookie(CSRF_COOKIE)
    return { status: 204 }
  }
  if (is(request, 'GET', '/api/auth/me')) {
    return { status: 200, body: { username: 'admin' } }
  }
  return { status: 404 }
}

function failing(method: string, url: string, reply: Reply): (request: RecordedRequest) => Reply {
  return (request) => (is(request, method, url) ? reply : realisticBackend(request))
}

class FakeXMLHttpRequest {
  onloadend: (() => void) | null = null
  onerror: ((event: unknown) => void) | null = null
  onabort: (() => void) | null = null
  ontimeout: (() => void) | null = null
  readyState = 0
  status = 0
  statusText = ''
  responseText = ''
  responseURL = ''
  timeout = 0
  private method = ''
  private url = ''
  private readonly headers: Record<string, string> = {}
  private responseHeaders = ''

  open(method: string, url: string): void {
    this.method = method
    this.url = url
  }

  setRequestHeader(name: string, value: string): void {
    this.headers[name.toLowerCase()] = value
  }

  getAllResponseHeaders(): string {
    return this.responseHeaders
  }

  addEventListener(): void {}

  removeEventListener(): void {}

  abort(): void {}

  send(body: string | null): void {
    const request: RecordedRequest = {
      method: this.method,
      url: this.url,
      headers: { ...this.headers },
      body: body === null ? null : JSON.parse(body),
    }
    requests.push(request)

    setTimeout(() => {
      const reply = handler(request)

      if (reply === 'network-error') {
        this.onerror?.({})
        return
      }
      this.readyState = 4
      this.status = reply.status
      if (reply.body !== undefined) {
        this.responseText = typeof reply.body === 'string' ? reply.body : JSON.stringify(reply.body)
        this.responseHeaders = 'content-type: application/json\r\n'
      }
      this.onloadend?.()
    })
  }
}

function summary(): string[] {
  return requests.map((request) => `${request.method} ${request.url}`)
}

async function caught(promise: Promise<unknown>): Promise<unknown> {
  return promise.then(
    () => {
      throw new Error('expected a rejection')
    },
    (error: unknown) => error,
  )
}

function expectNoServerDetail(error: unknown, ...secrets: string[]): void {
  const typed = error as Error & { cause?: unknown }

  expect(typed).not.toHaveProperty('response')
  expect(typed).not.toHaveProperty('config')
  expect(typed.cause).toBeUndefined()
  for (const secret of [SENTINEL, ...secrets]) {
    expect(typed.message).not.toContain(secret)
    expect(JSON.stringify(typed)).not.toContain(secret)
    expect(String(typed)).not.toContain(secret)
  }
}

const serverFailures: ReadonlyArray<readonly [string, Reply]> = [
  ['403', { status: 403, body: { status: 403, error: 'Forbidden', path: SENTINEL } }],
  ['500', { status: 500, body: { error: SENTINEL } }],
  ['503', { status: 503, body: SENTINEL }],
  ['a network error', 'network-error'],
]

beforeEach(() => {
  requests = []
  issuedCsrfTokens = 0
  handler = realisticBackend
  vi.stubGlobal('XMLHttpRequest', FakeXMLHttpRequest)
})

afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
  clearCookie(CSRF_COOKIE)
  clearCookie('XSRF-TOKEN', '; Path=/')
})

describe('fetchCsrf', () => {
  it('sends GET /api/auth/csrf with a relative url and no body', async () => {
    await fetchCsrf()

    expect(summary()).toEqual(['GET /api/auth/csrf'])
    expect(requests[0]?.body).toBeNull()
  })

  it.each(serverFailures)('rejects with the generic error on %s', async (_label, reply) => {
    handler = failing('GET', '/api/auth/csrf', reply)

    const error = await caught(fetchCsrf())

    expect(error).toBeInstanceOf(AuthUnavailableError)
    expectNoServerDetail(error)
  })
})

describe('login', () => {
  const credentials = { username: 'SECRET_USERNAME', password: 'SECRET_PASSWORD' }

  it('fetches a csrf token, posts the credentials as json, then fetches a new token', async () => {
    await login(credentials)

    expect(summary()).toEqual(['GET /api/auth/csrf', 'POST /api/auth/login', 'GET /api/auth/csrf'])
    expect(requests[1]?.body).toEqual(credentials)
    expect(requests[1]?.headers['content-type']).toMatch(/^application\/json/)
  })

  it('sends X-XSRF-TOKEN from the __Host-XSRF-TOKEN cookie, not from XSRF-TOKEN', async () => {
    document.cookie = 'XSRF-TOKEN=wrong-cookie; Path=/'

    await login(credentials)

    expect(requests[1]?.headers['x-xsrf-token']).toBe('token-1')
  })

  it('leaves a fresh csrf cookie after the backend cleared it on login', async () => {
    await login(credentials)

    expect(document.cookie).toContain(`${CSRF_COOKIE}=token-2`)
  })

  it('rejects a 401 invalid_credentials with InvalidCredentialsError and keeps the token', async () => {
    handler = failing('POST', '/api/auth/login', {
      status: 401,
      body: { error: 'invalid_credentials' },
    })

    const error = await caught(login(credentials))

    expect(error).toBeInstanceOf(InvalidCredentialsError)
    expect(summary()).toEqual(['GET /api/auth/csrf', 'POST /api/auth/login'])
  })

  it('keeps no server detail and no credential in InvalidCredentialsError', async () => {
    handler = failing('POST', '/api/auth/login', {
      status: 401,
      body: { error: SENTINEL, message: SENTINEL },
    })

    const error = await caught(login(credentials))

    expect(error).toBeInstanceOf(InvalidCredentialsError)
    expectNoServerDetail(error, credentials.username, credentials.password)
  })

  it.each([
    ['400', { status: 400, body: { error: SENTINEL } }] as const,
    ...serverFailures,
  ])('rejects with the generic error on %s', async (_label, reply) => {
    handler = failing('POST', '/api/auth/login', reply)

    const error = await caught(login(credentials))

    expect(error).toBeInstanceOf(AuthUnavailableError)
    expect(error).not.toBeInstanceOf(InvalidCredentialsError)
    expectNoServerDetail(error, credentials.username, credentials.password)
  })

  it('does not post the credentials when the first csrf fetch fails', async () => {
    handler = failing('GET', '/api/auth/csrf', { status: 500, body: SENTINEL })

    const error = await caught(login(credentials))

    expect(error).toBeInstanceOf(AuthUnavailableError)
    expect(summary()).toEqual(['GET /api/auth/csrf'])
  })

  it('resolves when the login succeeds but the next csrf fetch fails', async () => {
    let csrfFetches = 0
    handler = (request) => {
      if (is(request, 'GET', '/api/auth/csrf')) {
        csrfFetches += 1
        if (csrfFetches === 2) {
          return { status: 500, body: SENTINEL }
        }
      }
      return realisticBackend(request)
    }

    await expect(login(credentials)).resolves.toBeUndefined()
    expect(summary()).toEqual(['GET /api/auth/csrf', 'POST /api/auth/login', 'GET /api/auth/csrf'])
  })
})

describe('logout', () => {
  it('fetches a csrf token, posts with X-XSRF-TOKEN, then fetches a new token', async () => {
    await logout()

    expect(summary()).toEqual(['GET /api/auth/csrf', 'POST /api/auth/logout', 'GET /api/auth/csrf'])
    expect(requests[1]?.headers['x-xsrf-token']).toBe('token-1')
  })

  it('leaves a fresh csrf cookie after the backend cleared it on logout', async () => {
    await logout()

    expect(document.cookie).toContain(`${CSRF_COOKIE}=token-2`)
  })

  it.each(serverFailures)('rejects with the generic error on %s', async (_label, reply) => {
    handler = failing('POST', '/api/auth/logout', reply)

    const error = await caught(logout())

    expect(error).toBeInstanceOf(AuthUnavailableError)
    expectNoServerDetail(error)
  })

  it('resolves when the logout succeeds but the next csrf fetch fails', async () => {
    let csrfFetches = 0
    handler = (request) => {
      if (is(request, 'GET', '/api/auth/csrf')) {
        csrfFetches += 1
        if (csrfFetches === 2) {
          return 'network-error'
        }
      }
      return realisticBackend(request)
    }

    await expect(logout()).resolves.toBeUndefined()
  })
})

describe('me', () => {
  it('returns only the username of the signed-in admin', async () => {
    handler = failing('GET', '/api/auth/me', {
      status: 200,
      body: { username: 'admin', extra: SENTINEL },
    })

    await expect(me()).resolves.toEqual({ username: 'admin' })
    expect(summary()).toEqual(['GET /api/auth/me'])
  })

  it('returns null when signed out (401)', async () => {
    handler = failing('GET', '/api/auth/me', { status: 401, body: { error: 'unauthorized' } })

    await expect(me()).resolves.toBeNull()
  })

  it.each(serverFailures)('rejects with the generic error on %s', async (_label, reply) => {
    handler = failing('GET', '/api/auth/me', reply)

    const error = await caught(me())

    expect(error).toBeInstanceOf(AuthUnavailableError)
    expectNoServerDetail(error)
  })

  it.each([
    ['no username', {}],
    ['a numeric username', { username: 42 }],
    ['an empty username', { username: '' }],
    ['a string body', SENTINEL],
    ['an array body', [{ username: 'admin' }]],
  ])('rejects with the generic error on a 200 with %s', async (_label, body) => {
    handler = failing('GET', '/api/auth/me', { status: 200, body })

    const error = await caught(me())

    expect(error).toBeInstanceOf(AuthUnavailableError)
    expectNoServerDetail(error)
  })
})

describe('browser storage', () => {
  it('never touches localStorage or sessionStorage during the whole flow', async () => {
    const spies = (['getItem', 'setItem', 'removeItem', 'clear', 'key'] as const).map((method) =>
      vi.spyOn(Storage.prototype, method),
    )

    await fetchCsrf()
    await login({ username: 'admin', password: 'password' })
    await me()
    await logout()
    handler = failing('POST', '/api/auth/login', { status: 401, body: { error: 'invalid_credentials' } })
    await caught(login({ username: 'admin', password: 'wrong' }))

    for (const spy of spies) {
      expect(spy).not.toHaveBeenCalled()
    }
  })
})
