import { DOMWrapper, flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

import AdminRepositoryList from '../components/AdminRepositoryList.vue'
import {
  AdminUnavailableError,
  getAdminRepositories,
  SessionExpiredError,
} from '../services/adminRepositories'
import type { AdminRepository } from '../types/adminRepository'

// The service is mocked here; adminRepositories.spec.ts runs the real one.
vi.mock('../services/adminRepositories', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../services/adminRepositories')>()),
  getAdminRepositories: vi.fn(),
}))

const listMock = vi.mocked(getAdminRepositories)

const LOADING_TEXT = 'Chargement des dépôts…'
const EMPTY_TEXT = 'Aucun dépôt public sur GitHub pour le moment.'
const ERROR_TEXT = 'Impossible de charger les dépôts pour le moment.'

const MIDDLE: AdminRepository = {
  id: 20,
  name: 'middle',
  description: 'The middle one',
  language: 'Java',
  pushedAt: '2026-02-01T10:00:00Z',
  selected: false,
}
const ALPHA: AdminRepository = {
  id: 30,
  name: 'alpha',
  description: null,
  language: null,
  pushedAt: null,
  selected: true,
}
const ZETA: AdminRepository = {
  id: 10,
  name: 'zeta',
  description: 'The last one',
  language: 'Vue',
  pushedAt: '2026-03-01T10:00:00Z',
  selected: false,
}
// Sorted by no field, in either direction: any sort by the component shows.
const REPOSITORIES = [MIDDLE, ALPHA, ZETA]

function deferred<T>(): { promise: Promise<T>; resolve: (value: T) => void } {
  let resolve!: (value: T) => void
  const promise = new Promise<T>((done) => {
    resolve = done
  })
  return { promise, resolve }
}

async function mountList(): Promise<VueWrapper> {
  const wrapper = mount(AdminRepositoryList)
  await flushPromises()
  return wrapper
}

function textsOf(wrapper: VueWrapper, selector: string): string[] {
  return wrapper.findAll(selector).map((element) => element.text())
}

function boxesOf(wrapper: VueWrapper): HTMLInputElement[] {
  return wrapper.findAll<HTMLInputElement>('input[type="checkbox"]').map(({ element }) => element)
}

/** The labels the browser itself ties to the box, whatever the markup. */
function labelOf(box: HTMLInputElement): string {
  return Array.from(box.labels ?? [], (label) => label.textContent?.trim()).join(' | ')
}

function reloadButtonsOf(wrapper: VueWrapper): HTMLButtonElement[] {
  return wrapper
    .findAll<HTMLButtonElement>('button')
    .filter((button) => button.text() === 'Recharger la liste')
    .map(({ element }) => element)
}

function reloadButton(wrapper: VueWrapper): HTMLButtonElement {
  const [button] = reloadButtonsOf(wrapper)
  expect(button, 'reload button').toBeDefined()
  return button!
}

async function reload(wrapper: VueWrapper): Promise<void> {
  reloadButton(wrapper).click()
  await flushPromises()
}

/** Everything read together: two states shown at once are a failure. */
function viewOf(wrapper: VueWrapper) {
  return {
    requests: listMock.mock.calls.length,
    statuses: textsOf(wrapper, '[role="status"]'),
    alerts: textsOf(wrapper, '[role="alert"]'),
    boxes: boxesOf(wrapper).length,
    reloadButtons: reloadButtonsOf(wrapper).length,
  }
}

/** The optional fields in the row of a repository, null when not rendered. */
function detailsOf(wrapper: VueWrapper, name: string) {
  const item = boxesOf(wrapper)
    .find((box) => labelOf(box) === name)
    ?.closest('li')
  expect(item, `row of ${name}`).toBeInstanceOf(HTMLLIElement)
  const row = new DOMWrapper(item!)
  const textOf = (selector: string) => {
    const found = row.find(selector)
    return found.exists() ? found.text() : null
  }
  const date = row.find('time')
  return {
    description: textOf('[data-test="description"]'),
    language: textOf('[data-test="language"]'),
    pushedAt: textOf('[data-test="pushed-at"]'),
    datetime: date.exists() ? date.attributes('datetime') : null,
  }
}

describe('AdminRepositoryList', () => {
  beforeEach(() => {
    listMock.mockReset()
  })

  describe('loading', () => {
    it('announces the loading, and nothing else, before the answer', async () => {
      const pending = deferred<AdminRepository[]>()
      listMock.mockReturnValue(pending.promise)
      const wrapper = await mountList()

      expect(viewOf(wrapper)).toEqual({
        requests: 1,
        statuses: [LOADING_TEXT],
        alerts: [],
        boxes: 0,
        reloadButtons: 1,
      })

      pending.resolve([])
      await flushPromises()
    })

    it('replaces the loading text with the list, after a single request', async () => {
      listMock.mockResolvedValue(REPOSITORIES)
      const wrapper = await mountList()

      expect(viewOf(wrapper)).toEqual({
        requests: 1,
        statuses: [],
        alerts: [],
        boxes: 3,
        reloadButtons: 1,
      })
    })
  })

  describe('repositories', () => {
    it('keeps the order of the backend, each box named by its label', async () => {
      listMock.mockResolvedValue(REPOSITORIES)
      const wrapper = await mountList()

      expect(boxesOf(wrapper).map(labelOf)).toEqual(['middle', 'alpha', 'zeta'])
    })

    it('checks only the boxes of the selected repositories', async () => {
      listMock.mockResolvedValue(REPOSITORIES)
      const wrapper = await mountList()

      expect(boxesOf(wrapper).map((box) => [labelOf(box), box.checked])).toEqual([
        ['middle', false],
        ['alpha', true],
        ['zeta', false],
      ])
    })

    it('shows the description, the language and the date of a repository', async () => {
      listMock.mockResolvedValue(REPOSITORIES)
      const wrapper = await mountList()

      expect(detailsOf(wrapper, 'middle')).toEqual({
        description: 'The middle one',
        language: 'Java',
        pushedAt: '2026-02-01T10:00:00Z',
        datetime: '2026-02-01T10:00:00Z',
      })
    })

    it('leaves out the null fields, without an empty element', async () => {
      listMock.mockResolvedValue(REPOSITORIES)
      const wrapper = await mountList()

      expect(detailsOf(wrapper, 'alpha')).toEqual({
        description: null,
        language: null,
        pushedAt: null,
        datetime: null,
      })
    })

    it('says what a checked box means', async () => {
      listMock.mockResolvedValue(REPOSITORIES)
      const wrapper = await mountList()

      expect(wrapper.text()).toContain('Les dépôts cochés sont publiés sur le site.')
    })

    it('announces an empty list', async () => {
      listMock.mockResolvedValue([])
      const wrapper = await mountList()

      expect(viewOf(wrapper)).toEqual({
        requests: 1,
        statuses: [EMPTY_TEXT],
        alerts: [],
        boxes: 0,
        reloadButtons: 1,
      })
    })

    // The elements first: once a text is parsed as html, the comparison of the
    // texts fails too, and would hide this check.
    it('shows the texts of GitHub as they are, without creating their elements', async () => {
      const trapped = {
        name: '<img src="x" onerror="alert(1)">',
        description: '<script>alert(2)</script>',
        language: '<svg onload="alert(3)"></svg>',
      }
      listMock.mockResolvedValue([{ ...MIDDLE, ...trapped }])
      const wrapper = await mountList()

      expect(
        wrapper.findAll('img, script, svg').map(({ element }) => element.tagName.toLowerCase()),
        'elements created from the texts',
      ).toEqual([])
      expect({
        name: boxesOf(wrapper).map(labelOf),
        description: textsOf(wrapper, '[data-test="description"]'),
        language: textsOf(wrapper, '[data-test="language"]'),
      }).toEqual({
        name: [trapped.name],
        description: [trapped.description],
        language: [trapped.language],
      })
    })
  })

  describe('failure and reload', () => {
    // Only a fragment of each message is searched: it also finds the whole.
    it.each<[string, Error, string]>([
      ['the error of the service', new AdminUnavailableError(), 'unavailable'],
      ['an unexpected error', new Error('SECRET_ERROR_DETAIL'), 'SECRET'],
    ])('shows a fixed message, never the error text, on %s', async (_label, error, fragment) => {
      listMock.mockRejectedValue(error)
      const wrapper = await mountList()

      expect(wrapper.html()).not.toContain(fragment)
      expect(viewOf(wrapper)).toEqual({
        requests: 1,
        statuses: [],
        alerts: [ERROR_TEXT],
        boxes: 0,
        reloadButtons: 1,
      })
    })

    it('shows the list when a reload succeeds after an error', async () => {
      listMock
        .mockRejectedValueOnce(new AdminUnavailableError())
        .mockResolvedValueOnce(REPOSITORIES)
      const wrapper = await mountList()
      expect(textsOf(wrapper, '[role="alert"]'), 'before the reload').toEqual([ERROR_TEXT])

      await reload(wrapper)

      expect(viewOf(wrapper)).toEqual({
        requests: 2,
        statuses: [],
        alerts: [],
        boxes: 3,
        reloadButtons: 1,
      })
    })

    it('shows the error instead of the old list when a reload fails', async () => {
      listMock
        .mockResolvedValueOnce(REPOSITORIES)
        .mockRejectedValueOnce(new AdminUnavailableError())
      const wrapper = await mountList()
      expect(boxesOf(wrapper), 'boxes before the reload').toHaveLength(3)

      await reload(wrapper)

      expect(viewOf(wrapper)).toEqual({
        requests: 2,
        statuses: [],
        alerts: [ERROR_TEXT],
        boxes: 0,
        reloadButtons: 1,
      })
    })

    it('shows only the loading text during a reload, then the new list', async () => {
      const pending = deferred<AdminRepository[]>()
      listMock.mockResolvedValueOnce(REPOSITORIES).mockReturnValueOnce(pending.promise)
      const wrapper = await mountList()
      expect(boxesOf(wrapper), 'boxes before the reload').toHaveLength(3)

      await reload(wrapper)
      expect(viewOf(wrapper), 'during the reload').toEqual({
        requests: 2,
        statuses: [LOADING_TEXT],
        alerts: [],
        boxes: 0,
        reloadButtons: 1,
      })

      pending.resolve([{ ...MIDDLE, name: 'renamed' }])
      await flushPromises()
      expect(boxesOf(wrapper).map(labelOf), 'after the reload').toEqual(['renamed'])
    })

    // aria-disabled, not disabled: a disabled button would lose the focus.
    it('ignores the reload button while the first request is pending', async () => {
      const pending = deferred<AdminRepository[]>()
      listMock.mockReturnValueOnce(pending.promise).mockResolvedValueOnce(REPOSITORIES)
      const wrapper = await mountList()
      const stateOf = (button: HTMLButtonElement) => ({
        requests: listMock.mock.calls.length,
        ariaDisabled: button.getAttribute('aria-disabled') === 'true',
        disabled: button.disabled,
      })

      await reload(wrapper)
      expect(stateOf(reloadButton(wrapper)), 'while pending').toEqual({
        requests: 1,
        ariaDisabled: true,
        disabled: false,
      })

      pending.resolve([])
      await flushPromises()
      await reload(wrapper)
      expect(stateOf(reloadButton(wrapper)), 'once answered').toEqual({
        requests: 2,
        ariaDisabled: false,
        disabled: false,
      })
    })

    it('sends one request when clicked twice before the next render', async () => {
      const pending = deferred<AdminRepository[]>()
      listMock.mockResolvedValueOnce(REPOSITORIES).mockReturnValue(pending.promise)
      const wrapper = await mountList()
      const button = reloadButton(wrapper)

      button.click()
      button.click()

      expect(listMock, 'the first load and one reload').toHaveBeenCalledTimes(2)

      pending.resolve([])
      await flushPromises()
    })

    // The loading text stays: the page is about to be left.
    it('emits sessionExpired, without any error, on a 401 of the list only', async () => {
      listMock
        .mockRejectedValueOnce(new AdminUnavailableError())
        .mockRejectedValueOnce(new SessionExpiredError())
      const wrapper = await mountList()
      const view = () => ({
        ...viewOf(wrapper),
        sessionExpired: wrapper.emitted('sessionExpired')?.length ?? 0,
      })
      expect(view(), 'after another failure').toEqual({
        requests: 1,
        statuses: [],
        alerts: [ERROR_TEXT],
        boxes: 0,
        reloadButtons: 1,
        sessionExpired: 0,
      })

      await reload(wrapper)

      expect(view(), 'after the 401').toEqual({
        requests: 2,
        statuses: [LOADING_TEXT],
        alerts: [],
        boxes: 0,
        reloadButtons: 1,
        sessionExpired: 1,
      })
    })
  })
})
