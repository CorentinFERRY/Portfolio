# Slice 9b requirements traceability

Date: 2026-12-02
Slice: 9b (login rate limiting)

## Rule

Every row names at least one executable test, as `Classe#methode`. Test
method counts come from grep of the `@Test`, `@ParameterizedTest` and
`@RepeatedTest` annotations. Executed case counts come from the `<testcase>`
elements of the Maven surefire reports, per class. No tracked document refers
to an untracked file. No commit hash is recorded here. The Mutation column
lists only mutations that were observed red; when a behaviour has no
observed red mutation, the row says so. Mutations are numbered MR1 to MR22.
Each one was made on a clean tree, then restored with
`git restore --worktree`, and `git diff` was empty again. Requirements are
numbered R1 to R20, the guard G1 and the fix F1. Decisions are in
`docs/decisions/0013-login-rate-limiting.md`.

## Counts

Backend, the 12 test classes added by slice 9b and the one class it changed:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `LoginAttemptLimiterConcurrencyTest` | 0 | 0 | 1 | 20 |
| `LoginAttemptLimiterMutualExclusionTest` | 1 | 0 | 0 | 1 |
| `LoginAttemptLimiterResetTest` | 1 | 0 | 0 | 1 |
| `LoginAttemptLimiterTest` | 6 | 0 | 0 | 6 |
| `LoginRateLimitLoggingTest` | 4 | 0 | 0 | 4 |
| `LoginRateLimitResponseTest` | 4 | 0 | 0 | 4 |
| `LoginRateLimitTest` | 5 | 2 | 0 | 9 |
| `LoginRateLimitTimingTest` | 0 | 1 | 0 | 3 |
| `RateLimitSecurityHeadersTest` | 1 | 0 | 0 | 1 |
| `LoginLimitPropertiesEnvironmentTest` | 5 | 0 | 0 | 5 |
| `LoginLimitPropertiesStartupValidationTest` | 2 | 2 | 0 | 11 |
| `SecurityLoggingLevelGuardTest` | 1 | 0 | 0 | 1 |
| `AuthLoggingTest` (changed: one method added) | +1 | 0 | 0 | +1 |
| Slice 9b total | 31 | 5 | 1 | 67 |

Whole backend suite (`./mvnw test`): `Tests run: 563, Failures: 0, Errors: 0,
Skipped: 0` followed by `BUILD SUCCESS`; 77 surefire reports holding 563
`<testcase>` elements, none with a `<failure>` or an `<error>`. The slice 9b
delta is 67 cases over the slice 9 baseline of 496 cases.

## Requirements and observed mutations

N is the failure limit set by the test (3), W the window.

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R1 | After N counted failures in the window, the next attempt (valid CSRF, readable body) gets 429; the N-th still gets 401 | `LoginRateLimitTest#attemptAfterNFailuresIsRefusedWith429` | MR1 (`count >= max` replaced by `count > max`): `attempt N + 1 … expected: <429> but was: <401>`; 8 cases red out of 9, G1 alone green | Proven |
| R2 | At start + W − 1 s the block holds; at start + W the counter starts again from zero | `LoginAttemptLimiterTest#blockHoldsOneSecondBeforeTheEndOfTheWindow`; `LoginAttemptLimiterTest#counterRestartsAtTheEndOfTheWindow`; `LoginAttemptLimiterTest#windowIsAnchoredOnTheFirstCountedFailure`; `LoginAttemptLimiterTest#failuresBelowTheLimitExpireWithTheirWindow` | MR2 (reset at the end of the window removed): red on `counterRestartsAtTheEndOfTheWindow`, 5 red out of 6 | Proven |
| R3 | During the block, the right password gets 429, without auth cookie | `LoginRateLimitTest#rightPasswordIsRefusedDuringTheBlock` | MR3 (limiter checked only after a failed authentication, so the right password gets 204): only red, `expected: <429> but was: <204>` | Proven |
| R4 | Generic 429: body exactly `{"error":"too_many_attempts"}`, JSON, `Retry-After` present, no `WWW-Authenticate`, no `Set-Cookie`; status, body and headers (except `Date`) identical for an unknown user, the admin with a wrong password and the admin with the right password | `LoginRateLimitResponseTest#blockedAnswerIsGenericAndTheSameForEveryCredential` | MR4 (`Retry-After` header removed): `Retry-After ==> expected: <[420]> but was: <[]>`; `blockedAnswersDoNotCountDown` red too | Proven |
| R5 | The 429 carries the slice 8 security headers (CSP, `nosniff`, `X-Frame-Options`, `Referrer-Policy`) | `RateLimitSecurityHeadersTest#blockedAnswerCarriesTheSecurityHeaders` | MR5 (`referrerPolicy(...)` removed): `RateLimitSecurityHeadersTest` red itself, `expected: <[no-referrer]> but was: <[]>` | Proven, with the limit MR5 |
| R6 | No information on the state of the counter: the first and the N-th 401 carry identical headers (no `X-RateLimit-*`); two 429 sent 10 s apart are identical, `Retry-After` included | `LoginRateLimitResponseTest#countedFailuresDoNotRevealTheCounter`; `LoginRateLimitResponseTest#blockedAnswersDoNotCountDown` | MR6 (`Retry-After` set to the time left, rounded up): `blockedAnswersDoNotCountDown` only red, `blocked answer 10 s later … Retry-After ==> expected: <[420]> but was: <[410]>` | Proven |
| R7 | Before the block, the failures of an unknown username count exactly like the admin's, in a mixed sequence too; the slice 9 tests of the generic answer and of the equal BCrypt work (`LoginEndpointTest#unknownUserAndWrongPasswordGetTheSameGenericAnswer`, `LoginTimingTest`) stay green without change | `LoginRateLimitTest#unknownUsernamesCountLikeTheAdmin` (2 cases) | MR7 (counted only when the username is the admin's): its 2 cases only red, `expected: <429> but was: <401>` | Proven |
| R8 | During the block, an unknown user, a wrong password and the right password get the same 429, with zero call to `matches` (spy on the password encoder) | `LoginRateLimitTimingTest#blockedAttemptNeverReachesBCrypt` (3 cases) | MR8 (provider `authenticate` called before the block check): 3 cases out of 3 at `LoginRateLimitTimingTest.java:76`, `verify(never())`: `Never wanted here … But invoked here`; the status stays 429 | Proven |
| R9 | The limiter reads the time through the `Clock` bean only | `LoginAttemptLimiterTest#limiterBeanReadsTheClockBeanOfTheContext` | MR9 (`clock.instant()` replaced by `Instant.now()`): `limiterBeanReadsTheClockBeanOfTheContext` red itself, 5 red out of 6 | Proven |
| R10 | Atomic count: 64 concurrent attempts with N = 10 give exactly 10 grants and 54 refusals, over 20 rounds; `tryAcquire()` is mutually exclusive | `LoginAttemptLimiterConcurrencyTest#concurrentAttemptsGetExactlyTheLimit` (20 rounds, `CountDownLatch` barrier); `LoginAttemptLimiterMutualExclusionTest#secondCallWaitsWhileTheFirstIsInsideTryAcquire` (first call held inside the clock, second call expected `BLOCKED` or `WAITING`, never `TERMINATED`) | MR10 (check and increment split, `synchronized` removed): `secondCallWaitsWhileTheFirstIsInsideTryAcquire` red 5 runs out of 5, `expected: not equal but was: <TERMINATED>` | Proven, with the limit R10 |
| R11 | Configuration checked at startup: defaults 3 failures and 15 min; refused for 2, 101, a window of 0 or 61, a non-numeric value, with a fixed message that never repeats the value; bounds 3, 100, 1 and 60 accepted | `LoginLimitPropertiesStartupValidationTest#invalidPropertyStopsStartupWithAFixedMessage` (7 cases); `LoginLimitPropertiesStartupValidationTest#nonNumericValueIsRepeatedInNoFailureMessage` (2 cases); `LoginLimitPropertiesStartupValidationTest#boundaryValuesBind`; `LoginLimitPropertiesStartupValidationTest#unsetValuesFallBackToThreeFailuresInFifteenMinutes`; `LoginLimitPropertiesEnvironmentTest#applicationYmlLeavesTheDefaultsToTheRecord`; `LoginLimitPropertiesEnvironmentTest#envVarPORTFOLIO_AUTH_LOGIN_MAX_FAILURESIsBound`; `LoginLimitPropertiesEnvironmentTest#envVarPORTFOLIO_AUTH_LOGIN_WINDOW_MINUTESIsBound` | MR11 (upper bound of `max-failures` removed): case `max-failures=101` only red (1 out of 11), startup accepted, `expected: not <null>`; MR22 (test helper `messagesOf` returns an empty list, so the loop of `nonNumericValueIsRepeatedInNoFailureMessage` checks nothing): its 2 cases only red (2 out of 11), `no failure message to search for the rejected value ==> expected: <false> but was: <true>` | Proven |
| R12 | No log line holds the fixed witness password (marker `loginlimitleakprobe`), the fixed witness unknown username (marker `loginlimituserprobe`), the admin username, the CSRF token or the address; Spring Security and the application at DEBUG; positive witness: the WARN line is present | `LoginRateLimitLoggingTest#blockedLoginScenarioLogsNoCredentialTokenOrAddress` | MR12 (WARN `Login refused for {}` with `request.username()`, own logger of `AdminAuthService`, branch `TooManyAttempts`): only red, 1 out of 4, the three tests of R13 green; `lines quoting the witness username ==> expected: <0> but was: <1>` and `lines holding the admin username ==> expected: <0> but was: <2>` | Proven |
| R13 | Exactly one WARN when attempts become blocked (first 429), none for each following 429, one for each new block; fixed text `Login attempts blocked: limit of 3 attempts per PT15M reached` (N = 3, 15 min, window written by `Duration.toString`) | `LoginRateLimitLoggingTest#oneWarningWhenAttemptsBecomeBlocked`; `LoginRateLimitLoggingTest#noWarningWithoutABlock`; `LoginRateLimitLoggingTest#eachNewBlockHasItsOwnWarning` | MR13 (one WARN for each 429): `oneWarningWhenAttemptsBecomeBlocked`, `WARN after 5 refusals of the same block ==> expected: <1> but was: <5>`, and `eachNewBlockHasItsOwnWarning`, `WARN after the first block ==> expected: <1> but was: <2>`; MR13b (WARN as soon as the N-th place is reserved): `noWarningWithoutABlock`, `WARN without any refusal ==> expected: <0> but was: <1>`, the two other tests red too; MR13c (flag never reset with the window): `eachNewBlockHasItsOwnWarning` only red, `WARN after the second block ==> expected: <2> but was: <1>`; MR13d (text of the WARN changed): `oneWarningWhenAttemptsBecomeBlocked` only red, `text of the WARN ==> expected: <[… 3 attempts per PT15M reached]> but was: <[… 3 failures per PT15M reached]>` | Proven; `LIMITE` under concurrency (see limits) |
| R14 | A success resets the counter: N − 1 failures, a success, then N − 1 failures still give 401 | `LoginRateLimitTest#successResetsTheCounter`; `LoginAttemptLimiterResetTest#successFreesEveryPlaceOfTheWindow` | MR14 (reset removed): `successFreesEveryPlaceOfTheWindow`, `attempt 1 after the success ==> expected: <true> but was: <false>`, and `successResetsTheCounter`, `failure 1 of 3 … expected: <401> but was: <429>`; `unreadableBodiesTakeNoAttempt` red too | Proven |
| R15 | A 400 `invalid_request` takes no attempt: N + 5 answers 400 then a valid login give 204 | `LoginRateLimitTest#unreadableBodiesTakeNoAttempt` | MR15 (the 400 handler records a failure): only red, `valid login after N + 5 unreadable bodies … expected: <204> but was: <429>` | Proven |
| R16 | An attempt refused during the block does not extend the block | `LoginAttemptLimiterTest#refusedAttemptsDoNotExtendTheBlock` | MR16 (a blocked attempt restarts the window): `refusedAttemptsDoNotExtendTheBlock` red itself, 2 red out of 6, with `windowIsAnchoredOnTheFirstCountedFailure` | Proven |
| R17 | The 429 touches neither the CSRF cookie (no rotation, as for the 401) nor the auth cookie; the 401, the 400 and the CSRF behaviour are unchanged: the existing suite stays green without change | `LoginRateLimitResponseTest#blockedAnswerTouchesNoCookie`, plus the whole suite | MR17 (CSRF rotation on the 429): `blockedAnswerTouchesNoCookie`, `CSRF cookie ==> expected: <[]> but was: <[__Host-XSRF-TOKEN=; Expires=…]>`; the two tests of R4 and R6 red too (`Set-Cookie`) | Proven |
| R18 | A 401 for a malformed body (missing field, more than 72 bytes) counts like a wrong password | `LoginRateLimitTest#malformedBodiesCountLikeAWrongPassword` (2 cases) | MR18 (attempt taken only when `isWellFormed()` is true): its 2 cases only red, `expected: <429> but was: <401>` | Proven |
| R19 | In the production configuration (`application.yml`, no test profile), the effective level of `org.springframework.security` is strictly above DEBUG | `SecurityLoggingLevelGuardTest#productionConfigurationKeepsSpringSecurityAboveDebug` | MR19 (`logging.level.org.springframework.security: DEBUG` added to `application.yml`): `org.springframework.security must run strictly above DEBUG in production, effective level: DEBUG ==> expected: <true> but was: <false>` | Proven |
| R20 | A variable present but empty (`PORTFOLIO_AUTH_LOGIN_MAX_FAILURES=` or `PORTFOLIO_AUTH_LOGIN_WINDOW_MINUTES=`) takes the default 3 or 15, like an unset one; the other variable holds an explicit non-default value, checked too | `LoginLimitPropertiesEnvironmentTest#emptyEnvVarPORTFOLIO_AUTH_LOGIN_MAX_FAILURESTakesTheDefault`; `LoginLimitPropertiesEnvironmentTest#emptyEnvVarPORTFOLIO_AUTH_LOGIN_WINDOW_MINUTESTakesTheDefault` | MR21b (`value.isBlank()` removed from `LoginLimitProperties.checked`): 5 red out of 5, all `<failure>`; root cause of the first test `IllegalStateException: portfolio.auth.login-limit.max-failures must be an integer between 3 and 100`, of the second `IllegalStateException: portfolio.auth.login-limit.window-minutes must be an integer between 1 and 60` | Proven; MR21 not retained (see limits) |
| F1 | Fix of a leak present since slice 9: a submitted unknown username appears in no log line, not even in part, with `org.springframework.security` at DEBUG. At DEBUG, `DaoAuthenticationProvider` wrote `Failed to find user '<username>'`, and that username may be a password typed in the wrong field. Fixed in `application.yml`, which sets the level of `org.springframework.security.authentication.dao.DaoAuthenticationProvider` to `INFO`: the provider writes that line at DEBUG only, so it is never written, whatever the level of `org.springframework.security` | `AuthLoggingTest#unknownUsernameNeverReachesTheLogs` (marker `authloguserprobe`) | MR20 (line `DaoAuthenticationProvider: INFO` removed from `application.yml`, whole `logging.level` block with its comment, so that no empty `level:` key is left): `unknownUsernameNeverReachesTheLogs` only red of `AuthLoggingTest`, `lines quoting the witness unknown username ==> expected: <0> but was: <1>` | Proven |
| G1 | Guard: a 403 CSRF takes no attempt; N + 5 CSRF refusals then a valid login give 204 | `LoginRateLimitTest#csrfRefusalsTakeNoAttempt` (non-regression, green as soon as written) | none | `LIMITE` G1 |

## Limits

- `LIMITE` G1: the 403 CSRF has no possible mutation, as the controller is
  never reached: the CSRF filter refuses the request before the limiter.
  `LoginRateLimitTest#csrfRefusalsTakeNoAttempt` was green as soon as it was
  written and stays a non-regression test only.
- `LIMITE` MR5: the security headers are global, so their mutation is not
  specific to the 429. MR5 was accepted only because the output showed
  `RateLimitSecurityHeadersTest` red itself, not only
  `AuthSecurityHeadersTest`. On the whole suite the same mutation gives 25
  failures in 6 classes: `RateLimitSecurityHeadersTest`,
  `AuthSecurityHeadersTest`, `SecurityHeadersTest`,
  `SecurityHeadersContainerTest`, `CorsConfigTest` and
  `CorsDefaultConfigTest`.
- `LIMITE` R13 (concurrency, not tested): the uniqueness of the WARN under
  concurrent refusals has no test. The flag `blockReported` is read and set
  inside `tryAcquire()`, which is `synchronized`, in the same protected
  section as the counter, so that two simultaneous 429 give one WARN only.
  The atomicity of the count itself is tested by R10.
- `LIMITE` R10: the detection of MR10 by
  `LoginAttemptLimiterConcurrencyTest` depends on thread scheduling. The
  test is not unstable: without mutation it has never been observed red,
  its 20 repetitions being green in every run of the whole suite recorded
  for this slice. The "1 red out of 20" comes from the mutation: under MR10,
  a first run gave 1 red repetition out of 20, a second run 0 out of 20, so
  the race does not show on every run and this test alone is no reliable
  proof. A stronger statistical test was rejected, since a statistical test
  cannot prove the absence of a race. The proof of R10 rests on
  `LoginAttemptLimiterMutualExclusionTest#secondCallWaitsWhileTheFirstIsInsideTryAcquire`,
  red 5 runs out of 5 under MR10: it proves deterministically the mutual
  exclusion of `tryAcquire()`, which makes check and count atomic, not the
  count itself. Replayed under MR10, `LoginAttemptLimiterConcurrencyTest`
  gave 0 red out of 20 again, for information.
- MR21, not retained as a proof of R20: the same mutation as MR21b, run on
  the first version of the two R20 tests, turned the 5 tests of
  `LoginLimitPropertiesEnvironmentTest` red, all with
  `context should have started ==> … ConfigurationPropertiesBindException`.
  Two reasons: the root cause was not visible, `must be an integer` being
  absent from the reports; and the tests crossed, the other variable being
  left unset, hence empty, so each test could turn red because of it. The
  tests were hardened (other variable explicit and non-default, whole cause
  chain in the failure message), then the mutation was replayed as MR21b.

## Lessons

- An assertion that is never evaluated is not a proof. R12 first chained
  three `assertAll`; the first one (the WARN witness) failed before the
  implementation and hid the absence checks, which were wrongly reported
  green. R12 is now a single `assertAll`, which always evaluates every
  absence.
- A failure message that shows only the top-level exception does not prove
  the cause (MR21).
- A test that leaves another variable in its default state can turn red
  because of it (MR21).
- A loop of assertions without a non-emptiness check can pass without
  checking anything (MR22).
