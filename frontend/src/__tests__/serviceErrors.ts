import { expect } from 'vitest'

/** Shared by the tests of the admin repository services. */

/** Put in the server answers, never expected in an error. */
export const SENTINEL = 'SECRET_SERVER_DETAIL'

export async function caught(promise: Promise<unknown>): Promise<unknown> {
  return promise.then(
    () => {
      throw new Error('expected a rejection')
    },
    (error: unknown) => error,
  )
}

export interface Outcome {
  state: 'pending' | 'resolved' | 'rejected'
  error?: unknown
}

/** Awaiting a promise that never settles would only end with the test timeout. */
export function track(promise: Promise<unknown>): Outcome {
  const outcome: Outcome = { state: 'pending' }
  promise.then(
    () => {
      outcome.state = 'resolved'
    },
    (error: unknown) => {
      outcome.state = 'rejected'
      outcome.error = error
    },
  )
  return outcome
}

/** A fixed message, no cause, and no property other than the name. */
export function expectNothingKept(error: unknown): void {
  const typed = error as Error & { cause?: unknown }

  expect(typed.message).not.toContain(SENTINEL)
  expect(typed.cause).toBeUndefined()
  expect(Object.keys(typed)).toEqual(['name'])
}
