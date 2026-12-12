import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { App } from 'vue'

import { installFakeXhr, type FakeXhr } from './fakeXhr'

// The home page must not send a request if it is rendered by mistake.
vi.mock('../services/projects', () => ({ getProjects: vi.fn().mockResolvedValue([]) }))

// No request is expected at startup: one sent by mistake stays silent and
// fails the teardown with its method and url, instead of trying the network.
let fakeXhr: FakeXhr

beforeEach(() => {
  fakeXhr = installFakeXhr(() => () => 'silent')
})

// Runs after a failed test too. main.ts exports nothing: the mounted app is
// read from its container, where Vue keeps it. The fake goes last.
// One hook, each check caught: Vitest stops at the first afterEach that
// throws, and an error thrown in a finally would hide the one before it.
afterEach(() => {
  const errors: unknown[] = []
  const root = document.getElementById('app') as (HTMLElement & { __vue_app__?: App }) | null
  try {
    root?.__vue_app__?.unmount()
    expect(root?.childNodes, 'nodes left by the app').toHaveLength(0)
  } catch (error) {
    errors.push(error)
  }
  root?.remove()
  window.history.replaceState(null, '', '/')
  try {
    fakeXhr.uninstall()
  } catch (error) {
    errors.push(error)
  }
  if (errors.length === 1) {
    throw errors[0]
  }
  if (errors.length > 1) {
    throw new AggregateError(errors, 'teardown of main.spec.ts failed twice')
  }
})

describe('main', () => {
  // An unknown path: with a hash history, or without the router, the home page
  // would be rendered instead.
  it('starts on the path of the url, not on a hash', async () => {
    window.history.replaceState(null, '', '/page-inconnue')
    const root = document.createElement('div')
    root.id = 'app'
    document.body.append(root)

    await import('../main')

    await vi.waitFor(() =>
      expect(root.querySelector('h1')?.textContent).toBe('Page introuvable'),
    )
  })
})
