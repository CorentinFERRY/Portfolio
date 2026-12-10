import { enableAutoUnmount, flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import AdminRepositoryList from '../components/AdminRepositoryList.vue'
import {
  deselectRepository,
  getAdminRepositories,
  selectRepository,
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
})
