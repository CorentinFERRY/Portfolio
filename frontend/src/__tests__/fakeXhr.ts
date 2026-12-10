import { vi } from 'vitest'

/**
 * Fake XMLHttpRequest shared by the tests that run the real axios: axios adds
 * the CSRF header and applies the timeout inside its xhr adapter, so mocking
 * axios itself would prove nothing about them.
 */

/**
 * 'silent' never answers: like in a browser, only the timeout set on the
 * request can end it. A reply that fired the timeout by itself would pass
 * even if the service set none.
 */
export type Reply = { status: number; body?: unknown } | 'network-error' | 'silent'

export interface RecordedRequest {
  method: string
  url: string
  headers: Record<string, string>
  body: unknown
}

export type Handler = (request: RecordedRequest) => Reply

export interface FakeXhr {
  requests: RecordedRequest[]
  /** Call it last in afterEach: it throws when a request is still pending. */
  uninstall: () => void
}

/**
 * The handler is read when a request is sent, not when it is answered, so a
 * request can never be answered by the handler of a later test.
 */
export function installFakeXhr(currentHandler: () => Handler): FakeXhr {
  const requests: RecordedRequest[] = []
  const pending = new Map<FakeXMLHttpRequest, RecordedRequest>()

  class FakeXMLHttpRequest {
    onloadend: (() => void) | null = null
    onerror: ((event: unknown) => void) | null = null
    onabort: (() => void) | null = null
    ontimeout: (() => void) | null = null
    readyState = 0
    status = 0
    statusText = ''
    responseText = ''
    responseURL = ''
    timeout = 0
    private method = ''
    private url = ''
    private readonly headers: Record<string, string> = {}
    private responseHeaders = ''

    open(method: string, url: string): void {
      this.method = method
      this.url = url
    }

    setRequestHeader(name: string, value: string): void {
      this.headers[name.toLowerCase()] = value
    }

    getAllResponseHeaders(): string {
      return this.responseHeaders
    }

    addEventListener(): void {}

    removeEventListener(): void {}

    abort(): void {}

    send(body: string | null): void {
      const request: RecordedRequest = {
        method: this.method,
        url: this.url,
        headers: { ...this.headers },
        body: body === null ? null : JSON.parse(body),
      }
      const handler = currentHandler()
      requests.push(request)
      pending.set(this, request)

      let timer: ReturnType<typeof setTimeout> | undefined
      if (this.timeout > 0) {
        timer = setTimeout(() => {
          if (pending.delete(this)) {
            this.ontimeout?.()
          }
        }, this.timeout)
      }

      setTimeout(() => {
        // No longer pending: the teardown has dropped this request.
        if (!pending.has(this)) {
          clearTimeout(timer)
          return
        }
        const reply = handler(request)

        if (reply === 'silent') {
          return
        }
        pending.delete(this)
        clearTimeout(timer)
        if (reply === 'network-error') {
          this.onerror?.({})
          return
        }
        this.readyState = 4
        this.status = reply.status
        if (reply.body !== undefined) {
          this.responseText =
            typeof reply.body === 'string' ? reply.body : JSON.stringify(reply.body)
          this.responseHeaders = 'content-type: application/json\r\n'
        }
        this.onloadend?.()
      })
    }
  }

  vi.stubGlobal('XMLHttpRequest', FakeXMLHttpRequest)

  return {
    requests,
    uninstall: () => {
      // Cleaned up before the check, so a failure stays in its own test.
      const left = [...pending.values()]
      pending.clear()
      vi.unstubAllGlobals()
      if (left.length > 0) {
        // Never the body, which may hold credentials.
        const names = left.map((request) => `${request.method} ${request.url}`)
        throw new Error(`requests still pending at the end of the test: ${names.join(', ')}`)
      }
    },
  }
}
