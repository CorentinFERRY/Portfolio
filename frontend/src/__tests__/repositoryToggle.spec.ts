import { enableAutoUnmount, flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import AdminRepositoryList from '../components/AdminRepositoryList.vue'
import {
  AdminUnavailableError,
  deselectRepository,
  getAdminRepositories,
  RepositoryNotFoundError,
  RequestForbiddenError,
  selectRepository,
  SessionExpiredError,
  UnknownOutcomeError,
} from '../services/adminRepositories'
import type { AdminRepository } from '../types/adminRepository'

// The service is mocked, so that each answer arrives when the test decides;
// repositorySelection.spec.ts runs the real one.
vi.mock('../services/adminRepositories', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../services/adminRepositories')>()),
  getAdminRepositories: vi.fn(),
  selectRepository: vi.fn(),
  deselectRepository: vi.fn(),
}))

const listMock = vi.mocked(getAdminRepositories)
const selectMock = vi.mocked(selectRepository)
const deselectMock = vi.mocked(deselectRepository)

const PENDING_TEXT = 'Enregistrement…'
const FORBIDDEN_TEXT = 'Modification refusée, réessayez'
const NOT_FOUND_TEXT = 'Dépôt introuvable sur GitHub, rechargez la liste'
const NOT_SAVED_TEXT = 'Modification non enregistrée, réessayez'
const UNKNOWN_TEXT =
  "Résultat inconnu : la case n'est peut-être pas à jour, réessayez ou rechargez la liste"

function repository(id: number, name: string, selected: boolean): AdminRepository {
  return { id, name, description: null, language: null, pushedAt: null, selected }
}

function deferred(): { promise: Promise<void>; resolve: () => void } {
  let resolve!: () => void
  const promise = new Promise<void>((done) => {
    resolve = done
  })
  return { promise, resolve }
}

async function answer(pending: { resolve: () => void }): Promise<void> {
  pending.resolve()
  await flushPromises()
}

async function mountList(attachTo?: HTMLElement): Promise<VueWrapper> {
  const wrapper = mount(AdminRepositoryList, { attachTo })
  await flushPromises()
  return wrapper
}

/** The rows as the DOM holds them: the box is read, never a prop. */
function rowsOf(wrapper: VueWrapper) {
  return wrapper.findAll('li').map((row) => {
    const box = row.get<HTMLInputElement>('input[type="checkbox"]').element
    return {
      name: row.get('label').text(),
      checked: box.checked,
      busy: box.getAttribute('aria-disabled') === 'true',
      statuses: row.findAll('[role="status"]').map((status) => status.text()),
    }
  })
}

function boxOf(wrapper: VueWrapper, name: string): HTMLInputElement {
  const row = wrapper.findAll('li').find((candidate) => candidate.get('label').text() === name)
  expect(row, `row of ${name}`).toBeDefined()
  return row!.get<HTMLInputElement>('input[type="checkbox"]').element
}

// A real click: the DOM moves the box by itself, before any listener runs.
async function click(wrapper: VueWrapper, name: string): Promise<void> {
  boxOf(wrapper, name).click()
  await flushPromises()
}

function changes() {
  return { select: selectMock.mock.calls, deselect: deselectMock.mock.calls }
}

/** The error messages of each row, in the order of the rows. */
function alertsOf(wrapper: VueWrapper): string[][] {
  return wrapper
    .findAll('li')
    .map((row) => row.findAll('[role="alert"]').map((alert) => alert.text()))
}

function sessionExpiredCount(wrapper: VueWrapper): number {
  return wrapper.emitted('sessionExpired')?.length ?? 0
}

function reloadButton(wrapper: VueWrapper): HTMLButtonElement {
  const button = wrapper
    .findAll<HTMLButtonElement>('button')
    .find((candidate) => candidate.text() === 'Recharger la liste')
  expect(button, 'reload button').toBeDefined()
  return button!.element
}

async function reload(wrapper: VueWrapper): Promise<void> {
  reloadButton(wrapper).click()
  await flushPromises()
}

/** The text aria-describedby leads to, null without the attribute. */
function descriptionOf(wrapper: VueWrapper, name: string): string | null {
  const id = boxOf(wrapper, name).getAttribute('aria-describedby')
  return id === null ? null : wrapper.get(`[id="${id}"]`).text()
}

enableAutoUnmount(afterEach)

describe('repository toggle', () => {
  // New objects for each load, so that no change goes from one test to the next.
  beforeEach(() => {
    listMock.mockReset().mockImplementation(async () => [
      repository(20, 'middle', false),
      repository(30, 'alpha', true),
      repository(10, 'zeta', false),
    ])
    selectMock.mockReset().mockResolvedValue()
    deselectMock.mockReset().mockResolvedValue()
  })

  describe('change', () => {
    it('selects an unchecked repository, by its id', async () => {
      const wrapper = await mountList()

      await click(wrapper, 'middle')

      expect(changes()).toEqual({ select: [[20]], deselect: [] })
    })

    it('deselects a checked repository, by its id', async () => {
      const wrapper = await mountList()

      await click(wrapper, 'alpha')

      expect(changes()).toEqual({ select: [], deselect: [[30]] })
    })

    it('moves the box of an unchecked repository only after the answer', async () => {
      const pending = deferred()
      selectMock.mockReturnValue(pending.promise)
      const wrapper = await mountList()

      await click(wrapper, 'middle')
      expect(boxOf(wrapper, 'middle').checked, 'before the answer').toBe(false)

      await answer(pending)
      expect(boxOf(wrapper, 'middle').checked, 'after the answer').toBe(true)
    })

    it('moves the box of a checked repository only after the answer', async () => {
      const pending = deferred()
      deselectMock.mockReturnValue(pending.promise)
      const wrapper = await mountList()

      await click(wrapper, 'alpha')
      expect(boxOf(wrapper, 'alpha').checked, 'before the answer').toBe(true)

      await answer(pending)
      expect(boxOf(wrapper, 'alpha').checked, 'after the answer').toBe(false)
    })

    it('makes the opposite change on the next click', async () => {
      const wrapper = await mountList()

      await click(wrapper, 'middle')
      await click(wrapper, 'middle')

      expect({ ...changes(), checked: boxOf(wrapper, 'middle').checked }).toEqual({
        select: [[20]],
        deselect: [[20]],
        checked: false,
      })
    })

    it('changes its own row without reading the list again', async () => {
      const wrapper = await mountList()

      await click(wrapper, 'middle')

      expect({
        listRequests: listMock.mock.calls.length,
        changes: selectMock.mock.calls.length + deselectMock.mock.calls.length,
        checked: rowsOf(wrapper).map((row) => row.checked),
      }).toEqual({ listRequests: 1, changes: 1, checked: [true, true, false] })
    })
  })

  describe('pending change', () => {
    it('announces the change in its row, only while it is pending', async () => {
      const pending = deferred()
      selectMock.mockReturnValue(pending.promise)
      const wrapper = await mountList()
      const statuses = () => rowsOf(wrapper).map((row) => row.statuses)

      await click(wrapper, 'middle')
      expect(statuses(), 'during the change').toEqual([[PENDING_TEXT], [], []])

      await answer(pending)
      expect(statuses(), 'after the change').toEqual([[], [], []])
    })

    // A disabled box would lose the focus. jsdom keeps it, so the focus test
    // below cannot see that.
    it('marks the box aria-disabled, never disabled, while it is pending', async () => {
      const pending = deferred()
      selectMock.mockReturnValue(pending.promise)
      const wrapper = await mountList()
      const stateOfBox = () => {
        const box = boxOf(wrapper, 'middle')
        return {
          ariaDisabled: box.getAttribute('aria-disabled') === 'true',
          disabled: box.disabled,
        }
      }

      await click(wrapper, 'middle')
      expect(stateOfBox(), 'during the change').toEqual({ ariaDisabled: true, disabled: false })

      await answer(pending)
      expect(stateOfBox(), 'after the change').toEqual({ ariaDisabled: false, disabled: false })
    })

    it('ignores a second click while the change is pending', async () => {
      const pending = deferred()
      selectMock.mockReturnValue(pending.promise)
      const wrapper = await mountList()

      await click(wrapper, 'middle')
      await click(wrapper, 'middle')

      expect({
        select: selectMock.mock.calls.length,
        deselect: deselectMock.mock.calls.length,
        checked: boxOf(wrapper, 'middle').checked,
      }).toEqual({ select: 1, deselect: 0, checked: false })

      await answer(pending)
    })

    it('sends one change when clicked twice before the next render', async () => {
      const pending = deferred()
      selectMock.mockReturnValue(pending.promise)
      const wrapper = await mountList()
      const box = boxOf(wrapper, 'middle')

      box.click()
      box.click()

      expect(selectMock).toHaveBeenCalledTimes(1)

      await answer(pending)
    })

    it('keeps the focus on the box during and after the change', async () => {
      const pending = deferred()
      selectMock.mockReturnValue(pending.promise)
      const wrapper = await mountList(document.body)
      const box = boxOf(wrapper, 'middle')
      box.focus()
      expect(document.activeElement === box, 'focus before the change').toBe(true)

      await click(wrapper, 'middle')
      expect(selectMock).toHaveBeenCalledTimes(1)
      expect(document.activeElement === box, 'focus during the change').toBe(true)

      await answer(pending)
      expect(document.activeElement === box, 'focus after the change').toBe(true)
    })
  })

  // The second change is answered first: each answer must reach its own row.
  it('lets two rows change at once, each with its own state', async () => {
    const selecting = deferred()
    const deselecting = deferred()
    selectMock.mockReturnValue(selecting.promise)
    deselectMock.mockReturnValue(deselecting.promise)
    const wrapper = await mountList()
    const zeta = { name: 'zeta', checked: false, busy: false, statuses: [] }

    await click(wrapper, 'middle')
    await click(wrapper, 'alpha')
    expect(rowsOf(wrapper), 'both pending').toEqual([
      { name: 'middle', checked: false, busy: true, statuses: [PENDING_TEXT] },
      { name: 'alpha', checked: true, busy: true, statuses: [PENDING_TEXT] },
      zeta,
    ])

    await answer(deselecting)
    expect(rowsOf(wrapper), 'once alpha has answered').toEqual([
      { name: 'middle', checked: false, busy: true, statuses: [PENDING_TEXT] },
      { name: 'alpha', checked: false, busy: false, statuses: [] },
      zeta,
    ])

    await answer(selecting)
    expect(rowsOf(wrapper), 'once both have answered').toEqual([
      { name: 'middle', checked: true, busy: false, statuses: [] },
      { name: 'alpha', checked: false, busy: false, statuses: [] },
      zeta,
    ])
  })

  describe('failed change', () => {
    const idleRows = [
      { name: 'middle', checked: false, busy: false, statuses: [] },
      { name: 'alpha', checked: true, busy: false, statuses: [] },
      { name: 'zeta', checked: false, busy: false, statuses: [] },
    ]

    // The fragment comes from the text of the error: the first check proves
    // that the page could have shown it.
    it.each<[string, Error, string, string]>([
      ['a 403', new RequestForbiddenError(), 'forbidden', FORBIDDEN_TEXT],
      ['a repository not found', new RepositoryNotFoundError(), 'not found', NOT_FOUND_TEXT],
      ['a change not applied', new AdminUnavailableError(), 'unavailable', NOT_SAVED_TEXT],
      ['an unknown outcome', new UnknownOutcomeError(), 'outcome', UNKNOWN_TEXT],
      ['an unexpected error', new Error('SECRET_ERROR_DETAIL'), 'SECRET', UNKNOWN_TEXT],
    ])(
      'shows its message, leaves the box and frees the row on %s',
      async (_label, error, fragment, message) => {
        expect(error.message, 'text of the error').toContain(fragment)
        selectMock.mockRejectedValueOnce(error)
        const wrapper = await mountList()

        await click(wrapper, 'middle')
        expect(wrapper.html()).not.toContain(fragment)
        expect({
          rows: rowsOf(wrapper),
          alerts: alertsOf(wrapper),
          sessionExpired: sessionExpiredCount(wrapper),
        }).toEqual({ rows: idleRows, alerts: [[message], [], []], sessionExpired: 0 })

        await click(wrapper, 'middle')
        expect(
          { ...changes(), checked: boxOf(wrapper, 'middle').checked },
          'after a new attempt',
        ).toEqual({ select: [[20], [20]], deselect: [], checked: true })
      },
    )

    it('shows its message, leaves the box and frees the row on an unknown outcome of a deselection', async () => {
      const error = new UnknownOutcomeError()
      expect(error.message, 'text of the error').toContain('outcome')
      deselectMock.mockRejectedValueOnce(error)
      const wrapper = await mountList()

      await click(wrapper, 'alpha')
      expect(wrapper.html()).not.toContain('outcome')
      expect({
        rows: rowsOf(wrapper),
        alerts: alertsOf(wrapper),
        sessionExpired: sessionExpiredCount(wrapper),
      }).toEqual({ rows: idleRows, alerts: [[], [UNKNOWN_TEXT], []], sessionExpired: 0 })

      await click(wrapper, 'alpha')
      expect(
        { ...changes(), checked: boxOf(wrapper, 'alpha').checked },
        'after a new attempt',
      ).toEqual({ select: [], deselect: [[30], [30]], checked: false })
    })

    it('clears the message of its own row only, as soon as a new attempt starts', async () => {
      const pending = deferred()
      selectMock
        .mockRejectedValueOnce(new RequestForbiddenError())
        .mockRejectedValueOnce(new AdminUnavailableError())
        .mockReturnValueOnce(pending.promise)
      const wrapper = await mountList()
      await click(wrapper, 'middle')
      await click(wrapper, 'zeta')
      expect(alertsOf(wrapper), 'after both failures').toEqual([
        [FORBIDDEN_TEXT],
        [],
        [NOT_SAVED_TEXT],
      ])

      await click(wrapper, 'middle')
      expect(alertsOf(wrapper), 'during the new attempt').toEqual([[], [], [NOT_SAVED_TEXT]])

      await answer(pending)
      expect(alertsOf(wrapper), 'after the new attempt').toEqual([[], [], [NOT_SAVED_TEXT]])
    })

    it('describes each box with its own error message', async () => {
      selectMock
        .mockRejectedValueOnce(new UnknownOutcomeError())
        .mockRejectedValueOnce(new RepositoryNotFoundError())
      const wrapper = await mountList()
      const descriptions = () =>
        ['middle', 'alpha', 'zeta'].map((name) => descriptionOf(wrapper, name))
      expect(descriptions(), 'without an error').toEqual([null, null, null])

      await click(wrapper, 'middle')
      await click(wrapper, 'zeta')

      expect(descriptions(), 'after both failures').toEqual([UNKNOWN_TEXT, null, NOT_FOUND_TEXT])
    })

    it('emits sessionExpired, without any message, on a 401 of a change', async () => {
      selectMock.mockRejectedValueOnce(new SessionExpiredError())
      const wrapper = await mountList()

      await click(wrapper, 'middle')

      expect({
        sessionExpired: sessionExpiredCount(wrapper),
        alerts: wrapper.findAll('[role="alert"]').length,
        checked: boxOf(wrapper, 'middle').checked,
        busy: boxOf(wrapper, 'middle').getAttribute('aria-disabled') === 'true',
      }).toEqual({ sessionExpired: 1, alerts: 0, checked: false, busy: false })
    })
  })

  // A reload replaces every row: the answer of a pending change would reach a
  // row that is no longer shown.
  describe('change and reload', () => {
    it('ignores the reload button while a change is pending', async () => {
      const pending = deferred()
      selectMock.mockReturnValue(pending.promise)
      const wrapper = await mountList()
      const isAriaDisabled = () => reloadButton(wrapper).getAttribute('aria-disabled') === 'true'

      await click(wrapper, 'middle')
      await reload(wrapper)
      expect(
        {
          listRequests: listMock.mock.calls.length,
          ariaDisabled: isAriaDisabled(),
          disabled: reloadButton(wrapper).disabled,
        },
        'while the change is pending',
      ).toEqual({ listRequests: 1, ariaDisabled: true, disabled: false })

      await answer(pending)
      expect(
        { checked: boxOf(wrapper, 'middle').checked, ariaDisabled: isAriaDisabled() },
        'after the change',
      ).toEqual({ checked: true, ariaDisabled: false })

      await reload(wrapper)
      expect(listMock, 'the first load and the reload').toHaveBeenCalledTimes(2)
    })

    it('ignores the reload button until the last change is over', async () => {
      const selecting = deferred()
      const deselecting = deferred()
      selectMock.mockReturnValue(selecting.promise)
      deselectMock.mockReturnValue(deselecting.promise)
      const wrapper = await mountList()
      await click(wrapper, 'middle')
      await click(wrapper, 'alpha')

      await answer(deselecting)
      await reload(wrapper)
      expect(listMock, 'one change left').toHaveBeenCalledTimes(1)

      await answer(selecting)
      await reload(wrapper)
      expect(listMock, 'no change left').toHaveBeenCalledTimes(2)
    })

    it('ignores a box clicked before the reload is rendered', async () => {
      const wrapper = await mountList()
      const box = boxOf(wrapper, 'middle')

      reloadButton(wrapper).click()
      box.click()

      expect({
        listRequests: listMock.mock.calls.length,
        select: selectMock.mock.calls.length,
      }).toEqual({ listRequests: 2, select: 0 })

      await flushPromises()
    })

    it('clears the messages of the rows with a reload', async () => {
      selectMock.mockRejectedValueOnce(new UnknownOutcomeError())
      const wrapper = await mountList()
      await click(wrapper, 'middle')
      expect(alertsOf(wrapper), 'before the reload').toEqual([[UNKNOWN_TEXT], [], []])

      await reload(wrapper)

      expect({ listRequests: listMock.mock.calls.length, alerts: alertsOf(wrapper) }).toEqual({
        listRequests: 2,
        alerts: [[], [], []],
      })
    })
  })
})
