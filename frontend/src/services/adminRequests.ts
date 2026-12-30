import axios, { type AxiosResponse } from 'axios'

import { CSRF_SETTINGS, fetchCsrf } from './auth'

/**
 * The only way to the admin routes, shared by the admin services. They only
 * see the typed errors below, or their own, which carry neither the server
 * response nor the axios error, so no server text can reach the screen.
 */

/** The session is missing or expired (401): the admin must sign in again. */
export class SessionExpiredError extends Error {
  constructor() {
    super('The admin session has expired')
    this.name = 'SessionExpiredError'
  }
}

/** A change was refused with a 403: the CSRF token, or the origin, was not accepted. */
export class RequestForbiddenError extends Error {
  constructor() {
    super('The change was forbidden')
    this.name = 'RequestForbiddenError'
  }
}

/**
 * A read failed, whatever the reason, or a change was certainly not applied:
 * it was never sent, or the backend said why.
 */
export class AdminUnavailableError extends Error {
  constructor() {
    super('The admin service is unavailable')
    this.name = 'AdminUnavailableError'
  }
}

/**
 * A change was sent, but nothing tells whether it was applied: network error,
 * timeout, or an answer the backend does not give by itself. Only a new read
 * can tell.
 */
export class UnknownOutcomeError extends Error {
  constructor() {
    super('The outcome of the change is unknown')
    this.name = 'UnknownOutcomeError'
  }
}

export interface AdminRead {
  url: string
  /** Counted from the sending of the request, not from its entry in the queue. */
  timeoutMs: number
}

export interface AdminChange extends AdminRead {
  method: 'put' | 'delete'
  /** The error of a code that the service knows, undefined for any other code. */
  errorOf: (code: unknown) => Error | undefined
}

const http = axios.create({ baseURL: '/api/admin', ...CSRF_SETTINGS })

let lastOperation: Promise<unknown> = Promise.resolve()

// One operation at a time: the answer to any authenticated request clears the
// CSRF cookie (ADR 0021), so a change sent while another request is in flight
// could lose its token and get a 403. A failure lets the next one start.
function enqueue<T>(operation: () => Promise<T>): Promise<T> {
  const result = lastOperation.then(operation)
  lastOperation = result.catch(() => undefined)
  return result
}

function responseOf(error: unknown): AxiosResponse<unknown> | undefined {
  return axios.isAxiosError<unknown>(error) ? error.response : undefined
}

function codeOf(data: unknown): unknown {
  return typeof data === 'object' && data !== null ? (data as { error?: unknown }).error : undefined
}

/** Returns the body of the answer, which the service has to validate. */
export function readAdmin({ url, timeoutMs }: AdminRead): Promise<unknown> {
  return enqueue(async () => {
    try {
      return (await http.get<unknown>(url, { timeout: timeoutMs })).data
    } catch (error) {
      throw responseOf(error)?.status === 401
        ? new SessionExpiredError()
        : new AdminUnavailableError()
    }
  })
}

// The code rather than the status, except for 401 and 403: a proxy can answer
// 404, 502 or 503 too, and then nothing tells whether the change was applied.
function changeErrorOf(error: unknown, errorOf: AdminChange['errorOf']): Error {
  const response = responseOf(error)
  if (response?.status === 401) {
    return new SessionExpiredError()
  }
  if (response?.status === 403) {
    return new RequestForbiddenError()
  }
  return errorOf(codeOf(response?.data)) ?? new UnknownOutcomeError()
}

/**
 * The CSRF token is fetched first, as for a login: without it, an expired
 * session would answer 403 instead of 401. Nothing is sent again after a
 * failure, the admin decides.
 */
export function changeAdmin({ method, url, timeoutMs, errorOf }: AdminChange): Promise<void> {
  return enqueue(async () => {
    try {
      await fetchCsrf()
    } catch {
      throw new AdminUnavailableError()
    }
    try {
      await http.request({
        method,
        url,
        timeout: timeoutMs,
        // The only success of the backend: a 200 would come from something else.
        validateStatus: (status) => status === 204,
      })
    } catch (error) {
      throw changeErrorOf(error, errorOf)
    }
  })
}
