import { flushPromises, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { pageOf, settle, SIGNED_IN, SIGNED_OUT } from './adminPages'
import { installFakeXhr, type FakeXhr, type Reply } from './fakeXhr'
import { mountAppAt } from './mountApp'
import { SENTINEL } from './serviceErrors'

// End to end: the real application, router, services and axios against a fake
// XMLHttpRequest. Only the public project list is stubbed.

const ME = 'GET /api/auth/me'
const CSRF = 'GET /api/auth/csrf'
const LIST = 'GET /api/admin/repositories'
const PUT = 'PUT /api/admin/repositories/20/selection'
const DELETE = 'DELETE /api/admin/repositories/20/selection'

const NO_DETAILS = { description: null, language: null, pushedAt: null }
const REPOSITORIES: Reply = {
  status: 200,
  body: [
    { id: 20, name: 'middle', ...NO_DETAILS, selected: false },
    { id: 30, name: 'alpha', ...NO_DETAILS, selected: true },
  ],
}

let fakeXhr: FakeXhr
// The same answer for every read of the list.
let listReply: Reply
// Answers of each other request, in order; a 204 once they are used up.
let replies: Record<string, Reply[]>

beforeEach(() => {
  listReply = REPOSITORIES
  replies = { [ME]: [SIGNED_IN] }
  vi.useFakeTimers()
  fakeXhr = installFakeXhr(() => (request) => {
    const name = `${request.method} ${request.url}`
    return name === LIST ? listReply : (replies[name]?.shift() ?? { status: 204 })
  })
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

/** From the home page, so that back has somewhere to lead. */
async function enterAdmin() {
  const app = await mountAppAt('/', { ProjectList: true })
  await app.router.push('/admin')
  await flushPromises()
  return app
}

async function openAdmin() {
  const app = await enterAdmin()
  await settle()
  return app
}

/**
 * Lets only the request in flight be answered: the one it leads to is sent,
 * and stays pending until the clock moves again.
 */
async function answerOne(): Promise<void> {
  await vi.advanceTimersByTimeAsync(0)
  await flushPromises()
}

/** The boxes with the label the browser ties to them, and their real state. */
function boxesOf(wrapper: VueWrapper): { label: string; box: HTMLInputElement }[] {
  return wrapper
    .findAll<HTMLInputElement>('input[type="checkbox"]')
    .map(({ element }) => ({
      label: Array.from(element.labels ?? [], (label) => label.textContent?.trim()).join(' | '),
      box: element,
    }))
}

function boxOf(wrapper: VueWrapper, name: string): HTMLInputElement {
  const found = boxesOf(wrapper).find(({ label }) => label === name)
  expect(found, `box of ${name}`).toBeDefined()
  return found!.box
}

function alertsOf(wrapper: VueWrapper): string[] {
  return wrapper.findAll('[role="alert"]').map((alert) => alert.text())
}

describe('projects tab of /admin', () => {
  it('asks for the list only after the 200 of the session check', async () => {
    const { wrapper, router } = await enterAdmin()
    expect(calls(), 'before the answer').toEqual([ME])

    await settle()

    expect(
      {
        ...pageOf(wrapper, router),
        calls: calls(),
        boxes: boxesOf(wrapper).map(({ label, box }) => [label, box.checked]),
      },
      'after the answer',
    ).toEqual({
      url: '/admin',
      shows: ['dashboard'],
      calls: [ME, LIST],
      boxes: [
        ['middle', false],
        ['alpha', true],
      ],
    })
  })

  it('does not ask for the list when the session check fails', async () => {
    replies = { [ME]: [{ status: 500 }] }
    const { wrapper, router } = await openAdmin()

    expect({ ...pageOf(wrapper, router), calls: calls() }).toEqual({
      url: '/admin',
      shows: ['retry'],
      calls: [ME],
    })
  })

  it('publishes, then unpublishes a repository', async () => {
    const { wrapper } = await openAdmin()

    boxOf(wrapper, 'middle').click()
    await settle()
    expect(
      { calls: calls(), checked: boxOf(wrapper, 'middle').checked },
      'after the first click',
    ).toEqual({ calls: [ME, LIST, CSRF, PUT], checked: true })

    boxOf(wrapper, 'middle').click()
    await settle()
    expect(
      { calls: calls(), checked: boxOf(wrapper, 'middle').checked },
      'after the second click',
    ).toEqual({ calls: [ME, LIST, CSRF, PUT, CSRF, DELETE], checked: false })
  })

  describe('expired session', () => {
    beforeEach(() => {
      replies = { [ME]: [SIGNED_IN, SIGNED_OUT], [PUT]: [SIGNED_OUT] }
    })

    it('leads to the login page on a 401 of the list, and back leads home', async () => {
      listReply = SIGNED_OUT
      const { wrapper, router } = await openAdmin()
      expect({ ...pageOf(wrapper, router), calls: calls() }, 'before back').toEqual({
        url: '/admin/login',
        shows: ['login form'],
        calls: [ME, LIST, ME],
      })

      router.back()
      await settle()

      expect(pageOf(wrapper, router), 'after back').toEqual({ url: '/', shows: ['home'] })
    })

    it('leads to the login page on a 401 of a change, and back leads home', async () => {
      const { wrapper, router } = await openAdmin()
      boxOf(wrapper, 'middle').click()
      await settle()
      expect({ ...pageOf(wrapper, router), calls: calls() }, 'before back').toEqual({
        url: '/admin/login',
        shows: ['login form'],
        calls: [ME, LIST, CSRF, PUT, ME],
      })

      router.back()
      await settle()

      expect(pageOf(wrapper, router), 'after back').toEqual({ url: '/', shows: ['home'] })
    })

    it('does not move the visitor who left before a 401 of the list', async () => {
      listReply = SIGNED_OUT
      const { wrapper, router } = await enterAdmin()
      await answerOne()
      expect(calls(), 'requests sent before leaving').toEqual([ME, LIST])

      await router.push('/')
      await settle()

      expect({ ...pageOf(wrapper, router), calls: calls() }).toEqual({
        url: '/',
        shows: ['home'],
        calls: [ME, LIST],
      })
    })

    it('does not move the visitor who left before a 401 of a change', async () => {
      const { wrapper, router } = await openAdmin()
      boxOf(wrapper, 'middle').click()
      await flushPromises()
      await answerOne()
      expect(calls(), 'requests sent before leaving').toEqual([ME, LIST, CSRF, PUT])

      await router.push('/')
      await settle()

      expect({ ...pageOf(wrapper, router), calls: calls() }).toEqual({
        url: '/',
        shows: ['home'],
        calls: [ME, LIST, CSRF, PUT],
      })
    })
  })

  describe('structure', () => {
    it('names the navigation and marks the current page', async () => {
      const { wrapper } = await openAdmin()
      const nav = wrapper.get('nav')

      expect({
        name: nav.attributes('aria-label'),
        links: nav
          .findAll('a')
          .map((link) => [link.text(), link.attributes('href'), link.attributes('aria-current')]),
        buttons: nav.findAll('button').length,
      }).toEqual({ name: 'Administration', links: [['Projets', '/admin', 'page']], buttons: 0 })
    })

    it('shows the list in the projects section', async () => {
      const { wrapper } = await openAdmin()
      const section = wrapper.get('section')

      expect({
        headings: section.findAll('h2').map((heading) => heading.text()),
        boxes: section.findAll('input[type="checkbox"]').length,
        buttons: section.findAll('button').map((button) => button.text()),
      }).toEqual({ headings: ['Projets'], boxes: 2, buttons: ['Recharger la liste'] })
    })
  })

  // The first check proves that the server did send the text.
  describe('server text', () => {
    it.each<[string, Reply]>([
      ['a 500', { status: 500, body: { error: SENTINEL, message: SENTINEL } }],
      ['an invalid 200', { status: 200, body: [{ unexpected: SENTINEL }] }],
    ])('shows no server text when the list gets %s', async (_label, reply) => {
      expect(JSON.stringify(reply), 'server answer').toContain(SENTINEL)
      listReply = reply
      const { wrapper } = await openAdmin()

      expect(wrapper.html()).not.toContain('SECRET')
      expect(alertsOf(wrapper)).toEqual(['Impossible de charger les dépôts pour le moment.'])
    })

    it.each<[string, string, Reply, string]>([
      [
        'a 403',
        PUT,
        { status: 403, body: { error: SENTINEL, message: SENTINEL } },
        'Modification refusée, réessayez',
      ],
      [
        'a repository not found',
        PUT,
        { status: 404, body: { error: 'repository_not_found', message: SENTINEL } },
        'Dépôt introuvable sur GitHub, rechargez la liste',
      ],
      [
        'a 503',
        PUT,
        { status: 503, body: { error: 'github_unavailable', message: SENTINEL } },
        'Modification non enregistrée, réessayez',
      ],
      [
        'a 500',
        PUT,
        { status: 500, body: { error: SENTINEL, message: SENTINEL } },
        "Résultat inconnu : la case n'est peut-être pas à jour, réessayez ou rechargez la liste",
      ],
      [
        'a csrf 500',
        CSRF,
        { status: 500, body: { error: SENTINEL, message: SENTINEL } },
        'Modification non enregistrée, réessayez',
      ],
    ])('shows no server text when a change gets %s', async (_label, failing, reply, message) => {
      expect(JSON.stringify(reply), 'server answer').toContain(SENTINEL)
      replies = { [ME]: [SIGNED_IN], [failing]: [reply] }
      const { wrapper } = await openAdmin()

      boxOf(wrapper, 'middle').click()
      await settle()

      expect(wrapper.html()).not.toContain('SECRET')
      expect(alertsOf(wrapper)).toEqual([message])
    })
  })
})
