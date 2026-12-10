import { afterEach, describe, expect, it, vi } from 'vitest'
import type { App } from 'vue'

// The home page must not send a request if it is rendered by mistake.
vi.mock('../services/projects', () => ({ getProjects: vi.fn().mockResolvedValue([]) }))

// Runs after a failed test too. main.ts exports nothing: the mounted app is
// read from its container, where Vue keeps it.
afterEach(() => {
  const root = document.getElementById('app') as (HTMLElement & { __vue_app__?: App }) | null
  try {
    root?.__vue_app__?.unmount()
    expect(root?.childNodes, 'nodes left by the app').toHaveLength(0)
  } finally {
    root?.remove()
    window.history.replaceState(null, '', '/')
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
