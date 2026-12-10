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
const ERROR_TEXT = 'Impossible de vérifier la session pour le moment.'
const WITNESS = 'SECRET_SERVER_DETAIL'

let backend: AuthBackend

beforeEach(() => {
  backend = startAuthBackend()
})

afterEach(() => {
  backend.stop()
})

function openAt(path: string) {
  return mountAppAt(path, { ProjectList: true, AdminRepositoryList: true })
}

async function retry(wrapper: VueWrapper): Promise<void> {
  const button = wrapper.findAll('button').find((candidate) => candidate.text() === 'Réessayer')
  expect(button, 'retry button').toBeDefined()
  await button!.trigger('click')
  await settle()
}

describe('/admin', () => {
  it('shows neither the dashboard nor the login form before the answer', async () => {
    backend.meReplies.push(SIGNED_IN)
    const { wrapper, router } = await openAt('/admin')

    expect(pageOf(wrapper, router)).toEqual({ url: '/admin', shows: ['checking'] })

    await settle()
  })

  it('announces the session check as a status', async () => {
    backend.meReplies.push(SIGNED_IN)
    const { wrapper } = await openAt('/admin')

    expect(wrapper.get('[role="status"]').text()).toBe('Vérification de la session…')

    await settle()
  })

  it('opens on a 200, after a single call', async () => {
    backend.meReplies.push(SIGNED_IN)
    const { wrapper, router } = await openAt('/admin')
    await settle()

    expect(pageOf(wrapper, router)).toEqual({ url: '/admin', shows: ['dashboard'] })
    expect(backend.calls()).toEqual([ME])
  })

  it('leads to the login page on a 401, without any parameter', async () => {
    backend.meReplies.push(SIGNED_OUT, SIGNED_OUT)
    const { wrapper, router } = await openAt('/admin')
    await settle()

    expect(pageOf(wrapper, router)).toEqual({ url: '/admin/login', shows: ['login form'] })
  })

  // A network error has no body, so no witness: only its message is checked.
  it.each<[string, Reply]>([
    ['a 403', { status: 403, body: { error: WITNESS, message: WITNESS } }],
    ['a 500', { status: 500, body: { error: WITNESS, message: WITNESS } }],
    ['a 503', { status: 503, body: { error: WITNESS, message: WITNESS } }],
    ['an invalid 200 body', { status: 200, body: { unexpected: WITNESS } }],
    ['a network error', 'network-error'],
  ])('shows a fixed error and a retry button on %s', async (_label, reply) => {
    backend.meReplies.push(reply)
    const { wrapper, router } = await openAt('/admin')
    await settle()

    expect(pageOf(wrapper, router)).toEqual({ url: '/admin', shows: ['retry'] })
    expect(wrapper.html()).not.toContain(WITNESS)
    expect(wrapper.get('[role="alert"]').text()).toBe(ERROR_TEXT)
  })

  it('shows the same error when the backend is silent for 10 s, not before', async () => {
    backend.meReplies.push('silent')
    const { wrapper, router } = await openAt('/admin')

    await vi.advanceTimersByTimeAsync(9_999)
    expect(pageOf(wrapper, router), 'after 9 999 ms').toEqual({
      url: '/admin',
      shows: ['checking'],
    })

    await vi.advanceTimersByTimeAsync(1)
    await flushPromises()
    expect(pageOf(wrapper, router), 'after 10 000 ms').toEqual({ url: '/admin', shows: ['retry'] })
    expect(wrapper.get('[role="alert"]').text()).toBe(ERROR_TEXT)
  })

  it('opens when a retry gets a 200', async () => {
    backend.meReplies.push({ status: 500 }, SIGNED_IN)
    const { wrapper, router } = await openAt('/admin')
    await settle()

    await retry(wrapper)

    expect({ ...pageOf(wrapper, router), calls: backend.calls() }).toEqual({
      url: '/admin',
      shows: ['dashboard'],
      calls: [ME, ME],
    })
  })

  it('leads to the login page when a retry gets a 401', async () => {
    backend.meReplies.push({ status: 500 }, SIGNED_OUT, SIGNED_OUT)
    const { wrapper, router } = await openAt('/admin')
    await settle()

    await retry(wrapper)

    expect(pageOf(wrapper, router)).toEqual({ url: '/admin/login', shows: ['login form'] })
  })

  it('can be retried again when a retry fails', async () => {
    backend.meReplies.push({ status: 500 }, { status: 503 })
    const { wrapper, router } = await openAt('/admin')
    await settle()

    await retry(wrapper)

    expect({ ...pageOf(wrapper, router), calls: backend.calls() }).toEqual({
      url: '/admin',
      shows: ['retry'],
      calls: [ME, ME],
    })
  })

  it('asks again at each entry, whatever the previous answer', async () => {
    backend.meReplies.push(SIGNED_IN, SIGNED_OUT, SIGNED_OUT)
    const { wrapper, router } = await openAt('/admin')
    await settle()
    expect(pageOf(wrapper, router), 'first entry').toEqual({ url: '/admin', shows: ['dashboard'] })

    await router.push('/')
    await settle()
    await router.push('/admin')
    await settle()

    expect(pageOf(wrapper, router), 'second entry').toEqual({
      url: '/admin/login',
      shows: ['login form'],
    })
  })

  it('does not move the visitor who left before a 401', async () => {
    backend.meReplies.push(SIGNED_OUT)
    const { wrapper, router } = await openAt('/admin')

    await router.push('/')
    await settle()

    expect({ ...pageOf(wrapper, router), calls: backend.calls() }).toEqual({
      url: '/',
      shows: ['home'],
      calls: [ME],
    })
  })

  it('is not left in the history by a 401, so that back leads home', async () => {
    backend.meReplies.push(SIGNED_OUT, SIGNED_OUT)
    const { wrapper, router } = await openAt('/')
    await router.push('/admin')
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
