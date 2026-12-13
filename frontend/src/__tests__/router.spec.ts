import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { installFakeXhr, type FakeXhr } from './fakeXhr'
import { mountAppAt } from './mountApp'

let fakeXhr: FakeXhr

beforeEach(() => {
  fakeXhr = installFakeXhr(
    () => (request) =>
      request.url === '/api/projects' ? { status: 200, body: [] } : { status: 401 },
  )
})

afterEach(() => {
  fakeXhr.uninstall()
})

describe('public routes', () => {
  it('shows the projects at / without any auth request', async () => {
    const { wrapper } = await mountAppAt('/')

    await vi.waitFor(() =>
      expect(wrapper.text()).toContain('Aucun projet publié pour le moment.'),
    )

    expect(fakeXhr.requests.map(({ method, url }) => `${method} ${url}`)).toEqual([
      'GET /api/projects',
    ])
  })

  it.each(['/inconnue', '/admin/inconnue'])(
    'shows the not found page at %s without redirecting',
    async (path) => {
      const { wrapper, router } = await mountAppAt(path, { ProjectList: true })

      expect({
        path: router.currentRoute.value.fullPath,
        heading: wrapper.get('h1').text(),
      }).toEqual({ path, heading: 'Page introuvable' })
    },
  )

  it('leads home from the not found page', async () => {
    const { wrapper, router } = await mountAppAt('/inconnue', { ProjectList: true })

    await wrapper.get('a').trigger('click')
    await flushPromises()

    expect({
      path: router.currentRoute.value.fullPath,
      heading: wrapper.find('h1').exists() ? wrapper.get('h1').text() : null,
    }).toEqual({ path: '/', heading: 'Portfolio' })
  })
})
