# 0013 - Login rate limiting

Date: 2026-12-02
Status: Accepted (slice 9b)

## Context

Slice 9 added the admin login, `POST /api/auth/login`, without any limit on
the number of attempts. ADR 0012 recorded it as a `POINT OUVERT` that blocks
any deployment; this ADR settles it. Slice 9b limits the attempts before
slice 10.

Findings use the classification of ADR 0010 (`OBSERVE`, `DEDUIT`, `LIMITE`,
`POINT OUVERT`).

The login route is linked nowhere in the public interface, but this is not
a security measure and no requirement relies on it: the repository is
public, so the route is considered known to everyone.

## Decisions

### Scope of the counter

- One global counter for the whole application, not one per username or per
  address. Every counted failure, whatever the submitted username, takes a
  place in the same window: an unknown username counts exactly like the
  admin's.
- A scope per address is left to slice 13 (see open points).

### Threshold and window

- Fixed window anchored on the first counted failure. After `max-failures`
  counted failures in the window, the next attempt is refused until the
  window ends; then the counter starts again from zero.
- Configuration: a record of its own, `LoginLimitProperties`, prefix
  `portfolio.auth.login-limit`, registered in `SecurityConfig`:

  | Property | Variable | Default | Bounds |
  | --- | --- | --- | --- |
  | `max-failures` | `PORTFOLIO_AUTH_LOGIN_MAX_FAILURES` | 3 | 3 to 100 |
  | `window-minutes` | `PORTFOLIO_AUTH_LOGIN_WINDOW_MINUTES` | 15 | 1 to 60 |

- Below 3, a single typo locks the admin out; above 100, the limit no longer
  slows guessing.
- The defaults live in the record only. `application.yml` maps each variable
  with an empty default (`${…:}`), so an unset variable and a variable that
  is present but empty both arrive as an empty string, and the record
  replaces it with its default. A second copy of the defaults in the YAML
  could diverge from the record.
- The values are bound as strings and parsed in the record. A value out of
  bounds or not numeric stops the startup with a fixed message, for example
  `portfolio.auth.login-limit.max-failures must be an integer between 3 and
  100`, which never repeats the rejected value.
- The test configuration sets `max-failures: 100`: existing test
  classes send several 401 in one shared Spring context, and the default of 3
  would block them.

### What counts

- Every 401 `invalid_credentials` counts, a malformed body included (a field
  missing or longer than 72 bytes). A 403 CSRF, a 400 `invalid_request` and
  a refused attempt do not count.
- A successful login resets the counter.
- The limit is checked before the credentials, by `tryAcquire()`, which
  reserves the attempt in one atomic step. Order of the checks: CSRF, 400,
  limit, BCrypt. A blocked attempt therefore costs no BCrypt. Its fast 429 is
  accepted: it is the same for every username and password.
- `LoginAttemptLimiter` is a service called by `AdminAuthService`, which
  returns a `LoginOutcome` (`Success`, `InvalidCredentials`,
  `TooManyAttempts`), a sealed interface. `AuthController` switches over it
  exhaustively and answers 204, 401 or 429.

### Generic 429 with Retry-After

- While blocked, every attempt gets the same answer, the right password
  included: status 429, JSON body exactly `{"error":"too_many_attempts"}`,
  no `WWW-Authenticate`, no `Set-Cookie`. Neither the CSRF cookie (no
  rotation, as for the 401) nor the auth cookie is touched.
- `Retry-After` holds the fixed length of the window, in seconds, not the
  time left: a value counting down would reveal the state of the counter.
  For the same reason no `X-RateLimit-*` header is sent, and the first and
  the N-th 401 carry the same headers.
- The 429 carries the security headers of slice 8 like every other answer.
- A refused attempt does not extend the block: it ends with the window.

### Storage in memory, no dependency

- A class of the project, without a new library: an `int` counter, the start
  of the window and a block flag, held in the `LoginAttemptLimiter`
  singleton.

### Injectable clock

- The limiter reads the time from the `Clock` bean only (`Clock.systemUTC()`
  in production, from `JwtConfig`). Tests replace it with a mutable clock to
  reach the window boundaries without waiting.

### One synchronized lock

- `tryAcquire()` and `recordSuccess()` are `synchronized` on the limiter.
  Check and count are one step, so two concurrent attempts cannot both take
  the last place.
- The block flag `blockReported` is read and set inside `tryAcquire()`,
  under the same lock as the counter, so that two simultaneous refusals
  report the block once.

### Logs

- Exactly one WARN when attempts become blocked, at the first refused
  attempt, not at the N-th reserved place, which may still turn out a
  success. No WARN for the refusals that follow; one WARN for each new
  block. Fixed text from the configuration only:
  `Login attempts blocked: limit of 3 attempts per PT15M reached` with the
  defaults.
- No log line holds the submitted username, the admin username, the
  password, the CSRF token or the address, Spring Security and the
  application being at DEBUG included. No log line for each 429.
- Fix F1, a leak present since slice 9: at DEBUG,
  `DaoAuthenticationProvider` writes `Failed to find user '<username>'` for
  an unknown user, and that username may be a password typed in the wrong
  field. `application.yml` sets
  `org.springframework.security.authentication.dao.DaoAuthenticationProvider`
  to `INFO`, so the line is never written, whatever the level of
  `org.springframework.security`.
- A guard test starts the production configuration and checks that the
  effective level of `org.springframework.security` stays strictly above
  DEBUG.

### Frontend

- Amended in slice 11: a 429 on login gives `TooManyAttemptsError` and the
  fixed message "Trop de tentatives de connexion, réessayez plus tard".
  Slice 9b had left it under the generic error. The requirements and their
  tests are in `docs/slice11-requirements.md`.
- `Retry-After` is not read: it holds the length of the window, not the time
  left, so a countdown would be wrong.
- The button stays enabled, since a refused attempt does not extend the
  block. Nothing is retried automatically, and no new CSRF token is fetched,
  since the 429 leaves it valid.

## Consequences and limits

- `LIMITE`: the counter is in memory and starts again from zero at each
  restart.
- `LIMITE`: single instance only. Several instances would each hold their own
  counter.
- `LIMITE` (denial of service): with a global scope and a threshold of 3, a
  third party can block the admin with 3 requests and start again at each
  window. Only the dashboard is affected, not the public site. Remedy: wait
  for the end of the window, or restart the backend.
- `LIMITE`: a fixed anchored window allows a burst of about 2N attempts
  around a window boundary.
- `LIMITE` (concurrency): the uniqueness of the WARN under concurrent
  refusals has no test; it rests on the shared `synchronized` lock described
  above. The concurrency test of the counter depends on thread scheduling; a
  deterministic test proves the mutual exclusion of `tryAcquire()`, which
  makes check and count atomic, not the count itself.
- `LIMITE` (malformed body): a 401 for a malformed body runs no BCrypt and
  answers faster than a wrong password. This reveals the shape of the
  request, not the username. Recorded, not fixed.
- `LIMITE`: the security headers are global, so a mutation that removes one
  of them is not specific to the 429.
- `LIMITE`: a 403 CSRF has no possible mutation proving that it takes no
  attempt, as the controller is never reached.
- `LIMITE`: at DEBUG, Spring Security writes `RemoteIpAddress` on requests
  authenticated by cookie; the guard test only prevents the production
  configuration from enabling that level.

## Mutations

The requirements, their tests and the mutations observed red are recorded
in `docs/slice9b-requirements.md`, not copied here.

## Open points

- `POINT OUVERT` (slice 13): a scope per address behind the proxy, with an
  explicit trust in the forwarded headers such as `X-Forwarded-For`; review
  then the exclusion of the address from the logs.
