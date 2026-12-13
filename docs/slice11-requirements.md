# Slice 11 requirements traceability

Date: 2026-12-10
Slice: 11 (admin dashboard, projects tab)

## Rule

Every row names at least one executable test, as file and test name. Test
counts come from the Vitest output. No commit hash is recorded here, and no
tracked document refers to an untracked file.

The Mutation column lists only mutations that were observed red. Each one was
made after the commits it targets, on a clean tree, as a single change to one
file, except MF18, MF33, MF46, MF122, MF208 and MF209, double mutations
across two files, announced as such, and MF218b, MF221 and MF222 of group 5,
one change spread over two files. In group 1 only the named files were run,
with `npm test -- <files>`; in groups 2 to 5 the whole suite was run, with
`npm test`, except for MF20 in group 2, replayed on the whole suite in
group 5. The cause was read in the Vitest output, then the
mutated files were restored with `git restore --worktree` and `git diff` was
empty again. `DEDUIT` has the meaning given in ADR 0010.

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

- `LIMITE` (R15): the direct load of `/admin` in a real browser is not tested
  automatically, see ADR 0015. Checked by hand in group 5, signed in and
  signed out (manual checks 2 to 4).
- Lifted in group 5 (R70): MF20 was run on its target test only, because
  `App.spec.ts` and `main.spec.ts` did not install the fake `XMLHttpRequest`.
  Both install it now, and MF20 was replayed on the whole suite without any
  real request.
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

## Group 3: admin repository service

Decisions are in `docs/decisions/0016-admin-repository-service.md`.

### Counts

| File | Tests |
| --- | --- |
| `adminRepositories.spec.ts` (added) | 23 |
| `repositorySelection.spec.ts` (added) | 32 |

Whole frontend suite (`npm test`): `Test Files  19 passed (19)`,
`Tests  216 passed (216)`. The delta is 55 tests over the 161 of group 2. No
existing test was changed.

Both files run the real service and the real axios against the shared fake
`XMLHttpRequest`. `repositorySelection.spec.ts` loads the service again before
each test, so that no shared csrf fetch goes from one test to the next. The
helpers of both files are in `serviceErrors.ts`.

### Requirements and observed mutations

"Change" means the `PUT` or the `DELETE` of a selection. R32 to R38 are proven
by `adminRepositories.spec.ts`, R39 to R50 by `repositorySelection.spec.ts`.

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R32 | The list comes from `GET /api/admin/repositories`, a relative URL, without a body, and keeps the order of the backend, null fields and the empty list included | "sends GET /api/admin/repositories with a relative url and no body", "returns the repositories in order, null fields included" and "returns an empty list" | MF109: `expected [ 'GET /api/admin/repository' ] to deeply equal [ 'GET /api/admin/repositories' ]`; MF110: `expected {} to be null`; MF112: the list in the reverse order; MF71, MF72: `promise rejected "AdminUnavailableError…" instead of resolving` | Proven |
| R33 | Each repository is returned with exactly six fields, whatever the backend adds | "returns only the six fields of each repository" | MF73: `expected [ { id: 1, name: 'one', …(5) }, …(1) ] to strictly equal [ { id: 1, name: 'one', …(4) }, …(1) ]` | Proven |
| R34 | A 401 on the list gives `SessionExpiredError` | "rejects a 401 with SessionExpiredError" | MF61: `expected AdminUnavailableError … to be an instance of SessionExpiredError` | Proven |
| R35 | On the list, 403, 500, 502, 503 and a network error give `AdminUnavailableError` | "rejects with AdminUnavailableError on ..." (5 cases) | MF111: `expected UnknownOutcomeError … to be an instance of AdminUnavailableError` | Proven |
| R36 | A 200 whose body is not a list of valid repositories gives `AdminUnavailableError`; one invalid entry rejects the whole list | "rejects with AdminUnavailableError on a 200 with ..." (12 cases) | MF62, MF63: a `TypeError` instead of `AdminUnavailableError`; MF64 to MF70, MF72: `expected a rejection` | Proven |
| R37 | The list is given up at 20 s, not before, with `AdminUnavailableError` | "gives up on a silent list at 20 s, not before" | MF59: `after 20 000 ms: expected 'pending' to be 'rejected'`; MF60: `after 19 999 ms: expected 'rejected' to be 'pending'`; MF109: `the silent request is sent`; MF111: the wrong type | Proven |
| R38 | The errors of the list keep nothing of the server: fixed message, no `cause`, no property other than `name` | The tests of R34 to R37 | MF74 to MF76: the message `not to contain 'SECRET_SERVER_DETAIL'`; MF113, MF114: `expected 'kept' to be undefined`; MF117, MF118: `expected [ 'name', 'kept' ] to deeply equal [ 'name' ]` | Proven, with the limit R38 and R49 |
| R39 | A change fetches a csrf token, then sends one request, without a body | "fetches a csrf token, then sends ... without a body" (2 cases) | MF78: the csrf fetch missing; MF79: `expected {} to be null`; MF80: one `GET /api/auth/csrf` too many; MF95: the other method | Proven |
| R40 | The `X-XSRF-TOKEN` header of a change comes from the `__Host-XSRF-TOKEN` cookie, not from `XSRF-TOKEN` | "sends X-XSRF-TOKEN on ... from the __Host-XSRF-TOKEN cookie, not from XSRF-TOKEN" (2 cases) | MF77: `expected 'wrong-cookie' to be 'token-1'`; MF78: `expected undefined to be 'token-1'` | Proven, with the limit R40 |
| R41 | An invalid id gives `AdminUnavailableError` and sends nothing, not even the csrf fetch | "sends nothing at all for ..." (`PUT` 1.5, `DELETE` NaN) | MF83a: `requests sent: expected [ 'GET /api/auth/csrf', …(1) ] to deeply equal []`; MF83b: the same with the csrf fetch alone; MF108: the wrong type | Proven |
| R42 | When the csrf fetch fails, the change is not sent and gives `AdminUnavailableError` | "does not send ... when the csrf fetch fails" (2 cases) | MF107: `expected [ 'GET /api/auth/csrf', …(1) ] to deeply equal [ 'GET /api/auth/csrf' ]`, the type being right; MF81: `expected a rejection`; MF82: `expected UnknownOutcomeError … to be an instance of AdminUnavailableError` | Proven |
| R43 | A 401 on a change gives `SessionExpiredError` | "rejects a 401 on ... with SessionExpiredError" (2 cases) | MF84: `expected UnknownOutcomeError … to be an instance of SessionExpiredError` | Proven |
| R44 | A 403 on a change gives `RequestForbiddenError`, and the change is not sent again | "rejects a 403 on ... with RequestForbiddenError" (2 cases) | MF85: `expected UnknownOutcomeError … to be an instance of RequestForbiddenError`; MF86: one change too many | Proven |
| R45 | The code `repository_not_found` gives `RepositoryNotFoundError` | "rejects repository_not_found on PUT with RepositoryNotFoundError" | MF88: `expected UnknownOutcomeError … to be an instance of RepositoryNotFoundError` | Proven |
| R46 | The codes `invalid_request`, `github_error` and `github_unavailable` give `AdminUnavailableError`: the change was not applied | "rejects with AdminUnavailableError on ..." (`PUT` 400, 502 and 503, `DELETE` 400) | MF89 to MF91: `expected UnknownOutcomeError … to be an instance of AdminUnavailableError` | Proven |
| R47 | Any other answer to a change, a 200 and a network error included, gives `UnknownOutcomeError`, and the change is not sent again | "rejects ... with UnknownOutcomeError on ..." (500, 502 and 404 without a known code, 200, network error, for each method: 10 cases) | MF87: `expected RepositoryNotFoundError … to be an instance of UnknownOutcomeError`; MF92: the same with `AdminUnavailableError`; MF93: `expected a rejection`; MF94: one change too many | Proven |
| R48 | A silent change is given up at 20 s, not before, with `UnknownOutcomeError` | "gives up on a silent ... at 20 s, not before" (2 cases) | MF59: `after 20 000 ms: expected 'pending' to be 'rejected'`; MF60: `after 19 999 ms: expected 'rejected' to be 'pending'`; MF92: the wrong type | Proven |
| R49 | The errors of a change keep nothing of the server, as in R38 | The tests of R41 to R48 | MF96 to MF100, MF122: the message `not to contain 'SECRET_SERVER_DETAIL'`; MF101: `expected AxiosError … to be undefined`; MF102: `expected [ 'name', 'code' ] to deeply equal [ 'name' ]`; MF113 to MF121: `cause` or a property kept | Proven, with the limit R38 and R49 |
| R50 | Simultaneous changes share one csrf fetch; its failure rejects them all, and a later change fetches again, after a success or a failure | "sends two simultaneous changes after a single csrf fetch", "rejects both changes when the shared fetch fails, then fetches again" and "fetches again for a later change" | MF103: one `GET /api/auth/csrf` too many; MF104, MF105: `requests once a new change is made: expected [ 'GET /api/auth/csrf' ] to deeply equal [ 'GET /api/auth/csrf', …(2) ]`; MF106: `errors of the PUT and of the DELETE` | Proven, with the limit R50 |

### Mutations

Every mutation ran the whole suite of 216 tests. The edits are in
`adminRepositories.ts`, unless another file is named. A red is counted under
the requirement whose assertion failed: a test of R43 that fails because the
error keeps the server text counts for R49. "Pending" counts the secondary
errors `requests still pending at the end of the test`, raised by the teardown
of a test that is already red.

| # | Edit | Red |
| --- | --- | --- |
| MF59 | `timeout` removed | 3: R37, R48 (2); 3 pending |
| MF60 | Timeout of 10 s | 3: R37, R48 (2) |
| MF61 | List: 401 branch removed | 1: R34 |
| MF62 | List: `Array.isArray` removed | 2: R36 (2) |
| MF63 | List: check of a null entry removed | 1: R36 |
| MF64 | `isSafeInteger` replaced by `isInteger` | 1: R36 |
| MF65 | `> 0` removed from the id check | 1: R36 |
| MF66 | Check of `name` removed | 1: R36 |
| MF67 | Check of `description` removed | 1: R36 |
| MF68 | Check of `language` removed | 1: R36 |
| MF69 | Check of `pushedAt` removed | 1: R36 |
| MF70 | Check of `selected` removed | 1: R36 |
| MF71 | `null` refused in the nullable fields | 3: R32 (2), R33 |
| MF72 | `every` replaced by `some` | 3: R32, R36 (2) |
| MF73 | List: received objects returned as they are | 1: R33 |
| MF74 | List: body of a failed answer in the message | 4: R38 |
| MF75 | List: body of an invalid 200 in the message | 12: R38 |
| MF76 | List: body of a 401 in the message | 1: R38 |
| MF77 | `CSRF_SETTINGS` removed | 2: R40 (2) |
| MF78 | csrf fetch removed | 30: R39 (2), R40 (2), R42 (2), R43 (2), R44 (2), R45, R46 (4), R47 (10), R48 (2), R50 (3); 3 pending |
| MF79 | Change: body `{}` sent | 2: R39 (2) |
| MF80 | csrf token fetched again after a success | 5: R39 (2), R50 (3) |
| MF81 | Failure of the csrf fetch ignored | 3: R42 (2), R50; 1 pending |
| MF82 | Failure of the csrf fetch gives `UnknownOutcomeError` | 3: R42 (2), R50 |
| MF83a | Id guard removed | 2: R41 (2), the csrf fetch and the change are sent |
| MF83b | Id guard moved after the csrf fetch | 2: R41 (2), the csrf fetch alone is sent |
| MF84 | Change: 401 branch removed | 2: R43 (2) |
| MF85 | Change: 403 branch removed | 2: R44 (2) |
| MF86 | Change sent again after a 403 | 2: R44 (2) |
| MF87 | `repository_not_found` recognized by the status 404 | 2: R47 (2) |
| MF88 | `repository_not_found` branch removed | 1: R45 |
| MF89 | `invalid_request` removed from the codes | 2: R46 (2) |
| MF90 | `github_error` removed from the codes | 1: R46 |
| MF91 | `github_unavailable` removed from the codes | 1: R46 |
| MF92 | Change: `AdminUnavailableError` by default | 12: R47 (10), R48 (2) |
| MF93 | Change: any 2xx accepted as a success | 2: R47 (2) |
| MF94 | Change sent again after a network error | 2: R47 (2) |
| MF95 | `PUT` and `DELETE` swapped | 26: R39 (2), R43 (2), R44 (2), R45, R46 (4), R47 (10), R48 (2), R50 (3); 2 pending |
| MF96 | Change: body of a 401 in the message | 2: R49 (2) |
| MF97 | Change: body of a 403 in the message | 2: R49 (2) |
| MF98 | Change: body of `repository_not_found` in the message | 1: R49 |
| MF99 | Change: body of an unknown outcome in the message | 8: R49 (8) |
| MF100 | Change: body of the codes of R46 in the message | 4: R49 (4) |
| MF101 | `UnknownOutcomeError` keeps the axios error as `cause` | 12: R49 (12) |
| MF102 | Server code of R46 kept as a property | 4: R49 (4) |
| MF103 | csrf fetch not shared | 2: R50 (2) |
| MF104 | Shared csrf fetch never forgotten | 2: R50 (2) |
| MF105 | Shared csrf fetch forgotten after a success only | 1: R50 |
| MF106 | `UnknownOutcomeError` for the change that waits for the csrf fetch of another | 1: R50 |
| MF107 | Failure of the csrf fetch: change sent, then `AdminUnavailableError` | 3: R42 (2), R50 |
| MF108 | Id guard: `UnknownOutcomeError` | 2: R41 (2) |
| MF109 | List: URL `/repository` | 2: R32, R37; 1 pending |
| MF110 | List: body `{}` sent | 1: R32 |
| MF111 | List: a failure gives `UnknownOutcomeError` | 6: R35 (5), R37 |
| MF112 | List returned in the reverse order | 2: R32, R33 |
| MF113 | `cause` set in `AdminUnavailableError` | 26: R38 (18), R49 (8) |
| MF114 | `cause` set in `SessionExpiredError` | 3: R38, R49 (2) |
| MF115 | `cause` set in `RequestForbiddenError` | 2: R49 (2) |
| MF116 | `cause` set in `RepositoryNotFoundError` | 1: R49 |
| MF117 | Property added to `AdminUnavailableError` | 26: R38 (18), R49 (8) |
| MF118 | Property added to `SessionExpiredError` | 3: R38, R49 (2) |
| MF119 | Property added to `RequestForbiddenError` | 2: R49 (2) |
| MF120 | Property added to `RepositoryNotFoundError` | 1: R49 |
| MF121 | Property added to `UnknownOutcomeError` | 12: R49 (12) |
| MF122a | `auth.ts`: the error of `fetchCsrf()` holds the body of the answer in its message | 3: `auth.spec.ts`, fetchCsrf, "rejects with the generic error on ..." (403, 500, 503) |
| MF122b | Message of the csrf error copied into `AdminUnavailableError` | 0, as intended |
| MF122 | Double mutation: MF122a and MF122b together | 5: the 3 of MF122a, R49 (2) |

No mutation survived, except MF122b, as intended: two defences overlap. The
error of `fetchCsrf()` holds nothing of the answer, and the admin service does
not read it. Only the double mutation brings the server text into the error of
a change, and the witness catches it.

### Notes and limits

- `LIMITE` (R38 and R49): the check of the witness in the message cannot fail
  when the server has not answered, since there is no server text to find.
  This concerns 3 checks, never seen red: the timeout of the list, the id
  guard and the timeout of a change. The network error cases of R35 and R47
  have the same limit, but share their assertion with cases that were seen
  red. In all of them, the checks of `cause` and of the properties were seen
  red.
- The other 71 of the 74 checks of the two files were seen red under at least
  one mutation, each of the three checks of `expectNothingKept` being counted
  at each call.
- `LIMITE` (R40): jsdom has no `cookieStore`, so only the synchronous read of
  the cookie by axios is tested, see ADR 0016.
- `LIMITE` (R50): the tests prove that a single csrf fetch is sent, not that
  no race is possible on a real network, see ADR 0016.

## Group 4: projects tab

Decisions are in `docs/decisions/0017-admin-projects-tab.md`.

### Counts

| File | Tests |
| --- | --- |
| `AdminRepositoryList.spec.ts` (added) | 17 |
| `repositoryToggle.spec.ts` (added) | 25 |
| `adminProjects.spec.ts` (added) | 16 |
| `AdminView.spec.ts` | 16 (1 added; setup changed, assertions unchanged) |
| `LoginView.spec.ts` | 13 (1 added; setup changed, assertions unchanged) |
| `logout.spec.ts` | 7 (setup changed, assertions unchanged) |

Whole frontend suite (`npm test`): `Test Files  22 passed (22)`,
`Tests  276 passed (276)`. The delta is 60 tests over the 216 of group 3.

`AdminRepositoryList.spec.ts` and `repositoryToggle.spec.ts` mount the list
alone, with the admin service mocked. `adminProjects.spec.ts` runs the real
application, router, services and axios against the shared fake
`XMLHttpRequest`. In `AdminView.spec.ts`, `LoginView.spec.ts` and
`logout.spec.ts`, the list is replaced by a stub, as `ProjectList` already
was: their fake backends answer 204 to any other request, so a real list
would add a request and an error to what they read.

Labels used below, in the order of each file:

| Label | File | Tests |
| --- | --- | --- |
| T1, T2 | `AdminRepositoryList.spec.ts` | "announces the loading, and nothing else, before the answer", "replaces the loading text with the list, after a single request" |
| T3 to T9 | `AdminRepositoryList.spec.ts` | "keeps the order of the backend, each box named by its label", "checks only the boxes of the selected repositories", "shows the description, the language and the date of a repository", "leaves out the null fields, without an empty element", "says what a checked box means", "announces an empty list", "shows the texts of GitHub as they are, without creating their elements" |
| T10, T11 | `AdminRepositoryList.spec.ts` | "shows a fixed message, never the error text, on ..." (the error of the service, an unexpected error) |
| T12 to T16 | `AdminRepositoryList.spec.ts` | "shows the list when a reload succeeds after an error", "shows the error instead of the old list when a reload fails", "shows only the loading text during a reload, then the new list", "ignores the reload button while the first request is pending", "sends one request when clicked twice before the next render" |
| B1 to B6 | `repositoryToggle.spec.ts` | "selects an unchecked repository, by its id", "deselects a checked repository, by its id", "moves the box of an unchecked / a checked repository only after the answer", "makes the opposite change on the next click", "changes its own row without reading the list again" |
| B7 to B11 | `repositoryToggle.spec.ts` | "announces the change in its row, only while it is pending", "marks the box aria-disabled, never disabled, while it is pending", "ignores a second click while the change is pending", "sends one change when clicked twice before the next render", "keeps the focus on the box during and after the change" |
| B12 | `repositoryToggle.spec.ts` | "lets two rows change at once, each with its own state" |
| C1 to C6 | `repositoryToggle.spec.ts` | "shows its message, leaves the box and frees the row on ..." (a 403, a repository not found, a change not applied, an unknown outcome, an unexpected error, an unknown outcome of a deselection) |
| C7 | `repositoryToggle.spec.ts` | "clears the message of its own row only, as soon as a new attempt starts" |
| C8 to C11 | `repositoryToggle.spec.ts` | "ignores the reload button while a change is pending", "ignores the reload button until the last change is over", "ignores a box clicked before the reload is rendered", "clears the messages of the rows with a reload" |
| C12 | `repositoryToggle.spec.ts` | "emits sessionExpired, without any message, on a 401 of a change" |
| C13 | `AdminRepositoryList.spec.ts` | "emits sessionExpired, without any error, on a 401 of the list only" |
| C14 | `repositoryToggle.spec.ts` | "describes each box with its own error message" |
| D1, D2 | `adminProjects.spec.ts` | "asks for the list only after the 200 of the session check", "does not ask for the list when the session check fails" |
| D3 | `adminProjects.spec.ts` | "publishes, then unpublishes a repository" |
| D4 to D7 | `adminProjects.spec.ts` | "leads to the login page on a 401 of the list / of a change, and back leads home", "does not move the visitor who left before a 401 of the list / of a change" |
| D8, D9 | `adminProjects.spec.ts` | "names the navigation and marks the current page", "shows the list in the projects section" |
| D10 to D16 | `adminProjects.spec.ts` | "shows no server text when the list gets ..." (a 500, an invalid 200), "shows no server text when a change gets ..." (a 403, a repository not found, a 503, a 500, a csrf 500) |

### Requirements and observed mutations

"Change" means the `PUT` or the `DELETE` of a selection, "the list" the
component `AdminRepositoryList.vue`, and "the row" `AdminRepositoryRow.vue`.

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R51 | "Vérification de la session…" is announced with `role="status"`, on `/admin` and on `/admin/login` | "announces the session check as a status", in `AdminView.spec.ts` and in `LoginView.spec.ts` | MF123, MF125: `Unable to get [role="status"]`; MF124, MF126: `expected 'Chargement…' to be 'Vérification de la session…'` | Proven |
| R52 | The loading is announced as a status, alone, then replaced by the list, after a single request | T1, T2 | MF127: `requests: 0`; MF128: `statuses: []`; MF129: the loading text still shown; MF149: `reload button: expected undefined` | Proven |
| R53 | The rows keep the order of the backend, each box is named by its label and checked when the repository is selected, the null fields are left out without an empty element, and a sentence says what a checked box means | T3 to T7 | MF130: `alpha` first; MF131: empty labels; MF132: `alpha` unchecked; MF133: no row found; MF134 to MF136: `''` instead of `null`; MF137: `datetime: undefined`; MF138: the sentence missing; MF154: labels `'middle \| alpha \| zeta'`, `''`, `''` | Proven |
| R54 | An empty list is announced as a status | T8 | MF139: `statuses: []`; MF129: the loading text still shown | Proven |
| R55 | A failed load shows a fixed message as an alert, never the error text; "Recharger la liste" is always shown, `aria-disabled` and without effect while a load is pending; a reload shows the loading text alone, then the new list or the error, never the old list | T10 to T16 | MF140: the error text shown; MF141: `alerts: []`; MF142: a single request; MF143: the old list back after a failed reload; MF144, MF216: the old list kept during the reload; MF145: the old list back after a reload; MF146: `requests: 2`; MF147: `disabled` on the button; MF148: `requests: 1` after a success; MF149: the button missing | Proven, with the deviation MF144 |
| R56 | The texts of GitHub are rendered escaped: no element is created from them | T9; `no-v-html.spec.ts` | MF150 to MF152: an `img`, a `script` or an `svg` element created, and `no-v-html.spec.ts` red; MF153: the name rendered as `''` | Proven |
| R57 | A click sends the right change for the right id; the box does not move before the 204, then changes locally, without reading the list again | B1 to B6, D3 | MF155: the box unchanged after the answer; MF156: one read of the list too many; MF165: the box changed after a `DELETE` only; MF167: `select` and `deselect` swapped; MF168: `id + 1` sent; MF215: `select` for both, D3 `after the second click` | Proven |
| R58 | While a change is pending, its row says "Enregistrement…" and its box is `aria-disabled`, never `disabled`; a second click is ignored, and the box keeps the focus | B7 to B11 | MF157: the row stays busy; MF158: `disabled: true`; MF159: `checked: true`; MF160: two changes sent; MF161, MF162: the focus lost during or after the change; MF163: `focus before the change`; MF166: one state for the whole list | Proven, with the limit R58 |
| R59 | Two rows change at once, each with its own state | B12 | MF164: `once alpha has answered`; MF165: the third assertion; MF166: `both pending` | Proven |
| R60 | A failed change shows a fixed message per error type in its row, as an alert linked to the box by `aria-describedby`, and an unknown error as an unknown outcome; the box is left unchanged and the row freed for a new attempt | C1 to C6, C14 | MF169: the error text found; MF170: an unknown outcome shown as not saved; MF171 to MF173: the message of one type missing; MF174: the box changed after a failure; MF175: the row stays busy; MF176: a new attempt ignored; MF193: `role="alert"` missing; MF190, MF192: `aria-describedby` missing or shared; MF217: `without an error: expected [ '', '', '' ] to deeply equal [ null, null, null ]`; MF194, MF195: the precondition `text of the error` | Proven |
| R61 | A new attempt clears the message of its own row only, as soon as it starts | C7 | MF176: `during the new attempt`; MF177: the message kept during the attempt; MF178: `after both failures`; MF179: `after the new attempt` | Proven |
| R62 | A reload is ignored while a change is pending, a change is ignored while a load is pending, and a reload clears the messages of the rows | C8 to C11 | MF180: `listRequests: 2`; MF181: the button not `aria-disabled`; MF182: `select: 1`; MF183: the messages kept after the reload; MF156: one read of the list too many; MF164: `one change left` | Proven |
| R63 | A 401 of the list or of a change emits `sessionExpired`, without any message or error | C12, C13 | MF184, MF186: `sessionExpired: 0`; MF187: `sessionExpired` after another failure; MF188, MF189: the error or the message shown too; MF216: the error still shown during the reload; MF200: `TypeError … reading 'replace'` | Proven |
| R64 | The list is asked for only after the 200 of `GET /api/auth/me`, never when the session check fails | D1, D2 | MF196: `[LIST, ME]` before the answer; MF197: the list asked for after a failed check; MF207: the login form seen by `pageOf` | Proven |
| R65 | A 401 of the list or of a change leads to `/admin/login` by `replace`: back leads home | D4, D5 | MF198: the visitor stays on `/admin`; MF199: `/admin` after back, with two tests of R27; MF184, MF186: no event emitted | Proven |
| R66 | A late 401 does not move the visitor who has left `/admin` | D6, D7 | MF200: `/admin/login` instead of `/` | Proven, with the limit R66 |
| R67 | `/admin` has a `nav` named "Administration" with a link "Projets" marked as current, and a section titled `h2` "Projets" holding the list; "Se déconnecter" is in neither | D8, D9 | MF201: `name: undefined`; MF202: `aria-current` missing; MF203: the button in the `nav`; MF204: `headings: []`; MF205: the list outside the section; MF206: the button in the section; MF149: `buttons: []`, the reload button missing from the section | Proven |
| R68 | No server text reaches the page, from the answer to the screen | D10 to D16 | MF208: D12 `not to contain 'SECRET'`; MF209: D10 the same; MF210, MF211: the precondition `server answer`; MF140, MF169: the error text shown instead of the fixed text; MF141, MF193: the alert missing; MF187: the page left for the login | Proven |

### Mutations

Every mutation ran the whole suite of 276 tests. From MF206 on, the suite ran
with `npm test -- --disableConsoleIntercept`, so that the console of the
passing tests is printed too; MF123 to MF144 were run again that way to
rebuild their logs, with the same reds. The edits are in
`AdminRepositoryList.vue`, unless another file is named. The Red column names
the red tests by their label; the tests of the other files are named.
"Pending" counts the secondary errors
`requests still pending at the end of the test`.

| # | Edit | Red |
| --- | --- | --- |
| MF123 | `AdminView.vue`: `role="status"` removed | 1: R51; 1 pending |
| MF124 | `AdminView.vue`: the text replaced by "Chargement…" | 3: R51, and 2 tests of `AdminView.spec.ts` that read `checking`; 3 pending |
| MF125 | `LoginView.vue`: `role="status"` removed | 1: R51; 1 pending |
| MF126 | `LoginView.vue`: the text replaced by "Chargement…" | 3: R51, and 2 tests of `LoginView.spec.ts` that read `checking`; 3 pending |
| MF127 | Load at mount removed | 55: all of T, B, C and D except T15, D2 and D8 |
| MF128 | Loading text: `role="status"` removed | 3: T1, T14, C13 |
| MF129 | Loading text always shown | 7: T2, T8, T10 to T13, C13 |
| MF130 | Rows sorted by name | 13: T3, T4, B7, B12, C1 to C7, C11, D1 |
| MF131 | `AdminRepositoryRow.vue`: the name moved out of the `label` | 40: T3 to T6, T9, T14, B1 to B12, C1 to C12, C14, D1, D3, D5, D7, D12 to D16 |
| MF132 | `AdminRepositoryRow.vue`: `:checked` removed | 14: T4, B3, B4, B6, B12, C1 to C6, C8, D1, D3 |
| MF133 | `AdminRepositoryRow.vue`: `li` replaced by `div` | 27: T5, T6, B1 to B12, C1 to C12, C14 |
| MF134 | `AdminRepositoryRow.vue`: `v-if` of the description removed | 1: T6 |
| MF135 | `AdminRepositoryRow.vue`: `v-if` of the language removed | 1: T6 |
| MF136 | `AdminRepositoryRow.vue`: `v-if` of the date removed | 1: T6 |
| MF137 | `AdminRepositoryRow.vue`: `datetime` removed | 1: T5 |
| MF138 | Sentence on the checked boxes removed | 1: T7 |
| MF139 | Empty list shown as a list | 1: T8 |
| MF140 | `error.message` shown instead of the fixed message | 7: T10 to T13, C13, D10, D11 |
| MF141 | Load error: `role="alert"` removed | 7: T10 to T13, C13, D10, D11 |
| MF142 | Click of the reload button without effect | 10: T12 to T16, C8 to C11, C13 |
| MF143 | Failed reload: the old list put back | 1: T13 |
| MF144 | Reload: `loading` skipped when a list is shown | 1: T14; C13 announced, stayed green (deviation) |
| MF216 | Reload: `loading` skipped in every case | 2: T14, C13 |
| MF145 | Successful reload: the old list put back | 1: T14 |
| MF146 | Guard against two loads removed | 2: T15, T16 |
| MF147 | `disabled` instead of `aria-disabled` on the button | 2: T15, C8 |
| MF148 | Guard released after a success only | 2: T12, C13 |
| MF149 | Button shown on an error only | 14: T1, T2, T8, T12 to T16, C8 to C11, C13, D9 |
| MF150 | `AdminRepositoryRow.vue`: the name rendered by `v-html` | 2: T9, `no-v-html.spec.ts` |
| MF151 | `AdminRepositoryRow.vue`: the description rendered by `v-html` | 2: T9, `no-v-html.spec.ts` |
| MF152 | `AdminRepositoryRow.vue`: the language rendered by `v-html` | 2: T9, `no-v-html.spec.ts` |
| MF153 | `AdminRepositoryRow.vue`: tags stripped from the name | 1: T9 |
| MF154 | `AdminRepositoryRow.vue`: the same `id` and `for` for every row | 13: T3 to T6, D1, D3, D5, D7, D12 to D16 |
| MF155 | Box not changed after a success | 13: B3 to B6, B12, C1 to C6, C8, D3 |
| MF156 | List read again after a success, result ignored | 4: B6, C8, C9, D3 |
| MF157 | Row never freed | 16: B5, B7, B8, B12, C1 to C9, C11, C12, D3 |
| MF158 | `AdminRepositoryRow.vue`: `disabled` added to `aria-disabled` | 1: B8 |
| MF159 | `AdminRepositoryRow.vue`: click not cancelled while the row is busy | 1: B9 |
| MF160 | Guard against a second click removed | 2: B9, B10 |
| MF161 | Row created again when the change starts (`key`) | 1: B11 |
| MF162 | Row created again after the success (`key`) | 1: B11 |
| MF163 | `repositoryToggle.spec.ts`: the focus before the change removed | 1: B11 |
| MF164 | One answer frees every row | 2: B12, C9 |
| MF165 | Box changed after a `DELETE` only | 11: B3, B5, B6, B12, C1 to C5, C8, D3 |
| MF166 | One busy state for the whole list | 2: B7, B12 |
| MF167 | `select` and `deselect` swapped | 28: B1 to B4, B7 to B12, C1 to C8, C11, C12, C14, D3, D5, D7, D12 to D15; 1 pending |
| MF168 | Wrong id sent (`id + 1`) | 16: B1, B2, B5, C1 to C6, D3, D5, D7, D12 to D15; 1 pending |
| MF169 | `error.message` shown instead of the fixed message of a change | 14: C1 to C7, C11, C14, D12 to D16 |
| MF170 | Default message: "not saved" instead of "unknown outcome" | 6: C4, C5, C6, C11, C14, D15 |
| MF171 | Case of `RequestForbiddenError` removed | 3: C1, C7, D12 |
| MF172 | Case of `RepositoryNotFoundError` removed | 3: C2, C14, D13 |
| MF173 | Case of `AdminUnavailableError` removed | 4: C3, C7, D14, D16 |
| MF174 | Box changed after a failure too | 7: C1 to C6, C12 |
| MF175 | Row freed after a success only | 9: C1 to C7, C11, C12 |
| MF176 | Click ignored on a row with a message | 7: C1 to C7 |
| MF177 | Message kept during a new attempt | 1: C7 |
| MF178 | A new attempt clears every message | 2: C7, C14 |
| MF179 | A success clears every message | 1: C7 |
| MF180 | Reload allowed during a change | 2: C8, C9 |
| MF181 | Button not `aria-disabled` during a change | 1: C8 |
| MF182 | Change allowed during a load | 1: C10 |
| MF183 | Messages kept after a reload | 1: C11 |
| MF184 | Change: 401 case removed | 2: C12, D5 |
| MF185 | Change: `sessionExpired` emitted on every failure | 11: C1 to C6, D12 to D16 |
| MF186 | List: 401 case removed | 2: C13, D4 |
| MF187 | List: `sessionExpired` emitted on every failure | 3: C13, D10, D11 |
| MF188 | List: 401 emitted, and the error shown too | 1: C13 |
| MF189 | Change: 401 emitted, and the message shown too | 1: C12 |
| MF190 | `AdminRepositoryRow.vue`: `aria-describedby` removed | 1: C14 |
| MF191 | `AdminRepositoryRow.vue`: `aria-describedby` without the condition | 1: C14, by `Unable to get [id="repository-20-message"]` |
| MF192 | `AdminRepositoryRow.vue`: the same message `id` for every row | 1: C14 |
| MF193 | `AdminRepositoryRow.vue`: `role="alert"` of the message removed | 13: C1 to C7, C11, D12 to D16 |
| MF194 | `repositoryToggle.spec.ts`: the fragment of C1 replaced by a word absent from the error | 1: C1 |
| MF195 | `repositoryToggle.spec.ts`: the same for the precondition of C6 | 1: C6 |
| MF196 | `AdminView.vue`: list mounted during the session check | 7: D1 to D7; 3 pending |
| MF197 | `AdminView.vue`: list mounted when the session check fails | 1: D2 |
| MF198 | `AdminView.vue`: `session-expired` ignored | 2: D4, D5 |
| MF199 | `AdminView.vue`: `push` instead of `replace` | 4: D4, D5, "is not left in the history by a 401" (`AdminView.spec.ts`), "does not leave /admin in the history" (`logout.spec.ts`) |
| MF200 | The list calls the router instead of emitting | 4: C12, C13, D6, D7; 2 unhandled errors |
| MF201 | `AdminView.vue`: `aria-label` of the `nav` removed | 1: D8 |
| MF202 | `AdminView.vue`: `a href` instead of `RouterLink` | 1: D8 |
| MF203 | `AdminView.vue`: "Se déconnecter" in the `nav` | 1: D8 |
| MF204 | `AdminView.vue`: `h3` instead of `h2` | 1: D9 |
| MF205 | `AdminView.vue`: the list outside the section | 1: D9 |
| MF206 | `AdminView.vue`: "Se déconnecter" in the section | 1: D9 |
| MF207 | A `form` around the content of the list | 1: D1 |
| MF208a | MF169 alone | 14: the reds of MF169, D12 by the alerts only |
| MF208b | `adminRepositories.ts`: body of a 403 in the message (MF97) | 2: R49 (2) |
| MF208 | Double mutation: MF208a and MF208b together | 16: the 14 of MF208a, the 2 of MF208b; D12 by the server text |
| MF209a | MF140 alone | 7: the reds of MF140, D10 by the alerts only |
| MF209b | `adminRepositories.ts`: body of a failed list in the message (MF74) | 4: R38 (4) |
| MF209 | Double mutation: MF209a and MF209b together | 11: the 7 of MF209a, the 4 of MF209b; D10 by the server text |
| MF210 | `adminProjects.spec.ts`: server text removed from the answer of D10 | 1: D10 |
| MF211 | `adminProjects.spec.ts`: server text removed from the answer of D12 | 1: D12 |
| MF212 | `AdminView.spec.ts`: stub of the list removed | 2: "opens on a 200, after a single call", "opens when a retry gets a 200" |
| MF213 | `LoginView.spec.ts`: stub of the list removed | 1: "leads to /admin after a login, where the session is checked again" |
| MF214 | `logout.spec.ts`: stub of the list removed | 6: the tests that open `/admin` signed in; 1 pending |
| MF215 | `select` called to uncheck too | 6: B2, B4, B5, B12, C6, D3 |
| MF217 | `AdminRepositoryRow.vue`: each box described by its own `id` | 1: C14 |

Every mutation was killed as announced, except MF144. Its announcement was
written for the unconditional form, played later as MF216: C13 reloads after
an error, not after a list, so the conditional form does not reach it. MF144
is kept as played, and MF216 covers the announced case.

MF212 to MF214 prove that the stubs are needed: without them, the tests of
group 2 see the request of the list and its error.

### Notes and limits

- Crossing: each of the 95 assertions added by group 4 was seen red at its
  own line, under at least one mutation, preconditions included. A red counts
  only as an `AssertionError` whose first frame in `src/__tests__/` is a line
  of the assertion; an error raised while its argument is computed does not
  count. The first assertion of C14 failed only that way under MF191, hence
  MF217.
- No assertion of group 4 looks for a server text in an error raised without
  an answer: the limit R38 and R49 of group 3 does not apply here.
- `LIMITE` (R58): jsdom does not turn a key into a click and does not remove
  the focus from a disabled element. The space key on a box and the focus
  during a change were checked by hand in group 5 (manual checks 6 and 9);
  "Enregistrement…" was not announced, see the limit on the live regions in
  the manual verification of group 5.
- `LIMITE` (R66): Vue ignores the events of an unmounted component, so no
  mutation of the emitting code can show D6 and D7 red. Only MF200, which
  replaces the event by a call to the router, does.
- `LIMITE` (R55, R63): after a 401 of the list, the component keeps showing
  "Chargement des dépôts…"; only the change of page replaces it, see
  ADR 0017.
- Existing tests changed: `AdminView.spec.ts`, `LoginView.spec.ts` and
  `logout.spec.ts` stub the list. Their assertions are unchanged.

## Group 5: closing

Decisions are in `docs/decisions/0018-vue-warning-guard.md`, with notes added
to ADR 0015, 0016 and 0017.

### Counts

No test was added: the group changes how the suite checks, not what it
checks.

| File | Change |
| --- | --- |
| `vueWarnings.ts` (added) | setup file, loaded by `setupFiles` in `vitest.config.ts` |
| `App.spec.ts` | fake `XMLHttpRequest` installed; assertions unchanged |
| `main.spec.ts` | fake `XMLHttpRequest` installed; teardown rebuilt so that both of its checks always run; assertions unchanged |
| `serviceErrors.ts` | `expectNothingKept(error, ...secrets)`, merged with the check of `auth.spec.ts` |
| `auth.spec.ts` | its copies of `SENTINEL`, `caught`, `Outcome`, `track` and `expectNoServerDetail` removed; the 8 calls use the shared helper |
| `tsconfig.vitest.json` | `lib: ["ES2021.Promise"]`, for `AggregateError` |

Whole frontend suite (`npm test`): `Test Files  22 passed (22)`,
`Tests  276 passed (276)`, the same as group 4. Run with
`--disableConsoleIntercept`: no Vue warning, no unhandled error, no request
left pending. `npm run type-check` and `npm run build` pass.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R69 | A test during which Vue warns fails, a passing test included, and so does a test that mounts the application without Vue Test Utils; the failure names the test and gives the text of the warning in its message | `vueWarnings.ts`, seen through `main.spec.ts`, "starts on the path of the url, not on a hash", and `router.spec.ts`, "shows the not found page at %s without redirecting" (2 cases) and "leads home from the not found page" | MF218a: `Vue warnings during the test:` then `[Vue warn]: injection "missing-key" not found.`; MF218b: the same mutation without the guard stays green | Proven, with the limits R69 |
| R70 | `App.spec.ts` and `main.spec.ts` catch a request sent at startup: their teardown fails with its method and url, and no real request is sent | `App.spec.ts`, "renders the portfolio heading" and "mounts the project list"; `main.spec.ts`, "starts on the path of the url, not on a hash" | MF20: `requests still pending at the end of the test: GET /api/auth/me`, from `main.spec.ts:33` and `App.spec.ts:15`; no network error in the log | Proven, with the limit R70 |
| R71 | The teardown of `main.spec.ts` reports both of its failures, nodes left by the app and a request left pending, each with its own message, diff and stack | `main.spec.ts`, "starts on the path of the url, not on a hash" | Probe (temporary edit of the test, not numbered): `nodes left by the app: expected <span></span> to have a length of +0 but got 1` and `requests still pending at the end of the test: GET /probe`, as two errors | Proven |
| R72 | Every error of the auth and admin services keeps nothing of the answer nor of the request: no `response`, no `config`, no `cause`, neither the witness nor the credentials sent in its message, its JSON or its string, and no property but `name`; one helper checks it for the three specs | `auth.spec.ts` (8 calls), `adminRepositories.spec.ts` (4 calls), `repositorySelection.spec.ts` (8 calls), through `expectNothingKept` | MF221: `to not have property "response"`; MF222: `"config"`; MF11, MF113 to MF116: `cause` kept; MF219: `not to contain 'SECRET_USERNAME'` (message); MF18a: `not to contain 'SECRET_SERVER_DETAIL'` (JSON); MF223: `not to contain 'SECRET_USERNAME'` (string); MF102, MF117 to MF121, MF220: `expected [ 'name', … ] to deeply equal [ 'name' ]` | Proven, with the limits R72 |

Strengthened checks, approved: `auth.spec.ts` now checks that `name` is the
only property, on its 8 calls (28 tests); `adminRepositories.spec.ts` and
`repositorySelection.spec.ts` now check `response`, `config`, and the witness
in the JSON and the string of the error.

### Mutations

Every mutation ran the whole suite of 276 tests, with
`npm test -- --disableConsoleIntercept`. The Announced column was written
before the run and is kept as written.

| # | Edit | Announced | Observed |
| --- | --- | --- | --- |
| MF218a | `NotFoundView.vue`: `inject('missing-key')` | 4: the 3 not found tests of `router.spec.ts` and the test of `main.spec.ts`, at `vueWarnings.ts`, the warning text in the message | 4, as announced; the 4 identical errors grouped in one block |
| MF218b | MF218a, and `setupFiles` removed from `vitest.config.ts` | 0, the 4 warnings printed | 0, 4 warnings printed. A first run was not shown before it started and gave an unexplained diff shape; it was replayed with the diff shown first, one line removed, same result |
| MF20 (replay) | `App.vue`: `me()` called at startup, with `.catch` | 45 red, 3 pending: `App.spec.ts` (2) and `main.spec.ts` (1) by the teardown, R16 in `router.spec.ts`, and 7, 11, 7 and 16 in `AdminView.spec.ts`, `LoginView.spec.ts`, `logout.spec.ts` and `adminProjects.spec.ts` | 46 red, 7 pending, the same on three runs. Deviations explained below |
| MF219 (before the merge) | `auth.ts`: the username added to the message of `InvalidCredentialsError` | 1, at `auth.spec.ts:100` | 1, as announced |
| MF220 (before the merge) | `auth.ts`: a property `kept` added to `AuthUnavailableError` | 0: no test read its properties | 0, as announced |
| MF11 | `auth.ts`: `cause` set on `TooManyAttemptsError` | 1, at `serviceErrors.ts:48` | 1, as announced |
| MF18a | `auth.ts`: the body of the 429 kept as a property, a rebuilt form | 1, at `:51` | 1, as announced |
| MF102 | `adminRepositories.ts`: the code of R46 kept as a property | 4, at `:54` | 4, as announced |
| MF113 to MF116 | `cause` set in `AdminUnavailableError`, `SessionExpiredError`, `RequestForbiddenError`, `RepositoryNotFoundError` | 26, 3, 2, 1, at `:48` | the same |
| MF117 to MF121 | a property added to the same four classes and to `UnknownOutcomeError` | 26, 3, 2, 1, 12, at `:54` | the same |
| MF219 | as above, after the merge | 1, at `:50` | 1, as announced |
| MF220 | as above, after the merge | 26 in `auth.spec.ts`, at `:54` | 26, as announced |
| MF221 | `response: null` added to `AuthUnavailableError` and `AdminUnavailableError` | 52, in the three specs, at `:46` | 52, as announced |
| MF222 | the same with `config` | 52, at `:47` | 52, as announced |
| MF223 | `auth.ts`: the username in a non enumerable `name` of the error of a failed login | 6, at `:52`; `Object.keys` would be `[]`, but line 52 fails first | 6, as announced |

Deviations of MF20, kept as announced:

- 4 more pending errors, and no more red: "silent for 10 s" in
  `AdminView.spec.ts` and in `LoginView.spec.ts`, D1 and D6. These tests fail
  before they move the clock, so the requests of `/me` are still in flight at
  the teardown. The lesson of MF58 was not applied to the announcement.
- 1 more red: `router.spec.ts`, "shows the not found page at /inconnue", by
  the teardown. It is stable over three runs, with the same 46 tests each
  time. A probe that runs only `router.spec.ts` with `-t` shows that
  "/admin/inconnue" fails the same way when it comes right after R16: the red
  depends on the place of the test, not on its path.
- The doubt on `vi.waitFor` in `main.spec.ts` is settled: the startup request
  was sent before the teardown.

Crossing of `expectNothingKept` (`serviceErrors.ts`), after the merge:

| Line | Check | Seen red by | From |
| --- | --- | --- | --- |
| 46 | no `response` | MF221 | the three specs |
| 47 | no `config` | MF222 | the three specs |
| 48 | no `cause` | MF11; MF113 to MF116 | `auth.spec.ts`; the two admin specs |
| 50 | no secret in the message | MF219 | `auth.spec.ts` |
| 51 | no secret in the JSON | MF18a | `auth.spec.ts` |
| 52 | no secret in the string | MF223 | `auth.spec.ts` |
| 54 | `name` the only property | MF102, MF117 to MF121; MF220 | the two admin specs; `auth.spec.ts` |

Each of the three specs was seen red through the merged helper.

### Notes and limits

- `LIMITE` (R69): a spec that replaces `console.warn` during a test would hide
  its warnings from the guard. No spec does it today (searched in
  `frontend/src`), see ADR 0018.
- `LIMITE` (R69): Vitest runs the `afterEach` hooks of a test in one `try`,
  so when a hook of a spec throws, the check of the warnings of that test
  does not run. The warning is kept and charged to the next test, or to the
  `afterAll` of the file.
- `LIMITE` (R69): the check in `afterAll` and the restoring of `console.warn`
  were never seen red or tested.
- `LIMITE` (R70): with real timers, for a request the test does not wait for,
  a red or a green by the teardown depends on the order of the tests (a race
  between the answer of the fake, sent by `setTimeout(0)` in `fakeXhr.ts`, and
  the `setImmediate` of `flushPromises` in `mountApp.ts`). It does not prove a
  requirement alone. The mechanism, the phase of the event loop each test
  starts in, is `DEDUIT`.
- `LIMITE` (R72): MF223 is an artificial form. It shows that the check of the
  string can fail, not that a likely bug would reach it: `name` is an own
  enumerable property, so a secret in it is already found in the JSON.
- `LIMITE` (R72): `name` as the only property is proven by MF220 on
  `AuthUnavailableError`, not on `InvalidCredentialsError` nor
  `TooManyAttemptsError`.
- `LIMITE` (R72): after the merge, the checks of the message and of the JSON
  were seen red only from `auth.spec.ts`. In the admin specs they stay proven
  by the mutations of group 3 (MF74 to MF76, MF96 to MF100), not replayed.
- Next slice: in `router.spec.ts`, assert the requests sent in the tests that
  end right after `mountAppAt`, instead of relying on the teardown.
- Existing tests changed: `App.spec.ts` and `main.spec.ts` install the fake;
  `main.spec.ts` keeps its check of the nodes, now caught so that the fake is
  always removed; `auth.spec.ts` uses the shared helper. No assertion was
  weakened.

### Manual verification

Done by the admin on 2026-12-13, in Chrome under Windows with NVDA, against
the backend and `npm run dev` started by the admin. Speech was read in the
NVDA speech viewer and on screen; the sound of NVDA was off during checks 1
to 13, because it kept reading the Network panel of the docked DevTools.
Requests were blocked with the right-click "Bloquer l'URL de la requête" of
the Network panel, on the exact url, not by a pattern. The CSRF cookie is
`__Host-XSRF-TOKEN`.

| # | Check | Result |
| --- | --- | --- |
| 1 | Setup: DevTools, Network with "Preserve log" and cache off, cookies cleared | OK |
| 2 | Direct load of `/admin` signed out: `GET /api/auth/me` 401, then `/admin/login` by `replace`, no request for the list | OK |
| 3 | Login: `GET /api/auth/csrf`, `POST /api/auth/login` 204, then `/admin`, both cookies set | OK |
| 4 | Direct load of `/admin` signed in: `/me` 200, then the list; `h1`, `nav` with "Projets" as the current page, `h2` | OK |
| 5 | With a slow network, "Vérification de la session…" then "Chargement des dépôts…" announced | Not met: only "Vérification de la session…" in the speech viewer, see below |
| 6 | Space on an unchecked box: one `PUT`, the box checked after the 204 only | OK |
| 7 | `cookieStore`, `PUT`: `X-XSRF-TOKEN` equal to the `Set-Cookie: __Host-XSRF-TOKEN` of the `GET /api/auth/csrf` just before, then 204 | OK |
| 8 | The same for the `DELETE` | OK |
| 9 | Focus on the box during and after a change (live expression `document.activeElement?.id`), a second Space ignored | OK |
| 10 | Alert of a row: the `PUT` blocked, "Résultat inconnu : …" announced | Not met: shown on screen, not announced when it appears; read only as the description of the box when the box gets the focus back ("CorentinFERRY case à cocher non coché Résultat inconnu…", `aria-describedby`) |
| 11 | Alert of the list: the list blocked, "Recharger la liste": "Impossible de charger les dépôts pour le moment." announced | Not met: shown on screen, nothing in the speech viewer |
| 12 | Browser console: no `[Vue warn]` and no error during the whole run, apart from the expected network lines | OK |
| 13 | No request to GitHub from the browser | OK |

Two further runs with NVDA speaking, the DevTools undocked, and a custom
throttling profile with a latency of 5 s:

- Run B, Space on a box: the speech viewer reads the page, then the box
  "non coché", then "non disponible" (`aria-disabled`), then "coché".
  "Enregistrement…" is not announced (`OBSERVE`).
- Run A, meant as "Recharger la liste": the page was loaded instead, by a
  wrong action, and the run was not made again. The speech viewer reads
  "Portfolio", "Vérification de la session…" and "Alerte visible sur la
  page !"; the last is no text of the application, and its origin is not
  established (`OBSERVE`). The run settles nothing for "Chargement des
  dépôts…".

What the MDN pages of the roles `status` and `alert` say (read on
2026-12-13): `status` is a polite live region, `alert` an assertive one,
both atomic. The page of `alert` says to have the element in the markup
first, that an element added already holding its message "generally does not
lead to an announcement, as it is not a content change", and that, "as with
all other live regions", only an update of the content is announced; it also
says that adding the role sends an alert event to assistive technologies. The
page of `status` says nothing about it. Here, that alert event was not enough:
no alert was announced when it appeared.

- `LIMITE` (R51, R52, R54, R58 for the status; R20, R29, R55, R60 and the
  messages of `LoginForm.vue` for the alerts), `OBSERVE`: in Chrome with
  NVDA, no live region inserted already holding its text was announced,
  neither a `role="status"` ("Enregistrement…", "Chargement des dépôts…")
  nor a `role="alert"` (checks 10 and 11). Only the description linked by
  `aria-describedby` is read, when the box gets the focus back. Every live
  region of the application has that form:
  - `role="status"`, inserted by `v-if`: `AdminView.vue:48` and
    `LoginView.vue:46` (R51), `AdminRepositoryList.vue:105` (R52) and `:107`
    (R54), `AdminRepositoryRow.vue:21` (R58);
  - `role="alert"`, inserted by `v-if`, or with its `template` for
    `AdminView.vue:50` (R20): `AdminRepositoryList.vue:106` (R55),
    `AdminRepositoryRow.vue:22` (R60), `LoginForm.vue:71` (R8 and the login
    messages of slice 9), `LogoutButton.vue:32` (R29);
  - on the public site, `ProjectList.vue:29` and `:31` (`status`) and `:30`
    (`alert`), from slice 7.

  "Vérification de la session…" (R51) was heard on a load of the page, which
  may be the reading of the page rather than the live region (`DEDUIT`); R54
  and the alerts of the login, of the logout and of the session check were
  not tried. The tests prove that these elements are shown, with the right
  role and text, not that they are announced.
- Planned fix, in slice 12, public site included: every live region always
  rendered, empty at rest, whose text alone changes; one per row for
  "Enregistrement…" and for the message of the row, which stays the target of
  `aria-describedby`. The checks that read these elements would then find an
  empty region: the `statuses: []` of `AdminRepositoryList.spec.ts` and
  `repositoryToggle.spec.ts`, the `exists()).toBe(false)` of
  `ProjectList.spec.ts`, and the checks that count or look for the alerts.
  Their meaning is to be decided at that time, without weakening them. Jsdom
  can prove that the same node stays and that its text changes, not that it
  is announced: the manual check is to be run again.
