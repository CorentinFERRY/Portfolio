import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import LoginForm from '../components/LoginForm.vue'
import {
  AuthUnavailableError,
  InvalidCredentialsError,
  login,
  TooManyAttemptsError,
} from '../services/auth'
import { installFakeXhr, type FakeXhr, type RecordedRequest, type Reply } from './fakeXhr'

// The form only knows the typed errors of the service: the service is the only
// module that touches axios. The end-to-end tests below run the real service.
vi.mock('../services/auth', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../services/auth')>()),
  login: vi.fn(),
}))

const loginMock = vi.mocked(login)

const INVALID_CREDENTIALS_TEXT = 'Identifiants incorrects'
const GENERIC_ERROR_TEXT = 'Une erreur est survenue, réessayez'
const TOO_MANY_ATTEMPTS_TEXT = 'Trop de tentatives de connexion, réessayez plus tard'
const SENTINEL = 'SECRET_SERVER_DETAIL'
const USERNAME = 'typed-admin-name'
const PASSWORD = 'typed-admin-password'

function deferred(): { promise: Promise<void>; resolve: () => void } {
  let resolve!: () => void
  const promise = new Promise<void>((done) => {
    resolve = done
  })
  return { promise, resolve }
}

async function fillAndSubmit(wrapper: VueWrapper): Promise<void> {
  await wrapper.get('input[name="username"]').setValue(USERNAME)
  await wrapper.get('input[name="password"]').setValue(PASSWORD)
  await wrapper.get('form').trigger('submit')
  await flushPromises()
}

function alertText(wrapper: VueWrapper): string {
  return wrapper.get('[role="alert"]').text()
}

describe('LoginForm', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    // clearAllMocks keeps the mockResolvedValueOnce queue: a test that fails
    // before consuming its answers would otherwise hand them to the next one.
    loginMock.mockReset()
  })

  it('has no action attribute, so form-action none blocks nothing', () => {
    const wrapper = mount(LoginForm)

    expect(wrapper.get('form').attributes()).not.toHaveProperty('action')
  })

  it('prevents the native submission', () => {
    loginMock.mockResolvedValue()
    const wrapper = mount(LoginForm)
    const event = new Event('submit', { cancelable: true })

    wrapper.get('form').element.dispatchEvent(event)

    expect(event.defaultPrevented).toBe(true)
  })

  it('declares the username field for password managers', () => {
    const wrapper = mount(LoginForm)
    const username = wrapper.get('input[name="username"]')

    expect(username.attributes('type')).toBe('text')
    expect(username.attributes('autocomplete')).toBe('username')
  })

  it('masks the password and declares it as the current password', () => {
    const wrapper = mount(LoginForm)
    const password = wrapper.get('input[name="password"]')

    expect(password.attributes('type')).toBe('password')
    expect(password.attributes('autocomplete')).toBe('current-password')
  })

  it('calls login once with the typed credentials', async () => {
    loginMock.mockResolvedValue()
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)

    expect(loginMock).toHaveBeenCalledTimes(1)
    expect(loginMock).toHaveBeenCalledWith({ username: USERNAME, password: PASSWORD })
  })

  it('disables the button while the request is pending and enables it after', async () => {
    const pending = deferred()
    loginMock.mockReturnValue(pending.promise)
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)

    expect(wrapper.get('button[type="submit"]').attributes()).toHaveProperty('disabled')

    pending.resolve()
    await flushPromises()

    expect(wrapper.get('button[type="submit"]').attributes()).not.toHaveProperty('disabled')
  })

  it('does not call login a second time when submitted again while pending', async () => {
    const pending = deferred()
    loginMock.mockReturnValue(pending.promise)
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(loginMock).toHaveBeenCalledTimes(1)
  })

  it('emits authenticated and shows no message on success', async () => {
    loginMock.mockResolvedValue()
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)

    expect(wrapper.emitted('authenticated')).toHaveLength(1)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('shows the single generic message on InvalidCredentialsError', async () => {
    loginMock.mockRejectedValue(new InvalidCredentialsError())
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)

    expect(alertText(wrapper)).toBe(INVALID_CREDENTIALS_TEXT)
    expect(wrapper.emitted('authenticated')).toBeUndefined()
  })

  it('never names the username or the password in the message', async () => {
    loginMock.mockRejectedValue(new InvalidCredentialsError())
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)

    const text = alertText(wrapper).toLowerCase()
    for (const forbidden of ['nom', 'utilisateur', 'mot de passe', USERNAME, PASSWORD]) {
      expect(text, `message must not contain ${forbidden}`).not.toContain(forbidden)
    }
  })

  it('shows the distinct generic message on AuthUnavailableError', async () => {
    loginMock.mockRejectedValue(new AuthUnavailableError())
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)

    expect(alertText(wrapper)).toBe(GENERIC_ERROR_TEXT)
  })

  it('shows the dedicated message on TooManyAttemptsError', async () => {
    loginMock.mockRejectedValue(new TooManyAttemptsError())
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)

    expect(alertText(wrapper)).toBe(TOO_MANY_ATTEMPTS_TEXT)
    expect(wrapper.emitted('authenticated')).toBeUndefined()
  })

  it('shows the distinct generic message, never the error text, on an unexpected error', async () => {
    loginMock.mockRejectedValue(new Error(SENTINEL))
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)

    expect(alertText(wrapper)).toBe(GENERIC_ERROR_TEXT)
    expect(wrapper.html()).not.toContain(SENTINEL)
  })

  it.each([
    ['InvalidCredentialsError', () => new InvalidCredentialsError()],
    ['AuthUnavailableError', () => new AuthUnavailableError()],
    ['TooManyAttemptsError', () => new TooManyAttemptsError()],
  ])('enables the button again after %s', async (_label, error) => {
    loginMock.mockRejectedValue(error())
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)

    expect(wrapper.find('[role="alert"]').exists()).toBe(true)
    expect(wrapper.get('button[type="submit"]').attributes()).not.toHaveProperty('disabled')
  })

  it('shows the message in a role alert element only after an error', async () => {
    loginMock.mockRejectedValueOnce(new InvalidCredentialsError()).mockResolvedValueOnce()
    const wrapper = mount(LoginForm)

    expect(wrapper.find('[role="alert"]').exists()).toBe(false)

    await fillAndSubmit(wrapper)

    expect(wrapper.findAll('[role="alert"]')).toHaveLength(1)
    expect(wrapper.get('[role="alert"]').text()).toBe(INVALID_CREDENTIALS_TEXT)

    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it.each(['username', 'password'])('links a label to the %s field by for and id', (name) => {
    const wrapper = mount(LoginForm)
    const id = wrapper.get(`input[name="${name}"]`).attributes('id')

    expect(id, `${name} id`).toBeTruthy()
    expect(wrapper.findAll(`label[for="${id}"]`), `${name} label`).toHaveLength(1)
  })

  it('clears the previous message when a new attempt succeeds', async () => {
    loginMock.mockRejectedValueOnce(new InvalidCredentialsError()).mockResolvedValueOnce()
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })
})

// End to end: the form, the real service and the real axios against a fake
// XMLHttpRequest. The server text must never reach the rendered page.
describe('LoginForm with the real auth service', () => {
  let fakeXhr: FakeXhr
  let loginReplies: Reply[]

  function backend(request: RecordedRequest): Reply {
    return request.method === 'POST' && request.url === '/api/auth/login'
      ? (loginReplies.shift() ?? { status: 500 })
      : { status: 204 }
  }

  beforeEach(async () => {
    const actual = await vi.importActual<typeof import('../services/auth')>('../services/auth')
    loginMock.mockReset()
    loginMock.mockImplementation(actual.login)
    fakeXhr = installFakeXhr(() => backend)
  })

  afterEach(() => {
    vi.useRealTimers()
    fakeXhr.uninstall()
  })

  it('never renders the server text of a 401 or a 500', async () => {
    loginReplies = [
      { status: 401, body: { error: SENTINEL, message: SENTINEL } },
      { status: 500, body: { error: SENTINEL, message: SENTINEL } },
    ]
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)
    await vi.waitFor(() => expect(wrapper.find('[role="alert"]').exists()).toBe(true))

    expect(alertText(wrapper)).toBe(INVALID_CREDENTIALS_TEXT)
    expect(wrapper.html()).not.toContain(SENTINEL)

    await wrapper.get('form').trigger('submit')
    await vi.waitFor(() => expect(alertText(wrapper)).toBe(GENERIC_ERROR_TEXT))

    expect(wrapper.html()).not.toContain(SENTINEL)
    expect(loginReplies).toHaveLength(0)
  })

  it('shows the blocked message, never the server text, on a 429', async () => {
    loginReplies = [{ status: 429, body: { error: SENTINEL, message: SENTINEL } }]
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)
    await vi.waitFor(() => expect(wrapper.find('[role="alert"]').exists()).toBe(true))

    expect(alertText(wrapper)).toBe(TOO_MANY_ATTEMPTS_TEXT)
    expect(wrapper.html()).not.toContain(SENTINEL)
  })

  it('enables the button again when the backend never answers', async () => {
    vi.useFakeTimers()
    loginReplies = ['silent']
    const wrapper = mount(LoginForm)

    await fillAndSubmit(wrapper)
    await vi.advanceTimersByTimeAsync(10)
    expect(loginReplies, 'the login request was sent').toHaveLength(0)
    expect(wrapper.get('button[type="submit"]').attributes()).toHaveProperty('disabled')

    await vi.advanceTimersByTimeAsync(10_000)
    expect(
      wrapper.get('button[type="submit"]').attributes(),
      'button once the login has timed out',
    ).not.toHaveProperty('disabled')
    expect(alertText(wrapper)).toBe(GENERIC_ERROR_TEXT)
  })
})
