// @vitest-environment node
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { resolveConfig, type ResolvedConfig } from 'vite'
import { beforeAll, describe, expect, it } from 'vitest'

const frontendRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const configFile = resolve(frontendRoot, 'vite.config.ts')

type ProxyConfig = ResolvedConfig['server']['proxy']

let devProxy: ProxyConfig
let previewProxy: ProxyConfig

// Resolve the config the way `vite` and `vite preview` do, so the guard sees
// the proxy Vite will actually mount, including the preview fallback to
// server.proxy.
beforeAll(async () => {
  const inlineConfig = { configFile, root: frontendRoot, logLevel: 'silent' as const }

  devProxy = (await resolveConfig(inlineConfig, 'serve')).server.proxy
  previewProxy = (
    await resolveConfig(inlineConfig, 'serve', 'production', 'production', true)
  ).preview.proxy
})

const servers = (): ReadonlyArray<readonly [string, ProxyConfig]> => [
  ['dev', devProxy],
  ['preview', previewProxy],
]

// changeOrigin rewrites Host to the backend address: Spring would then see
// the login and logout POSTs as cross-origin and refuse them, and the proxy
// would stop being transparent for the __Host- cookies (see ADR 0010).
// cookieDomainRewrite or cookiePathRewrite would add a Domain or change the
// Path from /, and the browser rejects a __Host- cookie with either.
describe('vite dev proxy', () => {
  it('proxies /api from both servers', () => {
    for (const [server, proxy] of servers()) {
      expect(Object.keys(proxy ?? {}), `${server} proxy`).toContain('/api')
    }
  })

  it('never uses the string shorthand, which Vite expands with changeOrigin: true', () => {
    for (const [server, proxy] of servers()) {
      for (const [context, entry] of Object.entries(proxy ?? {})) {
        expect(entry, `${server} proxy ${context}`).toBeTypeOf('object')
      }
    }
  })

  it('never enables changeOrigin', () => {
    for (const [server, proxy] of servers()) {
      for (const [context, entry] of Object.entries(proxy ?? {})) {
        const changeOrigin = typeof entry === 'object' ? entry.changeOrigin : undefined

        expect(changeOrigin, `${server} proxy ${context} changeOrigin`).not.toBe(true)
      }
    }
  })

  it('never rewrites the domain or the path of cookies', () => {
    for (const [server, proxy] of servers()) {
      for (const [context, entry] of Object.entries(proxy ?? {})) {
        const options = typeof entry === 'object' ? entry : {}

        expect(options, `${server} proxy ${context}`).not.toHaveProperty('cookieDomainRewrite')
        expect(options, `${server} proxy ${context}`).not.toHaveProperty('cookiePathRewrite')
      }
    }
  })
})
