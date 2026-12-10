import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { getProjects, ProjectsUnavailableError } from '../services/projects'
import { installFakeXhr, type FakeXhr } from './fakeXhr'

// Apart from projects.spec.ts, which mocks axios for its whole file: only the
// real axios applies the timeout to the request.

let fakeXhr: FakeXhr

beforeEach(() => {
  vi.useFakeTimers()
  fakeXhr = installFakeXhr(() => () => 'silent')
})

afterEach(() => {
  vi.useRealTimers()
  fakeXhr.uninstall()
})

describe('getProjects timeout', () => {
  // The backend waits for GitHub up to 15 s by default before its 503: a
  // shorter limit here would hide that answer.
  it('gives up on a silent backend at 20 s, not before', async () => {
    let state = 'pending'
    let error: unknown
    getProjects().then(
      () => {
        state = 'resolved'
      },
      (caught: unknown) => {
        state = 'rejected'
        error = caught
      },
    )
    await vi.advanceTimersByTimeAsync(0)
    expect(fakeXhr.requests.map(({ method, url }) => `${method} ${url}`)).toEqual([
      'GET /api/projects',
    ])

    await vi.advanceTimersByTimeAsync(19_999)
    expect(state, 'after 19 999 ms').toBe('pending')

    await vi.advanceTimersByTimeAsync(1)
    expect(state, 'after 20 000 ms').toBe('rejected')
    expect(error).toBeInstanceOf(ProjectsUnavailableError)
  })
})
