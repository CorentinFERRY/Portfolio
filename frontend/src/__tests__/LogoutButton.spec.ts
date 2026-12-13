import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import LogoutButton from '../components/LogoutButton.vue'
import { AuthUnavailableError, logout } from '../services/auth'

// The service is mocked here; logout.spec.ts runs the real one.
vi.mock('../services/auth', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../services/auth')>()),
  logout: vi.fn(),
}))

const logoutMock = vi.mocked(logout)

const ERROR_TEXT = 'La déconnexion a échoué, réessayez'
const WITNESS = 'SECRET_ERROR_DETAIL'

function deferred(): { promise: Promise<void>; resolve: () => void } {
  let resolve!: () => void
  const promise = new Promise<void>((done) => {
    resolve = done
  })
  return { promise, resolve }
}

async function click(wrapper: VueWrapper): Promise<void> {
  await wrapper.get('button').trigger('click')
  await flushPromises()
}

describe('LogoutButton', () => {
  beforeEach(() => {
    logoutMock.mockReset()
  })

  it('signs out once, then emits loggedOut without any message', async () => {
    logoutMock.mockResolvedValue()
    const wrapper = mount(LogoutButton)

    await click(wrapper)

    expect({
      calls: logoutMock.mock.calls.length,
      emitted: wrapper.emitted('loggedOut')?.length,
      alerts: wrapper.findAll('[role="alert"]').length,
    }).toEqual({ calls: 1, emitted: 1, alerts: 0 })
  })

  it('disables the button while the logout is pending', async () => {
    const pending = deferred()
    logoutMock.mockReturnValue(pending.promise)
    const wrapper = mount(LogoutButton)

    await click(wrapper)

    expect(wrapper.get('button').attributes()).toHaveProperty('disabled')

    pending.resolve()
    await flushPromises()
  })

  // The button is disabled only once the page is rendered again: until then, a
  // second click still reaches the component.
  it('signs out once when clicked twice before the next render', async () => {
    const pending = deferred()
    logoutMock.mockReturnValue(pending.promise)
    const wrapper = mount(LogoutButton)
    const button = wrapper.get('button').element as HTMLButtonElement

    button.click()
    button.click()

    expect(logoutMock).toHaveBeenCalledTimes(1)

    pending.resolve()
    await flushPromises()
  })

  it('shows a fixed message, never the error text, and can be used again on a failure', async () => {
    logoutMock.mockRejectedValue(new Error(WITNESS))
    const wrapper = mount(LogoutButton)

    await click(wrapper)

    expect(wrapper.html()).not.toContain(WITNESS)
    expect({
      message: wrapper.get('[role="alert"]').text(),
      disabled: 'disabled' in wrapper.get('button').attributes(),
      emitted: wrapper.emitted('loggedOut')?.length ?? 0,
    }).toEqual({ message: ERROR_TEXT, disabled: false, emitted: 0 })
  })

  it('clears the message as soon as a new attempt starts', async () => {
    const pending = deferred()
    logoutMock
      .mockRejectedValueOnce(new AuthUnavailableError())
      .mockReturnValueOnce(pending.promise)
    const wrapper = mount(LogoutButton)
    await click(wrapper)
    expect(wrapper.findAll('[role="alert"]'), 'after the failure').toHaveLength(1)

    await click(wrapper)

    expect(wrapper.findAll('[role="alert"]'), 'during the new attempt').toHaveLength(0)

    pending.resolve()
    await flushPromises()
  })
})
