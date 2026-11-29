# 0011 - GitHub load executor and bounded wait

Date: 2026-11-29
Status: Accepted

## Context

ADR 0010 left a `POINT OUVERT`: `CachingGithubApiClient` loaded through a
Caffeine `AsyncCache` whose default executor is `ForkJoinPool.commonPool()`,
and the request thread waited with `join()`, without any time limit. The call
is reachable from the public endpoint `/api/projects`, so a slow GitHub could
occupy the common pool and hold request threads without end.

Findings use the classification of ADR 0010 (`OBSERVE`, `DEDUIT`, `LIMITE`,
`POINT OUVERT`).

### How long can one load last

`DefaultGithubApiClient` uses a connect timeout of 3000 ms and a read timeout
of 10000 ms by default, and follows at most 10 pages (`MAX_PAGES`):

- one page: 3 s + 10 s = 13 s;
- ten pages: 10 x 13 s = 130 s.

130 s is a nominal worst case, not a strict bound (see Limits). An owner with
fewer than 100 repositories needs one page.

### Probes

Run by the agent against `caffeine-3.2.4.jar` from the local Maven repository,
outside the repository, before any code was written (`OBSERVE`):

- P1: a failed load future is removed from the cache, so the next call starts
  a new load.
- P2: after a caller's `get(timeout)` expires, the in-flight future stays in
  the cache; a second `get` on the key returns the same future, one load runs,
  and its late value is cached.
- P3: an executor that rejects makes `cache.get` itself throw
  `RejectedExecutionException`, and no entry is stored.
- P4: `cancel(true)` on the load future removes the entry but does not
  interrupt the load: the loading thread keeps running.
- P5: 1000 `get` calls on one key submit 2 tasks to the executor: one load and
  one maintenance task. A rejected maintenance task is absorbed by Caffeine
  with a `WARNING`, and the cache keeps working.

Two later probes support the implementation (`OBSERVE`): the executor that
Caffeine passes to the mapping function is the same instance as the one given
to `Caffeine.executor`, and for a cause that is not a `RuntimeException`
(an `Error`), `new CompletionException(cause)` after `get` has the same type,
cause instance and message as the exception `join()` threw before.

With a single cache key and Caffeine's single flight, at most one load is in
flight at a time, whatever the executor.

## Options

- A. Dedicated bounded executor: a `ThreadPoolTaskExecutor` bean with a fixed
  pool, a bounded queue and an abort policy.
- B. Virtual threads: `Executors.newVirtualThreadPerTaskExecutor()`, or
  `spring.threads.virtual.enabled`. The property switches Tomcat and the
  application executor too, which is wider than this problem. The executor
  has no concurrency bound unless a `SimpleAsyncTaskExecutor` concurrency limit
  is added, and `ExecutorService.close()` waits for every running task, up to
  the full load time. Pinning of `HttpURLConnection` on JDK 21 was not checked.
- Shared `applicationTaskExecutor` (`spring.task.execution.pool.*`): discarded,
  it would mix GitHub loads with any other asynchronous work and give no
  isolation.

The real defect is the unbounded `join()`, which A and B fix the same way.
Once it is fixed, the strength of virtual threads, cheap massive concurrency,
has no use with one key.

## Decision

- Option A. `GithubPropertiesConfig` declares `githubLoadExecutor`: core and
  max size `github.load-pool-size`, queue `github.load-queue-capacity`, thread
  name prefix `github-load-`, `AbortPolicy`,
  `setWaitForTasksToCompleteOnShutdown(false)`, termination wait 2000 ms. It is
  passed to `CachingGithubApiClient`, which no longer has a constructor that
  falls back to `commonPool`.
- The request thread waits with `get(github.load-timeout-ms, MILLISECONDS)`.
- On timeout, the load future is neither cancelled nor evicted. Cancelling
  would not stop the HTTP call (P4), and evicting would make every later
  caller start another GitHub call. Later callers join the same load (P2); a
  late success fills the cache, a late failure is removed and retried (P1).
- A timeout, an interrupted wait and a rejected load all raise
  `GithubUnavailableException`, with a fixed internal message for the logs
  (`Load timeout`, `Load interrupted`, `Load rejected`). The existing advice
  turns it into the generic 503 `{"error":"github_unavailable"}`. On an
  interrupted wait, the interrupt flag is restored first.
- Settings, validated at startup with a fixed message: `load-timeout-ms` from 1
  to 60000 (default 15000: one page at the default HTTP limits plus 2 s of
  margin), `load-pool-size` from 1 to 16 (default 2: one load in flight and
  one maintenance task), `load-queue-capacity` from 0 to 100 (default 10).
  `connect-timeout` and `read-timeout` must now be positive:
  `HttpURLConnection` treats 0 as infinite, which would leave a load without
  any HTTP bound.

## Consequences

- Beyond the timeout, the client gets the same generic 503 as for an
  unavailable GitHub, with no internal detail. Single flight is kept: callers
  that time out share one load
  (`CachingGithubApiClientTimeoutTest#timedOutCallersShareOneLoad`).
- Spring Boot 4.1.1 no longer creates `applicationTaskExecutor` once the
  `githubLoadExecutor` bean exists (`OBSERVE`:
  `GithubLoadExecutorWiringTest#applicationTaskExecutorIsNotCreatedOnceLoadExecutorIsDefined`,
  red before the bean, green after). Nothing uses it today: no `@Async`, no
  asynchronous controller. A future slice that adds `@Async` must reconsider
  this.
- Shutdown waits at most 2000 ms for the pool. That lets an interrupted load
  that is not stuck in a socket read finish, without holding shutdown for the
  10 s read timeout or the 130 s worst case. The duration and the thread name
  prefix are private constants, not properties: they are design choices, not
  environment configuration, like the API CSP of ADR 0010.
- The `commonPool` risk recorded in ADR 0005 and the `POINT OUVERT` of ADR
  0010 are handled by this decision.

### Limits

- `LIMITE`: the read timeout bounds each blocking read, not the whole
  response. A server that trickles bytes slower than the read timeout but
  never stops keeps the load running and the entry in the cache; callers get
  503 until it ends. A deadline on the load (`orTimeout`) was not added.
- `LIMITE`: DNS resolution is not covered by the connect timeout (`DEDUIT`).
- `LIMITE`: with a single key, at most one load is in flight, so a rejection
  cannot be reached through HTTP. It is proven by
  `CachingGithubApiClientTimeoutTest#rejectedLoadRaisesUnavailableAndIsNotKeptInCache`
  with a saturated executor only.
- `LIMITE`: Caffeine logs a `WARNING` with the stack trace when a load fails
  (P1). The messages are fixed and carry no token. Not handled in slice 8b.
