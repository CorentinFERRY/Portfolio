import axios from 'axios'

import type { AdminRepository } from '../types/adminRepository'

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

/** Any other failure: server or GitHub error, network error, timeout, bad body. */
export class AdminUnavailableError extends Error {
  constructor() {
    super('The admin repositories are unavailable')
    this.name = 'AdminUnavailableError'
  }
}

// Longer than the backend's own wait for GitHub (GITHUB_LOAD_TIMEOUT_MS, 15 s
// by default), so that its 503 arrives before the browser gives up.
const ADMIN_TIMEOUT_MS = 20_000

const http = axios.create({
  baseURL: '/api/admin',
  timeout: ADMIN_TIMEOUT_MS,
})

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
