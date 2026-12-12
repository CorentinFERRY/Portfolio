import { expect } from 'vitest'

/** Shared by the tests of the auth and admin repository services. */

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

/**
 * The error keeps nothing of the answer nor of the request: no axios field, no
 * cause, neither SENTINEL nor any of the given secrets (the credentials sent)
 * in its message or its serialized forms, and no property other than the name.
 * The property check comes last, so that a kept text is reported as such.
 */
export function expectNothingKept(error: unknown, ...secrets: string[]): void {
  const typed = error as Error & { cause?: unknown }

  expect(typed).not.toHaveProperty('response')
  expect(typed).not.toHaveProperty('config')
  expect(typed.cause).toBeUndefined()
  for (const secret of [SENTINEL, ...secrets]) {
    expect(typed.message).not.toContain(secret)
    expect(JSON.stringify(typed)).not.toContain(secret)
    expect(String(typed)).not.toContain(secret)
  }
  expect(Object.keys(typed)).toEqual(['name'])
}
