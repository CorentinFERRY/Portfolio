import { flushPromises, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import {
  pageOf,
  settle,
  SIGNED_IN,
  SIGNED_OUT,
  startAuthBackend,
  type AuthBackend,
} from './adminPages'
import type { Reply } from './fakeXhr'
import { mountAppAt } from './mountApp'

const ME = 'GET /api/auth/me'
const CSRF = 'GET /api/auth/csrf'
const LOGIN = 'POST /api/auth/login'
const FOREIGN_SITE = 'https://evil.example/'

let backend: AuthBackend

beforeEach(() => {
  backend = startAuthBackend()
})

afterEach(() => {
  vi.restoreAllMocks()
  backend.stop()
})

function openAt(path: string) {
  return mountAppAt(path, { ProjectList: true, AdminRepositoryList: true })
}

function loginUrlWithRedirect(target: string): string {
  return `/admin/login?redirect=${encodeURIComponent(target)}`
}

async function signIn(wrapper: VueWrapper): Promise<void> {
  await wrapper.get('input[name="username"]').setValue('typed-admin-name')
  await wrapper.get('input[name="password"]').setValue('typed-admin-password')
  await wrapper.get('form').trigger('submit')
  await settle()
}

describe('/admin/login', () => {
  it('shows the form on a 401, not before the answer', async () => {
    backend.meReplies.push(SIGNED_OUT)
    const { wrapper, router } = await openAt('/admin/login')
    expect(pageOf(wrapper, router), 'before the answer').toEqual({
      url: '/admin/login',
      shows: ['checking'],
    })

    await settle()

    expect(pageOf(wrapper, router), 'after the answer').toEqual({
      url: '/admin/login',
      shows: ['login form'],
    })
  })

  it('announces the session check as a status', async () => {
    backend.meReplies.push(SIGNED_OUT)
    const { wrapper } = await openAt('/admin/login')

    expect(wrapper.get('[role="status"]').text()).toBe('Vérification de la session…')

    await settle()
  })

  it.each<[string, Reply]>([
    ['a 500', { status: 500 }],
    ['a network error', 'network-error'],
  ])('shows the form on %s', async (_label, reply) => {
    backend.meReplies.push(reply)
    const { wrapper, router } = await openAt('/admin/login')
    await settle()

    expect({ ...pageOf(wrapper, router), calls: backend.calls() }).toEqual({
      url: '/admin/login',
      shows: ['login form'],
      calls: [ME],
    })
  })

  it('shows the form when the backend is silent for 10 s, not before', async () => {
    backend.meReplies.push('silent')
    const { wrapper, router } = await openAt('/admin/login')

    await vi.advanceTimersByTimeAsync(9_999)
    expect(pageOf(wrapper, router), 'after 9 999 ms').toEqual({
      url: '/admin/login',
      shows: ['checking'],
    })

    await vi.advanceTimersByTimeAsync(1)
    await flushPromises()
    expect(pageOf(wrapper, router), 'after 10 000 ms').toEqual({
      url: '/admin/login',
      shows: ['login form'],
    })
  })

  // Counts the form elements created, to catch a form shown only for a moment.
  it('leads to /admin when already signed in, without ever showing the form', async () => {
    const createElement = vi.spyOn(document, 'createElement')
    backend.meReplies.push(SIGNED_IN, SIGNED_IN)
    const { wrapper, router } = await openAt('/admin/login')
    await settle()

    expect({
      ...pageOf(wrapper, router),
      formsCreated: createElement.mock.calls.filter(([tag]) => tag === 'form').length,
    }).toEqual({ url: '/admin', shows: ['dashboard'], formsCreated: 0 })
  })

  it('leads to /admin after a login, where the session is checked again', async () => {
    backend.meReplies.push(SIGNED_OUT, SIGNED_IN)
    const { wrapper, router } = await openAt('/admin/login')
    await settle()

    await signIn(wrapper)

    expect({ ...pageOf(wrapper, router), calls: backend.calls() }).toEqual({
      url: '/admin',
      shows: ['dashboard'],
      calls: [ME, CSRF, LOGIN, CSRF, ME],
    })
  })

  // '/' is a valid page of the application: the parameter is not filtered, it
  // is never read.
  it.each([FOREIGN_SITE, '//evil.example/', '/'])(
    'leads to /admin after a login, whatever the redirect parameter (%s)',
    async (target) => {
      backend.meReplies.push(SIGNED_OUT, SIGNED_IN)
      const { wrapper, router } = await openAt(loginUrlWithRedirect(target))
      await settle()
      expect(router.currentRoute.value.query, 'parameter of the login url').toEqual({
        redirect: target,
      })

      await signIn(wrapper)

      expect(pageOf(wrapper, router)).toEqual({ url: '/admin', shows: ['dashboard'] })
    },
  )

  it('leads to /admin when already signed in, whatever the redirect parameter', async () => {
    backend.meReplies.push(SIGNED_IN, SIGNED_IN)
    const { wrapper, router } = await openAt(loginUrlWithRedirect(FOREIGN_SITE))
    expect(router.currentRoute.value.query, 'parameter of the login url').toEqual({
      redirect: FOREIGN_SITE,
    })

    await settle()

    expect(pageOf(wrapper, router)).toEqual({ url: '/admin', shows: ['dashboard'] })
  })

  it('does not move the visitor who left before a 200', async () => {
    backend.meReplies.push(SIGNED_IN)
    const { wrapper, router } = await openAt('/admin/login')

    await router.push('/')
    await settle()

    expect({ ...pageOf(wrapper, router), calls: backend.calls() }).toEqual({
      url: '/',
      shows: ['home'],
      calls: [ME],
    })
  })

  it('is not left in the history by a login, so that back leads home', async () => {
    backend.meReplies.push(SIGNED_OUT, SIGNED_IN)
    const { wrapper, router } = await openAt('/')
    await router.push('/admin/login')
    await settle()
    await signIn(wrapper)
    expect(pageOf(wrapper, router), 'before back').toEqual({ url: '/admin', shows: ['dashboard'] })

    router.back()
    await settle()

    expect(pageOf(wrapper, router), 'after back').toEqual({ url: '/', shows: ['home'] })
  })
})
