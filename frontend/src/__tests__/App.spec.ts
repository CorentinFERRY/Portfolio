import { describe, expect, it } from 'vitest'

import { mountAppAt } from './mountApp'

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
