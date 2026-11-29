# Slice 8b requirements traceability

Date: 2026-11-29
Slice: 8b, resilience of the GitHub load (blocking call on `commonPool`)

## Rule

Every row names at least one executable test, written `Class#method`.
Every mutation was played one at a time from a clean tree (empty `git status`
and `git diff`), after the last code commit, edited with the edit tool, with
only the named test class run, then restored with
`git restore --worktree <path>` (both paths for M6c) and an empty `git diff`
checked. The red sets below are the observed ones (`OBSERVE`). Decisions and
their reasons are in `docs/decisions/0011-github-load-executor.md`.

## Requirements

| Id | Requirement | Test | Mutation |
| --- | --- | --- | --- |
| R1 | Loads no longer run on `ForkJoinPool.commonPool()`; they run on the dedicated `githubLoadExecutor`, configured from the properties | `GithubLoadExecutorWiringTest#loadRunsOnDedicatedExecutorThread`, `GithubLoadExecutorWiringTest#dedicatedLoadExecutorIsConfiguredFromProperties` | M1 (the config passes `ForkJoinPool.commonPool()` instead of the bean): `loadRunsOnDedicatedExecutorThread` red, `load ran on ForkJoinPool.commonPool-worker-1`. M1b (`supplyAsync` on `commonPool()` instead of the lambda parameter): same red |
| R2 | A wait beyond `github.load-timeout-ms` gives the generic 503 `{"error":"github_unavailable"}`, without internal detail | `CachingGithubApiClientTimeoutTest#waitBeyondTimeoutRaisesUnavailableWithTimeoutMessage`, `ProjectsEndpointLoadTimeoutTest#loadTimeoutReturnsGeneric503WithoutInternalDetails` | M2 (`MILLISECONDS` replaced by `DAYS`): `waitBeyond…`, `timedOutCallersShareOneLoad`, `lateSuccess…`, `lateFailure…` red, `execution timed out after 10000 ms`. M2b (timeout translated to `GithubUnexpectedResponseException`): `Status expected:<503> but was:<502>` |
| R3 | Concurrent callers on the same key trigger one GitHub load, with the new executor | `CachingGithubApiClientTimeoutTest#timedOutCallersShareOneLoad`; non-regression `CachingGithubApiClientConcurrencyTest` | M3 (unique key per call): `timedOutCallersShareOneLoad` `expected: <1> but was: <8>`, `lateSuccess…` and `lateFailure…` red; `CachingGithubApiClientConcurrencyTest` 40 of 40 red, `received 8` |
| R4 | A failure or a timeout is not cached: the timed-out load is left to finish, a late success is cached, a late failure is retried | `CachingGithubApiClientTimeoutTest#lateSuccessAfterTimeoutIsCached`, `CachingGithubApiClientTimeoutTest#lateFailureAfterTimeoutIsRetried` | M4 (`invalidate(owner)` on timeout): `lateSuccess…` and `lateFailure…` red. M4b (`.exceptionally(failure -> List.of())`): `lateFailure…` red, `Expected GithubUnavailableException to be thrown, but nothing was thrown` |
| R5 | An interrupted wait restores the interrupt flag and raises `GithubUnavailableException` | `CachingGithubApiClientTimeoutTest#interruptedWaitRestoresFlagAndRaisesUnavailable` | M5 (`Thread.currentThread().interrupt()` removed): `interrupt flag must be restored ==> expected: <true> but was: <false>` |
| R6 | Load settings are validated at startup with a fixed message, have defaults, are declared in `application.yml` and bind from the documented variables | `GithubLoadPropertiesStartupValidationTest#invalidLoadPropertyStopsStartup` (8 cases), `#boundaryLoadPropertiesBind`, `#unsetLoadPropertiesFallBackToDefaults`, `#applicationYmlDeclaresLoadDefaults`, `#envVarGITHUB_LOAD_TIMEOUT_MSBoundViaSystemEnvironmentSource`, `#envVarGITHUB_LOAD_POOL_SIZEBoundViaSystemEnvironmentSource`, `#envVarGITHUB_LOAD_QUEUE_CAPACITYBoundViaSystemEnvironmentSource` | M6 (the three bound checks removed): the 8 cases red. M6b (queue lower bound `< 0` replaced by `<= 0`): `boundaryLoadPropertiesBind` red. M6c (`load-wait-ms: ${GITHUB_LOAD_WAIT_MS:15000}` and binding parameter `loadWaitMs`): 6 red, the 3 timeout cases, `boundary…`, `applicationYml…` and `envVarGITHUB_LOAD_TIMEOUT_MS…` (`expected: <20000> but was: <15000>`) |
| R7 | A load rejected by the executor raises `GithubUnavailableException` and is not kept in the cache | `CachingGithubApiClientTimeoutTest#rejectedLoadRaisesUnavailableAndIsNotKeptInCache` | M7 (the rejection is rethrown): `expected GithubUnavailableException but was TaskRejectedException`. M7b (`cache.put(owner, new CompletableFuture<>())` before the throw): red in the second phase, after the pool is released, `execution timed out after 10000 ms` |
| R8 | `connect-timeout` and `read-timeout` must be positive at startup | `GithubHttpTimeoutsStartupValidationTest#nonPositiveHttpTimeoutStopsStartup` (4 cases), `#smallestPositiveHttpTimeoutsBind` | M8 (both checks removed): the 4 cases red, `context should have failed to start` |

Not covered by a test: the 503 for a rejection through HTTP, unreachable with
a single key (see Limits); its unit proof is R7, and the mapping of
`GithubUnavailableException` to 503 is proven by
`ProjectsEndpointTest#githubUnavailableReturns503WithoutInternalDetails`.

## Notes

- R1: the wiring is proven by behaviour, the `github-load-` thread observed in
  `loadRunsOnDedicatedExecutorThread`, not by reflection on a private field.
- R6: the three environment variable tests are contract tests on the names
  published in `.env.example` and the README. M6c shows that renaming the
  property and its placeholder breaks the link with `GITHUB_LOAD_TIMEOUT_MS`.
- M3: the first play of the mutation showed that
  `timedOutCallersShareOneLoad` counted the loads that ran, not the loads that
  were started: with a one-thread executor, the extra loads stayed in the
  queue and the count stayed at 1. The test was fixed (commit
  `test(github): drain queued loads and assert values in timeout tests`): it
  releases the delegate and drains the queue before counting, and the final
  calls of `lateSuccess…` and `lateFailure…` use `assertDoesNotThrow`, so a
  regression is an assertion failure, not an error. The mutation was then
  played again and killed.
- M6: without our check, `ThreadPoolExecutor` also refuses a pool size of 0 or
  -1, but later, when the executor bean starts, with an
  `IllegalArgumentException` and a less clear message. Our validation fails
  when the properties are bound, with a fixed message.

## Counts

Backend, from `cd backend && ./mvnw test` (`Tests run: 283, Failures: 0,
Errors: 0, Skipped: 0`, `BUILD SUCCESS`), and
`cd backend && ./mvnw clean verify` with the same count. 29 executions were
added by this slice:

| Class | Executions |
| --- | --- |
| `CachingGithubApiClientTimeoutTest` | 6 |
| `ProjectsEndpointLoadTimeoutTest` | 1 |
| `GithubLoadExecutorWiringTest` | 3 |
| `GithubLoadPropertiesStartupValidationTest` | 14 (7 methods, one parameterized with 8 values) |
| `GithubHttpTimeoutsStartupValidationTest` | 5 (2 methods, one parameterized with 4 values) |

The non-regression class `CachingGithubApiClientConcurrencyTest` still runs 40
executions, all green.

## Limits

- `LIMITE`: the read timeout bounds each blocking read, not the whole
  response. A server that trickles bytes keeps the load running and the entry
  in the cache; callers get 503 until the load ends.
- `LIMITE`: DNS resolution is not covered by the connect timeout (`DEDUIT`).
- `LIMITE`: a rejection cannot be reached through HTTP with a single key; it
  is proven at unit level only.
- `LIMITE`: Caffeine logs a `WARNING` with the stack trace on a failed load.
  Not handled in slice 8b.
