# Slice 11 requirements traceability

Date: 2026-12-10
Slice: 11 (admin dashboard, projects tab)

## Rule

Every row names at least one executable test, as file and test name. Test
counts come from the Vitest output. No commit hash is recorded here, and no
tracked document refers to an untracked file.

The Mutation column lists only mutations that were observed red. Each one was
made after the commits it targets, on a clean tree, as a single change to one
file, except MF18, MF33 and MF46, double mutations across two files, announced
as such. In group 1 only the named files were run, with
`npm test -- <files>`; in group 2 the whole suite was run, with `npm test`,
except for MF20. The cause was read in the Vitest output, then the mutated
files were restored with `git restore --worktree` and `git diff` was empty
again. `DEDUIT` has the meaning given in ADR 0010.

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

## Group 2: router, admin guard and logout

Decisions are in `docs/decisions/0015-frontend-router.md`.

### Counts

| File | Tests |
| --- | --- |
| `main.spec.ts` (added) | 1 |
| `router.spec.ts` (added) | 4 |
| `AdminView.spec.ts` (added) | 15 |
| `LoginView.spec.ts` (added) | 12 |
| `LogoutButton.spec.ts` (added) | 5 |
| `logout.spec.ts` (added) | 7 |
| `App.spec.ts` | 2 (setup changed, assertions unchanged) |

Whole frontend suite (`npm test`): `Test Files  17 passed (17)`,
`Tests  161 passed (161)`. The delta is 44 tests over the 117 of group 1.

`LogoutButton.spec.ts` mocks the auth service. `AdminView.spec.ts`,
`LoginView.spec.ts` and `logout.spec.ts` run the real application, router,
auth service and axios against the shared fake `XMLHttpRequest`.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R15 | The application starts on the path of the URL, without a hash | `main.spec.ts`, "starts on the path of the url, not on a hash" | MF19: `expected 'Portfolio' to be 'Page introuvable'`; MF57: `nodes left by the app` | Proven, with the limit R15 |
| R16 | `/` shows the projects without any auth request | `router.spec.ts`, "shows the projects at / without any auth request"; `App.spec.ts`, "renders the portfolio heading" and "mounts the project list" | MF20: `expected [ 'GET /api/auth/me', …(1) ] to deeply equal [ 'GET /api/projects' ]`; MF55: `expected 'Portfolio' to contain 'Aucun projet publié pour le moment.'`, and `expected false to be true`; MF56: `expected 'Accueil' to be 'Portfolio'` | Proven, with the limits R16 |
| R17 | An unknown route shows the not found page and a link to the home page, without a redirect | `router.spec.ts`, "shows the not found page at ... without redirecting" (2 cases) and "leads home from the not found page" | MF21: `expected { path: '/', heading: 'Portfolio' } to deeply equal { path: '/inconnue', …(1) }`; MF22: a path under `/admin` instead of `/` | Proven |
| R18 | `/admin` shows its content only after a 200 from `GET /api/auth/me` | `AdminView.spec.ts`, "shows neither the dashboard nor the login form before the answer" and "opens on a 200, after a single call" | MF23: the dashboard instead of the waiting text; MF24: `expected { url: '/admin', shows: [ 'retry' ] } to deeply equal { url: '/admin', …(1) }`; MF30: `expected [] to deeply equal [ 'GET /api/auth/me' ]` | Proven |
| R19 | A 401 leads to `/admin/login`, without any parameter | `AdminView.spec.ts`, "leads to the login page on a 401, without any parameter" | MF25: `expected { url: '/admin', …(1) } to deeply equal { url: '/admin/login', …(1) }`; MF26: a `redirect` parameter in the URL | Proven |
| R20 | Any other failure shows an error with a retry button, neither the content nor the login form | `AdminView.spec.ts`, "shows a fixed error and a retry button on ..." (5 cases) and "shows the same error when the backend is silent for 10 s, not before" | MF27: `expected { url: '/admin/login', …(1) } to deeply equal { url: '/admin', shows: [ 'retry' ] }`; MF28: the dashboard instead of the error; MF49: `Unable to get [role="alert"]` | Proven |
| R21 | The retry button asks again, and the same rules apply to the new answer | `AdminView.spec.ts`, "opens when a retry gets a 200", "leads to the login page when a retry gets a 401" and "can be retried again when a retry fails" | MF29: `expected { url: '/admin', shows: [ 'retry' ] } to deeply equal { url: '/admin/login', …(1) }` | Proven |
| R22 | The session is checked at each entry in `/admin`, even after a login | `AdminView.spec.ts`, "asks again at each entry, whatever the previous answer"; `LoginView.spec.ts`, "leads to /admin after a login, where the session is checked again" | MF30: `second entry: expected { url: '/admin', …(1) } to deeply equal { url: '/admin/login', …(1) }`, and one `GET /api/auth/me` missing after the login | Proven |
| R23 | A late answer does not move a visitor who has left the page | `AdminView.spec.ts`, "does not move the visitor who left before a 401"; `LoginView.spec.ts`, "does not move the visitor who left before a 200" | MF31: `expected { url: '/admin/login', …(2) } to deeply equal { url: '/', shows: [ 'home' ], …(1) }`; MF40: the same with `/admin` | Proven, with the limit R23 |
| R24 | `/admin/login` leads to `/admin` on a 200 without ever showing the form, and shows the form on any other answer | `LoginView.spec.ts`, "shows the form on a 401, not before the answer", "shows the form on ..." (2 cases), "shows the form when the backend is silent for 10 s, not before" and "leads to /admin when already signed in, without ever showing the form" | MF34: the form shown before the answer; MF35, MF50: the waiting text instead of the form; MF36: `expected { url: '/admin/login', …(2) } to deeply equal { url: '/admin', …(2) }` | Proven |
| R25 | A successful login leads to `/admin` | `LoginView.spec.ts`, "leads to /admin after a login, where the session is checked again" | MF37: the home page instead of `/admin` | Proven |
| R26 | No `redirect` parameter is read | `LoginView.spec.ts`, "leads to /admin after a login, whatever the redirect parameter (...)" (3 cases) and "leads to /admin when already signed in, whatever the redirect parameter" | MF38a: `expected { url: '//evil.example/', …(1) } to deeply equal { url: '/admin', …(1) }`; MF38b: the same on the other path; MF58: `parameter of the login url: expected {} to deeply equal { redirect: 'https://evil.example/' }` | Proven |
| R27 | The back button leads to the page before the admin pages, without a loop | `AdminView.spec.ts`, "is not left in the history by a 401, so that back leads home"; `LoginView.spec.ts`, "is not left in the history by a login, so that back leads home"; `logout.spec.ts`, "does not leave /admin in the history, so that back leads home" | MF32: `after back: expected { url: '/admin', shows: [ 'retry' ] } to deeply equal { url: '/', shows: [ 'home' ] }`; MF39: the same with `/admin/login` | Proven |
| R28 | A successful logout leads to `/admin/login` | `LogoutButton.spec.ts`, "signs out once, then emits loggedOut without any message"; `logout.spec.ts`, "leads to the login page once signed out" | MF41: `expected { calls: +0, emitted: 1, alerts: +0 } to deeply equal { calls: 1, emitted: 1, alerts: +0 }`; MF48, MF51: `expected { url: '/admin', …(2) } to deeply equal { url: '/admin/login', …(2) }`; MF52: `alerts: 1` | Proven |
| R29 | A failed logout stays on `/admin`, with a message and an enabled button, and a new attempt clears the message | `LogoutButton.spec.ts`, "shows a fixed message, never the error text, and can be used again on a failure" and "clears the message as soon as a new attempt starts"; `logout.spec.ts`, "stays on /admin with a fixed message on ..." (4 cases) and "stays on /admin with the same message when the backend is silent for 10 s" | MF42: `expected { url: '/admin/login', …(2) } to deeply equal { url: '/admin', …(2) }`; MF43: the button still disabled; MF47: `during the new attempt: expected [ DOMWrapper{ …(3) } ] to have a length of +0 but got 1`; MF54: `Unable to get [role="alert"]` | Proven, with the limit R29 |
| R30 | Only one logout runs at a time | `LogoutButton.spec.ts`, "disables the button while the logout is pending" and "signs out once when clicked twice before the next render" | MF44: `expected "vi.fn()" to be called 1 times, but got 2 times`; MF45: `expected { type: 'button' } to have property "disabled"` | Proven |
| R31 | Session and logout errors show fixed messages, never the text of the error or of the server | The tests of R20; `LogoutButton.spec.ts`, "shows a fixed message, never the error text, and can be used again on a failure"; the 5 tests of `logout.spec.ts` listed in R29 | MF33a: `expected 'Authentication is unavailable' to be 'Impossible de vérifier la session pou…'`; MF33, MF46: the page `not to contain 'SECRET_SERVER_DETAIL'`; MF46a: `not to contain 'SECRET_ERROR_DETAIL'`; MF53: another text instead of the fixed message | Proven, with the limit R31 |

### Mutations

A test that proves two requirements is counted once: under R25 rather than
R22, and under R20 or R29 rather than R31.

| # | Edit | Files run | Red |
| --- | --- | --- | --- |
| MF19 | `router/index.ts`: `createWebHashHistory` by default | whole suite | 1 of 161: R15 |
| MF20 | `App.vue`: `me()` called at startup | `router.spec.ts`, R16 test only | 1 of 1: R16 |
| MF21 | `router/index.ts`: unknown route redirected to `/` | whole suite | 4 of 161: R15, R17 (3) |
| MF22 | `NotFoundView.vue`: link to `/admin` | whole suite | 1 of 161: R17 |
| MF23 | `AdminView.vue`: content shown before the answer | whole suite | 2 of 161: R18, R20 |
| MF24 | `AdminView.vue`: a 200 handled as an error | whole suite | 17 of 161: R18, R21, R22, R24, R25, R26 (4), R27 (2), R28, R29 (5) |
| MF25 | `AdminView.vue`: a 401 opens the page | whole suite | 4 of 161: R19, R21, R22, R27 |
| MF26 | `AdminView.vue`: `?redirect=/admin` added to the login URL | whole suite | 6 of 161: R19, R21, R22, R27 (2), R28 |
| MF27 | `AdminView.vue`: an error leads to the login page | whole suite | 9 of 161: R20 (6), R21 (3) |
| MF28 | `AdminView.vue`: an error opens the page | whole suite | 9 of 161: R20 (6), R21 (3) |
| MF29 | `AdminView.vue`: retry button without effect | whole suite | 3 of 161: R21 (3) |
| MF30 | `AdminView.vue`: a 200 cached in the module | whole suite | 21 of 161: R18, R19, R20 (6), R21 (3), R22, R23, R25, R27 (2), R29 (5) |
| MF31 | `AdminView.vue`: check of the departure removed | whole suite | 1 of 161: R23 |
| MF32 | `AdminView.vue`: `push` instead of `replace` | whole suite | 2 of 161: R27 (2) |
| MF33a | `AdminView.vue`: `error.message` rendered instead of the fixed message | whole suite | 6 of 161: R20 (6), by the exact message |
| MF33b | `auth.ts`: the error of `me()` keeps the body of the answer | whole suite | 4 of 161: `auth.spec.ts`, me, "rejects with the generic error on ..." (403, 500, 503, 200 with a string body) |
| MF33 | Double mutation: MF33a and MF33b together | whole suite | 10 of 161: the 4 of MF33b, R20 (6), of which 4 by the witness |
| MF34 | `LoginView.vue`: form shown at once | whole suite | 3 of 161: R24 (3) |
| MF35 | `LoginView.vue`: no form on an error | whole suite | 3 of 161: R24 (3) |
| MF36 | `LoginView.vue`: form shown on a 200 | whole suite | 2 of 161: R24, R26 |
| MF37 | `LoginView.vue`: `/` as the target | whole suite | 7 of 161: R24, R25, R26 (4), R27 |
| MF38a | `LoginView.vue`: `redirect` read after a login | whole suite | 3 of 161: R26 (3) |
| MF38b | `LoginView.vue`: `redirect` read when already signed in | whole suite | 1 of 161: R26 |
| MF39 | `LoginView.vue`: `push` instead of `replace` | whole suite | 1 of 161: R27 |
| MF40 | `LoginView.vue`: check of the departure removed | whole suite | 1 of 161: R23 |
| MF41 | `LogoutButton.vue`: `logout()` not called | whole suite | 11 of 161: R28 (2), R29 (7), R30 (2) |
| MF42 | `LogoutButton.vue`: `loggedOut` emitted on a failure too | whole suite | 6 of 161: R29 (6) |
| MF43 | `LogoutButton.vue`: `pending` kept after a failure | whole suite | 7 of 161: R29 (7) |
| MF44 | `LogoutButton.vue`: guard against a second call removed | whole suite | 1 of 161: R30 |
| MF45 | `LogoutButton.vue`: `:disabled` removed | whole suite | 2 of 161: R29, R30 |
| MF46a | `LogoutButton.vue`: `error.message` rendered instead of the fixed message | whole suite | 6 of 161: R29 (6), of which 1 by the witness of the mocked error |
| MF46b | `auth.ts`: the errors of `fetchCsrf()` and `logout()` keep the body of the answer | whole suite | 6 of 161: `auth.spec.ts`, fetchCsrf and logout, "rejects with the generic error on ..." (403, 500, 503 for each) |
| MF46 | Double mutation: MF46a and MF46b together | whole suite | 12 of 161: the 6 of MF46b, R29 (6), of which 3 by the witness of the server and 1 by the one of the mocked error |
| MF47 | `LogoutButton.vue`: message not cleared by a new attempt | whole suite | 1 of 161: R29 |
| MF48 | `AdminView.vue`: `loggedOut` ignored | whole suite | 2 of 161: R27, R28 |
| MF49 | `AdminView.vue`: `role="alert"` removed | whole suite | 6 of 161: R20 (6) |
| MF50 | `LoginView.vue`: form never shown | whole suite | 15 of 161: R19, R21, R22, R24 (4), R25, R26 (3), R27 (3), R28 |
| MF51 | `LogoutButton.vue`: `loggedOut` never emitted | whole suite | 3 of 161: R27, R28 (2) |
| MF52 | `LogoutButton.vue`: message always shown | whole suite | 2 of 161: R28, R29 |
| MF53 | `LogoutButton.vue`: fixed message changed | whole suite | 6 of 161: R29 (6) |
| MF54 | `LogoutButton.vue`: `role="alert"` removed | whole suite | 7 of 161: R29 (7) |
| MF55 | `HomeView.vue`: `ProjectList` removed | whole suite | 2 of 161: R16 (2) |
| MF56 | `HomeView.vue`: heading changed | whole suite | 7 of 161: R16, R17, R23 (2), R27 (3) |
| MF57 | `main.spec.ts`: unmount removed from the cleanup | whole suite | 1 of 161: R15, in its cleanup |
| MF58 | `LoginView.spec.ts`: `redirect` removed from the URL built by the test | whole suite | 4 of 161: R26 (4) |

No mutation survived. As in group 1, two defences overlap for R31: the
service keeps nothing of the answer, and the page renders only its own
constants. Under MF33b and MF46b alone, every test of the views and of the
button stays green; under MF33a and MF46a alone, no server text reaches the
page. Only the double mutations MF33 and MF46 bring it there, and the witness
catches it.

MF57 and MF58 mutate the tests themselves. They prove that the cleanup check
of `main.spec.ts` and the preconditions of R26 can fail.

### Notes and limits

- `LIMITE` (R15): the direct load of `/admin` in a real browser is not tested,
  see ADR 0015.
- `LIMITE` (R16): MF20 was run on its target test only. `App.spec.ts` and
  `main.spec.ts` do not install the fake `XMLHttpRequest`, so on the whole
  suite the added call would have tried a real request.
- `LIMITE` (R16): the last assertion of "mounts the project list" in
  `App.spec.ts`, on `<project-list-stub`, was never seen red. Without
  `ProjectList`, the assertion before it fails first (MF55). It mostly checks
  that the test stubs the component.
- `LIMITE` (R23): leaving the page while a login is pending is not tested, see
  ADR 0015.
- `LIMITE` (R29): a logout that timed out may have been processed by the
  backend, see ADR 0015.
- `LIMITE` (R31): in the network error cases of R20 and R29, the assertion on
  the witness cannot fail: there is no answer, so no server text to find. The
  exact message covers these cases (MF33a, MF46a).
- Every other assertion of the 7 files listed above was seen red under at
  least one mutation.
- Existing test changed: `App.spec.ts` now mounts the application with its
  router. Its 3 assertions are unchanged.
