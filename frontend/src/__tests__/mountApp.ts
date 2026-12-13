import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, type Router } from 'vue-router'

import App from '../App.vue'
import { createAppRouter } from '../router'

/**
 * Mounts the whole application on a path, with its real routes. The history
 * is in memory, so no test leaves its url to the next one.
 */
export async function mountAppAt(
  path: string,
  stubs: Record<string, boolean> = {},
): Promise<{ wrapper: VueWrapper; router: Router }> {
  const router = createAppRouter(createMemoryHistory())
  await router.push(path)
  const wrapper = mount(App, { global: { plugins: [router], stubs } })
  await flushPromises()
  return { wrapper, router }
}
