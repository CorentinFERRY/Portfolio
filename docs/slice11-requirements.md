# Slice 11 requirements traceability

Date: 2026-12-10
Slice: 11 (admin dashboard, projects tab)

## Rule

Every row names at least one executable test, as file and test name. Test
counts come from the Vitest output. No commit hash is recorded here, and no
tracked document refers to an untracked file.

The Mutation column lists only mutations that were observed red. Each one was
made after the commits it targets, on a clean tree, as a single change to one
file, except MF18, a double mutation across two files, announced as such.
Only the named files were run, with `npm test -- <files>`. The cause was read
in the Vitest output, then the mutated files were restored with
`git restore --worktree` and `git diff` was empty again. `DEDUIT` has the
meaning given in ADR 0010.

## Group 1: frontend debts

Decisions are in the frontend sections of
`docs/decisions/0012-admin-authentication.md` (timeouts, shared fake) and
`docs/decisions/0013-login-rate-limiting.md` (429).

### Counts

| File | Tests |
| --- | --- |
| `fakeXhr.spec.ts` (added) | 4 |
| `projects-timeout.spec.ts` (added) | 1 |
| `auth.spec.ts` | 43 (7 added) |
| `LoginForm.spec.ts` | 23 (4 added) |
| `projects.spec.ts` | 9 (1 assertion made stricter) |

Whole frontend suite (`npm test`): `Test Files  11 passed (11)`,
`Tests  117 passed (117)`. The delta is 16 tests over the 101 of the suite
before this slice.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R1 | Each auth request is given up at 10 s, not before, with `AuthUnavailableError` | `auth.spec.ts`, "gives up on a silent csrf at 10 s, not before", and the same for login, logout and me (4 cases) | MF5: `after 10 000 ms: expected 'pending' to be 'rejected'`; MF6: `after 9 999 ms: expected 'rejected' to be 'pending'` | Proven |
| R2 | A silent backend does not leave the login button disabled | `LoginForm.spec.ts`, "enables the button again when the backend never answers" | MF5, MF14: `button once the login has timed out: expected { type: 'submit', disabled: '' } to not have property "disabled"` | Proven |
| R3 | A successful login stays a success when the csrf fetch that follows never answers | `auth.spec.ts`, "resolves when the login succeeds but the next csrf fetch never answers" | MF5: `expected 'pending' to be 'resolved'`; MF16: `expected 'rejected' to be 'resolved'` | Proven, behaviour change |
| R4 | The project list is given up at 20 s, not before, with `ProjectsUnavailableError` | `projects-timeout.spec.ts`, "gives up on a silent backend at 20 s, not before"; `projects.spec.ts`, "requests GET /api/projects with a relative url" | MF7: `after 20 000 ms: expected 'pending' to be 'rejected'`; MF8: `after 19 999 ms: expected 'rejected' to be 'pending'`; both: `expected "vi.fn()" to be called with arguments: [ '/api/projects', { timeout: 20000 } ]` | Proven, with the limit R4 |
| R5 | A 429 on login gives `TooManyAttemptsError`, and no new csrf token is fetched | `auth.spec.ts`, "rejects a 429 with TooManyAttemptsError and keeps the token" | MF9: `expected 'AuthUnavailableError' to be 'TooManyAttemptsError'`; MF12: one `GET /api/auth/csrf` too many | Proven |
| R6 | On login, 400, 403, 500, 503, a network error and a timeout stay `AuthUnavailableError` | `auth.spec.ts`, login, "rejects with the generic error on ..." (5 cases); the login case of R1 | MF10: `expected TooManyAttemptsError … to be an instance of AuthUnavailableError` | Proven |
| R7 | `TooManyAttemptsError` keeps no server detail and no credential | `auth.spec.ts`, "keeps no server detail and no credential in TooManyAttemptsError" | MF11: `expected AxiosError … to be undefined` (`cause`); MF18a, MF18: the serialized error `not to contain 'SECRET_SERVER_DETAIL'` | Proven |
| R8 | On a 429 the form shows a dedicated fixed message, never the server text | `LoginForm.spec.ts`, "shows the dedicated message on TooManyAttemptsError" and "shows the blocked message, never the server text, on a 429" | MF9, MF13: the generic message instead of the dedicated one; MF18: the rendered form `not to contain 'SECRET_SERVER_DETAIL'`, the exact message staying green | Proven |
| R9 | The button is enabled again after a 429 | `LoginForm.spec.ts`, "enables the button again after TooManyAttemptsError" | MF14: `expected { type: 'submit', disabled: '' } to not have property "disabled"` | Proven |
| R10 | The shared fake answers with the handler in place when the request was sent | `fakeXhr.spec.ts`, "answers with the handler in place when the request was sent" | MF1: `expected 500 to be 204` | Proven |
| R11 | A request left pending fails its own test, with a message that names its method and URL, never its body | `fakeXhr.spec.ts`, "fails the teardown when a request is still pending" | MF2: `teardown error: expected undefined to be an instance of Error`; MF17: `a body may hold credentials: expected … not to contain 'SECRET_REQUEST_BODY'` | Proven |
| R12 | A teardown that fails still restores `XMLHttpRequest` and drops the late answers | `fakeXhr.spec.ts`, "restores XMLHttpRequest and drops late answers even when the teardown fails" | MF3: `XMLHttpRequest is restored: expected false to be true` | Proven, with the note R12 |
| R13 | The fake times out only a request that set a timeout | `fakeXhr.spec.ts`, "times out a silent request only when a timeout is set" | MF4: `request without a timeout: expected { answered: +0, timedOut: 1, …(1) } to match object …` | Proven |
| R14 | The CSRF header is still checked through the shared fake | `auth.spec.ts`, login, "sends X-XSRF-TOKEN from the __Host-XSRF-TOKEN cookie, not from XSRF-TOKEN"; logout, "fetches a csrf token, posts with X-XSRF-TOKEN, then fetches a new token" | MF15: `expected 'wrong-cookie' to be 'token-1'`; `expected undefined to be 'token-1'` | Non-regression, existing tests |

### Mutations

| # | Edit | Files run | Red |
| --- | --- | --- | --- |
| MF1 | `fakeXhr.ts`: handler read when answering | `fakeXhr.spec.ts` | 1 of 4: R10 |
| MF2 | `fakeXhr.ts`: check of the pending requests removed | the same | 1 of 4: R11 |
| MF3 | `fakeXhr.ts`: cleanup moved after the throw | the same | 1 of 4: R12 |
| MF4 | `fakeXhr.ts`: a request without a timeout expires after 1 s | the same | 1 of 4: R13 |
| MF5 | `auth.ts`: `timeout` removed | `auth.spec.ts`, `LoginForm.spec.ts` | 6 of 66: R1 (4), R2, R3 |
| MF6 | `auth.ts`: timeout of 5 s | the same 2 | 4 of 66: R1 (4) |
| MF7 | `projects.ts`: `timeout` removed | `projects.spec.ts`, `projects-timeout.spec.ts` | 2 of 10: R4 (2) |
| MF8 | `projects.ts`: timeout of 10 s, shorter than the wait of the backend | the same 2 | 2 of 10: R4 (2) |
| MF9 | `auth.ts`: 429 branch removed | `auth.spec.ts`, `LoginForm.spec.ts` | 3 of 66: R5, R7, R8 (end to end) |
| MF10 | `auth.ts`: every failure other than a 401 gives `TooManyAttemptsError` | the same 2 | 8 of 66: R6 (6), R2, and "never renders the server text of a 401 or a 500" |
| MF11 | `auth.ts`: `TooManyAttemptsError` keeps the axios error as `cause` | the same 2 | 1 of 66: R7 |
| MF12 | `auth.ts`: a csrf token is fetched after a 429 | the same 2 | 1 of 66: R5 |
| MF13 | `LoginForm.vue`: 429 case removed | `LoginForm.spec.ts` | 2 of 23: R8 (2) |
| MF14 | `LoginForm.vue`: `pending` reset only after a success | the same | 7 of 23: R9 and the same test for the 2 other errors, R2, and the 3 tests that submit again after an error |
| MF15 | `auth.ts`: `xsrfCookieName` removed | `auth.spec.ts` | 2 of 43: R14 (2) |
| MF16 | `auth.ts`: `try/catch` of `refreshCsrfAfterRotation` removed | `auth.spec.ts`, `LoginForm.spec.ts` | 3 of 66: R3, and "resolves when the login succeeds but the next csrf fetch fails" with its logout twin |
| MF17 | `fakeXhr.ts`: request body added to the teardown message | `fakeXhr.spec.ts` | 1 of 4: R11 |
| MF18a | `auth.ts`: `TooManyAttemptsError` keeps the body of the answer | `auth.spec.ts`, `LoginForm.spec.ts` | 1 of 66: R7 |
| MF18b | `LoginForm.vue`: such a body is rendered next to the fixed message | the same 2 | 0 of 66, as intended |
| MF18 | Double mutation: MF18a and MF18b together | the same 2 | 2 of 66: R7, R8 (end to end) |

No mutation survived, except MF18b, as intended: two defences overlap. The
service keeps nothing of the answer, and the form renders only its own
constants. MF18a alone shows that the form does not render what the error
holds, MF18b alone that the error holds nothing to render; only both together
bring the server text to the page.

### Notes and limits

- Behaviour change (R3): a login whose last csrf fetch never answered stayed
  pending for ever; it now succeeds once that fetch has timed out. A fetch
  that failed was already ignored.
- Stricter assertion (R4): "requests GET /api/projects with a relative url"
  now also requires `{ timeout: 20_000 }`. No other existing assertion was
  changed; `auth.spec.ts` and `LoginForm.spec.ts` only changed their setup to
  use the shared fake.
- Note R12: MF3 stops the test at its first check. The second one, on the
  late answers, was seen red on the former fake, before it was fixed:
  `answers after the teardown: expected 1 to be +0`.
- `LIMITE` (R4): no test runs the limit of the frontend and the one of the
  backend together; the margin between them is described in ADR 0012.
