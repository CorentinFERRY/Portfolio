import { afterAll, afterEach, expect } from 'vitest'

/**
 * Fails the test during which Vue warned. Vitest prints the console of the
 * failed tests only, so a warning in a green test would go unseen (ADR 0018).
 *
 * console.warn is replaced, not spied on: the specs that call
 * vi.restoreAllMocks() would remove a spy.
 */

const VUE_WARNING = '[Vue warn]'
const originalWarn = console.warn
let warnings: string[] = []

console.warn = (...args: unknown[]): void => {
  const [message] = args
  if (typeof message === 'string' && message.startsWith(VUE_WARNING)) {
    warnings.push(message)
  }
  originalWarn.apply(console, args)
}

// Emptied after reading, not before each test: a warning sent between two
// tests is charged to the next one instead of being dropped.
function takeWarnings(): string[] {
  const taken = warnings
  warnings = []
  return taken
}

// The texts are written in the message itself: chai shortens long values in
// it, and the diff alone may be hidden by the reporter.
function expectNoWarning(taken: string[], when: string): void {
  expect(taken, `Vue warnings ${when}:\n${taken.join('\n')}`).toEqual([])
}

afterEach(() => {
  expectNoWarning(takeWarnings(), 'during the test')
})

// The original is put back so that the wrappers never pile up on a console
// shared by several files.
afterAll(() => {
  try {
    expectNoWarning(takeWarnings(), 'after the last test of the file')
  } finally {
    console.warn = originalWarn
  }
})
