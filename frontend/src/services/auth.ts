import axios from 'axios'

/**
 * Admin authentication against the backend. The only module that talks to
 * the auth endpoints; components only see the typed errors below, which
 * carry neither the server response nor the axios error, so no server text
 * can reach the screen.
 */

export interface Credentials {
  username: string
  password: string
}

export interface AdminIdentity {
  username: string
}

/** The backend refused the credentials (any 401 on login). */
export class InvalidCredentialsError extends Error {
  constructor() {
    super('Invalid credentials')
    this.name = 'InvalidCredentialsError'
  }
}

/**
 * The backend blocks every login for now (429). Retry-After is not kept: it
 * holds the fixed length of the window, not the time left (ADR 0013), so a
 * delay shown from it would be wrong.
 */
export class TooManyAttemptsError extends Error {
  constructor() {
    super('Too many login attempts')
    this.name = 'TooManyAttemptsError'
  }
}

/** Any other failure: CSRF refusal, server error, network error, timeout, bad body. */
export class AuthUnavailableError extends Error {
  constructor() {
    super('Authentication is unavailable')
    this.name = 'AuthUnavailableError'
  }
}

// Without a limit, a silent backend would leave the login button disabled for
// ever. It applies to each request, and a login sends up to three of them.
const AUTH_TIMEOUT_MS = 10_000

/**
 * The backend names its CSRF cookie __Host-XSRF-TOKEN, while axios looks for
 * XSRF-TOKEN by default. The header name is the axios default, kept explicit
 * as the contract with the backend. axios sends it on same-origin requests
 * only. Exported so that every service that changes data shares one contract.
 */
export const CSRF_SETTINGS = {
  xsrfCookieName: '__Host-XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
} as const

const http = axios.create({
  baseURL: '/api/auth',
  timeout: AUTH_TIMEOUT_MS,
  ...CSRF_SETTINGS,
})

function statusOf(error: unknown): number | undefined {
  return axios.isAxiosError(error) ? error.response?.status : undefined
}

/** Asks the backend for a CSRF cookie (204, no body). */
export async function fetchCsrf(): Promise<void> {
  try {
    await http.get('/csrf')
  } catch {
    throw new AuthUnavailableError()
  }
}

// The backend clears the CSRF cookie after a successful login or logout.
// The new token is fetched right away; if that fails, the action itself has
// still succeeded, and the next action fetches a token first anyway.
async function refreshCsrfAfterRotation(): Promise<void> {
  try {
    await fetchCsrf()
  } catch {
    // Deliberately ignored, see above.
  }
}

/**
 * Signs the admin in. A refused login (401 or 429) leaves the CSRF token
 * valid, so no new token is fetched after it.
 */
export async function login(credentials: Credentials): Promise<void> {
  await fetchCsrf()
  try {
    await http.post('/login', {
      username: credentials.username,
      password: credentials.password,
    })
  } catch (error) {
    const status = statusOf(error)
    if (status === 401) {
      throw new InvalidCredentialsError()
    }
    if (status === 429) {
      throw new TooManyAttemptsError()
    }
    throw new AuthUnavailableError()
  }
  await refreshCsrfAfterRotation()
}

/** Signs the admin out; the backend clears the auth cookie. */
export async function logout(): Promise<void> {
  await fetchCsrf()
  try {
    await http.post('/logout')
  } catch {
    throw new AuthUnavailableError()
  }
  await refreshCsrfAfterRotation()
}

function isAdminIdentity(data: unknown): data is AdminIdentity {
  return (
    typeof data === 'object' &&
    data !== null &&
    !Array.isArray(data) &&
    typeof (data as { username?: unknown }).username === 'string' &&
    (data as { username: string }).username.length > 0
  )
}

/** Returns the signed-in admin, or null when signed out (401). */
export async function me(): Promise<AdminIdentity | null> {
  let data: unknown
  try {
    data = (await http.get<unknown>('/me')).data
  } catch (error) {
    if (statusOf(error) === 401) {
      return null
    }
    throw new AuthUnavailableError()
  }
  if (!isAdminIdentity(data)) {
    throw new AuthUnavailableError()
  }
  return { username: data.username }
}
