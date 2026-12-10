import axios from 'axios'

import type { AdminRepository } from '../types/adminRepository'
import { CSRF_SETTINGS, fetchCsrf } from './auth'

/**
 * The repositories as the admin sees them. Components only see the typed
 * errors below, which carry neither the server response nor the axios error,
 * so no server text can reach the screen.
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

/** The repository to select is no longer among those GitHub returns. */
export class RepositoryNotFoundError extends Error {
  constructor() {
    super('The repository was not found')
    this.name = 'RepositoryNotFoundError'
  }
}

/**
 * The list could not be loaded, whatever the reason, or a change was
 * certainly not applied: it was never sent, or the backend said why.
 */
export class AdminUnavailableError extends Error {
  constructor() {
    super('The admin repositories are unavailable')
    this.name = 'AdminUnavailableError'
  }
}

/**
 * A change was sent, but nothing tells whether it was applied: network error,
 * timeout, or an answer the backend does not give by itself. Only the list
 * can tell.
 */
export class UnknownOutcomeError extends Error {
  constructor() {
    super('The outcome of the change is unknown')
    this.name = 'UnknownOutcomeError'
  }
}

// Longer than the backend's own wait for GitHub (GITHUB_LOAD_TIMEOUT_MS, 15 s
// by default), so that its 503 arrives before the browser gives up.
const ADMIN_TIMEOUT_MS = 20_000

const http = axios.create({
  baseURL: '/api/admin',
  timeout: ADMIN_TIMEOUT_MS,
  ...CSRF_SETTINGS,
})

// The codes the backend gives when it refuses a change before writing it.
const REPOSITORY_NOT_FOUND = 'repository_not_found'
const NOT_APPLIED_CODES: readonly unknown[] = [
  'invalid_request',
  'github_error',
  'github_unavailable',
]

// The backend id is a 64-bit integer: above the safe integers, JSON.parse
// rounds it, and it could then name another repository.
function isRepositoryId(value: unknown): value is number {
  return Number.isSafeInteger(value) && (value as number) > 0
}

function isNullableString(value: unknown): value is string | null {
  return value === null || typeof value === 'string'
}

function isAdminRepository(value: unknown): value is AdminRepository {
  if (typeof value !== 'object' || value === null) {
    return false
  }
  const candidate = value as Record<keyof AdminRepository, unknown>
  return (
    isRepositoryId(candidate.id) &&
    typeof candidate.name === 'string' &&
    isNullableString(candidate.description) &&
    isNullableString(candidate.language) &&
    isNullableString(candidate.pushedAt) &&
    typeof candidate.selected === 'boolean'
  )
}

/**
 * Returns every repository with its selection, in the order of the backend.
 * One invalid entry rejects the whole list: a partial list would hide a
 * repository without saying so.
 */
export async function getAdminRepositories(): Promise<AdminRepository[]> {
  let data: unknown
  try {
    data = (await http.get<unknown>('/repositories')).data
  } catch (error) {
    if (axios.isAxiosError(error) && error.response?.status === 401) {
      throw new SessionExpiredError()
    }
    throw new AdminUnavailableError()
  }
  if (!Array.isArray(data) || !data.every(isAdminRepository)) {
    throw new AdminUnavailableError()
  }
  return data.map(({ id, name, description, language, pushedAt, selected }) => ({
    id,
    name,
    description,
    language,
    pushedAt,
    selected,
  }))
}

/** The code of an error answer, only ever compared with the constants above. */
function codeOf(data: unknown): unknown {
  return typeof data === 'object' && data !== null ? (data as { error?: unknown }).error : undefined
}

// The code rather than the status, except for 401 and 403: a proxy can answer
// 404, 502 or 503 too, and then nothing tells whether the change was applied.
function changeErrorOf(error: unknown): Error {
  const response = axios.isAxiosError(error) ? error.response : undefined
  if (response?.status === 401) {
    return new SessionExpiredError()
  }
  if (response?.status === 403) {
    return new RequestForbiddenError()
  }
  const code = codeOf(response?.data)
  if (code === REPOSITORY_NOT_FOUND) {
    return new RepositoryNotFoundError()
  }
  if (NOT_APPLIED_CODES.includes(code)) {
    return new AdminUnavailableError()
  }
  return new UnknownOutcomeError()
}

let pendingCsrf: Promise<void> | undefined

// Without a CSRF cookie, two fetches at once would get two tokens, and the
// second could replace the cookie while a change leaves with the first one in
// its header: a 403. Forgotten once settled, success or failure, so that a
// later change asks again.
function fetchSharedCsrf(): Promise<void> {
  pendingCsrf ??= fetchCsrf().finally(() => {
    pendingCsrf = undefined
  })
  return pendingCsrf
}

/**
 * The CSRF token is fetched first, as for a login: without it, an expired
 * session would answer 403 instead of 401. Nothing is sent again after a
 * failure, the admin decides.
 */
async function changeSelection(method: 'put' | 'delete', id: number): Promise<void> {
  if (!isRepositoryId(id)) {
    throw new AdminUnavailableError()
  }
  try {
    await fetchSharedCsrf()
  } catch {
    throw new AdminUnavailableError()
  }
  try {
    await http.request({
      method,
      url: `/repositories/${id}/selection`,
      // The only success of the backend: a 200 would come from something else.
      validateStatus: (status) => status === 204,
    })
  } catch (error) {
    throw changeErrorOf(error)
  }
}

/** Publishes a repository. Already published, it stays so. */
export async function selectRepository(id: number): Promise<void> {
  await changeSelection('put', id)
}

/** Unpublishes a repository. Not published, it stays so. */
export async function deselectRepository(id: number): Promise<void> {
  await changeSelection('delete', id)
}
