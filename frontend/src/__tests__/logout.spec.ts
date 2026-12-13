import { flushPromises, type DOMWrapper, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { pageOf, settle, SIGNED_IN, SIGNED_OUT } from './adminPages'
import { installFakeXhr, type FakeXhr, type Reply } from './fakeXhr'
import { mountAppAt } from './mountApp'

// End to end: the real application, auth service and axios against a fake
// XMLHttpRequest.

const ME = 'GET /api/auth/me'
const CSRF = 'GET /api/auth/csrf'
const LOGOUT = 'POST /api/auth/logout'
const ERROR_TEXT = 'La déconnexion a échoué, réessayez'
const WITNESS = 'SECRET_SERVER_DETAIL'

let fakeXhr: FakeXhr
// Answers of each request, in order; a 204 once they are used up.
let replies: Record<string, Reply[]>

beforeEach(() => {
  replies = {}
  vi.useFakeTimers()
  fakeXhr = installFakeXhr(
    () => (request) => replies[`${request.method} ${request.url}`]?.shift() ?? { status: 204 },
  )
})

// Runs after a failed test too. The clock first: uninstall throws when a
// request is still pending.
afterEach(() => {
  vi.useRealTimers()
  fakeXhr.uninstall()
})

function calls(): string[] {
  return fakeXhr.requests.map(({ method, url }) => `${method} ${url}`)
}

function logoutButton(wrapper: VueWrapper): DOMWrapper<Element> {
  const button = wrapper
    .findAll('button')
    .find((candidate) => candidate.text() === 'Se déconnecter')
  expect(button, 'logout button').toBeDefined()
  return button!
}

function isDisabled(wrapper: VueWrapper): boolean {
  return 'disabled' in logoutButton(wrapper).attributes()
}

async function openAdmin() {
  const app = await mountAppAt('/', { ProjectList: true, AdminRepositoryList: true })
  await app.router.push('/admin')
  await settle()
  return app
}

describe('logout from /admin', () => {
  it('leads to the login page once signed out', async () => {
    replies = { [ME]: [SIGNED_IN, SIGNED_OUT] }
    const { wrapper, router } = await openAdmin()

    await logoutButton(wrapper).trigger('click')
    await settle()

    expect({ ...pageOf(wrapper, router), calls: calls() }).toEqual({
      url: '/admin/login',
      shows: ['login form'],
      calls: [ME, CSRF, LOGOUT, CSRF, ME],
    })
  })

  // A network error has no body, so no witness: only its message is checked.
  it.each<[string, string, Reply, string[]]>([
    ['a csrf 500', CSRF, { status: 500, body: { error: WITNESS, message: WITNESS } }, [ME, CSRF]],
    ['a 403', LOGOUT, { status: 403, body: { error: WITNESS, message: WITNESS } }, [ME, CSRF, LOGOUT]],
    ['a 500', LOGOUT, { status: 500, body: { error: WITNESS, message: WITNESS } }, [ME, CSRF, LOGOUT]],
    ['a network error', LOGOUT, 'network-error', [ME, CSRF, LOGOUT]],
  ])('stays on /admin with a fixed message on %s', async (_label, failing, reply, expectedCalls) => {
    replies = { [ME]: [SIGNED_IN], [failing]: [reply] }
    const { wrapper, router } = await openAdmin()

    await logoutButton(wrapper).trigger('click')
    await settle()

    expect({ ...pageOf(wrapper, router), calls: calls() }).toEqual({
      url: '/admin',
      shows: ['dashboard'],
      calls: expectedCalls,
    })
    expect(wrapper.html()).not.toContain(WITNESS)
    expect({
      message: wrapper.get('[role="alert"]').text(),
      disabled: isDisabled(wrapper),
    }).toEqual({ message: ERROR_TEXT, disabled: false })
  })

  it('stays on /admin with the same message when the backend is silent for 10 s', async () => {
    replies = { [ME]: [SIGNED_IN], [LOGOUT]: ['silent'] }
    const { wrapper, router } = await openAdmin()

    await logoutButton(wrapper).trigger('click')
    // The csrf answer comes first, so the logout is sent within these 10 ms.
    await settle()
    expect(calls(), 'requests sent').toEqual([ME, CSRF, LOGOUT])
    await vi.advanceTimersByTimeAsync(9_980)
    expect(isDisabled(wrapper), 'disabled before 10 s').toBe(true)

    await vi.advanceTimersByTimeAsync(20)
    await flushPromises()

    expect(pageOf(wrapper, router)).toEqual({ url: '/admin', shows: ['dashboard'] })
    expect({
      message: wrapper.get('[role="alert"]').text(),
      disabled: isDisabled(wrapper),
    }).toEqual({ message: ERROR_TEXT, disabled: false })
  })

  it('does not leave /admin in the history, so that back leads home', async () => {
    replies = { [ME]: [SIGNED_IN, SIGNED_OUT] }
    const { wrapper, router } = await openAdmin()
    await logoutButton(wrapper).trigger('click')
    await settle()
    expect(pageOf(wrapper, router), 'before back').toEqual({
      url: '/admin/login',
      shows: ['login form'],
    })

    router.back()
    await settle()

    expect(pageOf(wrapper, router), 'after back').toEqual({ url: '/', shows: ['home'] })
  })
})
