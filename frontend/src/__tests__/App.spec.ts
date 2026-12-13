import { afterEach, beforeEach, describe, expect, it } from 'vitest'

import { installFakeXhr, type FakeXhr } from './fakeXhr'
import { mountAppAt } from './mountApp'

// No request is expected here: one sent by mistake stays silent and fails the
// teardown with its method and url, instead of trying the network.
let fakeXhr: FakeXhr

beforeEach(() => {
  fakeXhr = installFakeXhr(() => () => 'silent')
})

afterEach(() => {
  fakeXhr.uninstall()
})

// ProjectList is stubbed so mounting App never triggers a projects request.
async function mountApp() {
  const { wrapper } = await mountAppAt('/', { ProjectList: true })
  return wrapper
}

describe('App', () => {
  it('renders the portfolio heading', async () => {
    const wrapper = await mountApp()

    expect(wrapper.get('h1').text()).toBe('Portfolio')
  })

  it('mounts the project list', async () => {
    const wrapper = await mountApp()

    expect(wrapper.findComponent({ name: 'ProjectList' }).exists()).toBe(true)
    expect(wrapper.html()).toContain('<project-list-stub')
  })
})
