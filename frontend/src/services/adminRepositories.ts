import type { AdminRepository } from '../types/adminRepository'
import { AdminUnavailableError, changeAdmin, readAdmin } from './adminRequests'

/**
 * The repositories as the admin sees them. Components only see the errors
 * exported here, the ones shared by every admin service included.
 */

export {
  AdminUnavailableError,
  RequestForbiddenError,
  SessionExpiredError,
  UnknownOutcomeError,
} from './adminRequests'

/** The repository to select is no longer among those GitHub returns. */
export class RepositoryNotFoundError extends Error {
  constructor() {
    super('The repository was not found')
    this.name = 'RepositoryNotFoundError'
  }
}

// Longer than the backend's own wait for GitHub (GITHUB_LOAD_TIMEOUT_MS, 15 s
// by default), so that its 503 arrives before the browser gives up.
const ADMIN_TIMEOUT_MS = 20_000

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
  const data = await readAdmin({ url: '/repositories', timeoutMs: ADMIN_TIMEOUT_MS })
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

/** The code is only compared with the constants above, never kept. */
function selectionErrorOf(code: unknown): Error | undefined {
  if (code === REPOSITORY_NOT_FOUND) {
    return new RepositoryNotFoundError()
  }
  return NOT_APPLIED_CODES.includes(code) ? new AdminUnavailableError() : undefined
}

async function changeSelection(method: 'put' | 'delete', id: number): Promise<void> {
  if (!isRepositoryId(id)) {
    throw new AdminUnavailableError()
  }
  await changeAdmin({
    method,
    url: `/repositories/${id}/selection`,
    timeoutMs: ADMIN_TIMEOUT_MS,
    errorOf: selectionErrorOf,
  })
}

/** Publishes a repository. Already published, it stays so. */
export async function selectRepository(id: number): Promise<void> {
  await changeSelection('put', id)
}

/** Unpublishes a repository. Not published, it stays so. */
export async function deselectRepository(id: number): Promise<void> {
  await changeSelection('delete', id)
}
