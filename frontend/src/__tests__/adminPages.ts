import { flushPromises, type VueWrapper } from '@vue/test-utils'
import { vi } from 'vitest'
import type { Router } from 'vue-router'

import { installFakeXhr, type Reply } from './fakeXhr'

/**
 * Shared by the tests of the admin pages, which run the real application, the
 * real auth service and the real axios against a fake XMLHttpRequest.
 */

export const SIGNED_IN: Reply = { status: 200, body: { username: 'admin' } }
export const SIGNED_OUT: Reply = { status: 401, body: { error: 'unauthorized' } }

export interface AuthBackend {
  /** Answers of GET /api/auth/me, in order. A call too many gets a 500. */
  meReplies: Reply[]
  /** Every request sent so far, as "METHOD url". */
  calls: () => string[]
  /** Call it in afterEach, which also runs after a failed test. */
  stop: () => void
}

/**
 * Time is simulated: a request stays pending until the test moves the clock,
 * so the state before the answer can be checked without a race.
 */
export function startAuthBackend(): AuthBackend {
  const meReplies: Reply[] = []
  vi.useFakeTimers()
  const fakeXhr = installFakeXhr(
    () => (request) =>
      request.url === '/api/auth/me' ? (meReplies.shift() ?? { status: 500 }) : { status: 204 },
  )
  return {
    meReplies,
    calls: () => fakeXhr.requests.map(({ method, url }) => `${method} ${url}`),
    stop: () => {
      // The clock first: uninstall throws when a request is still pending.
      vi.useRealTimers()
      fakeXhr.uninstall()
    },
  }
}

/** Lets every answer that is ready arrive, far below the 10 s timeout. */
export async function settle(): Promise<void> {
  await vi.advanceTimersByTimeAsync(10)
  await flushPromises()
}

/**
 * The url and everything recognizable on the page, read together: a page that
 * shows two states at once, or the right state at the wrong url, is a failure.
 */
export function pageOf(wrapper: VueWrapper, router: Router): { url: string; shows: string[] } {
  const headings = wrapper.findAll('h1').map((heading) => heading.text())
  const buttons = wrapper.findAll('button').map((button) => button.text())
  const signs: [string, boolean][] = [
    ['home', headings.includes('Portfolio')],
    ['not found', headings.includes('Page introuvable')],
    ['checking', wrapper.text().includes('Vérification de la session…')],
    ['dashboard', headings.includes('Administration')],
    ['retry', buttons.includes('Réessayer')],
    ['login form', wrapper.find('form').exists()],
  ]
  return {
    url: router.currentRoute.value.fullPath,
    shows: signs.filter(([, present]) => present).map(([name]) => name),
  }
}
