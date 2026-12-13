# 0016 - Admin repository service of the frontend

Date: 2026-12-10
Status: Accepted (slice 11, group 3)

## Context

The projects tab needs to list the repositories of the admin and to change
which ones are published. `services/adminRepositories.ts` is the only module
that calls the admin routes of slice 10: `GET /api/admin/repositories`, and
`PUT` and `DELETE /api/admin/repositories/{id}/selection`. This note covers
the service only; the page that uses it is group 4.

Findings use the classification of ADR 0010 (`OBSERVE`, `DEDUIT`, `LIMITE`,
`POINT OUVERT`). Requirements, tests and mutations are in
`docs/slice11-requirements.md`, group 3.

## Decisions

### A csrf fetch before each change

Each `PUT` or `DELETE` first calls `GET /api/auth/csrf`, as the login and the
logout do (ADR 0012). If that call fails, the change is not sent.

The alternative was to send the change at once and to try again after a 403,
with the fresh cookie that the 403 may set. It was not kept:

- The fresh cookie is tested for `POST` only
  (`CsrfCookieScopeTest#postWithoutCsrfIsForbiddenWithAFreshCsrfCookieAndBootErrorBody`),
  and is not set in every case, see "CSRF behaviour of the backend" below.
- The CSRF check runs before the authentication. Without a token, an expired
  session answers 403 instead of 401, and the admin would not be sent to the
  login page.

Nothing is sent again automatically after a failure: the admin decides.

### One csrf fetch for simultaneous changes

Changes made while a csrf fetch is pending wait for that fetch instead of
starting their own. It is forgotten once settled, success or failure, so a
later change fetches again.

Without a CSRF cookie, two fetches would get two tokens. The second could
replace the cookie after a change has read the first one for its header, and
the backend would answer 403. This can happen after the browser restarts: the
CSRF cookie is a session cookie, while the authentication cookie has a
`Max-Age`.

The sharing is in the admin service only. `auth.ts` is unchanged on this
point: its form and its button already allow one action at a time.

### CSRF settings exported by `auth.ts`

`auth.ts` exports `CSRF_SETTINGS`, the names of the cookie and of the header,
and the admin service passes them to its own axios instance. The contract with
the backend has a single definition. Sharing the whole instance would have
meant overriding its base URL and its timeout.

### Five typed errors

Each type calls for a different reaction of the page.

| Error | List | Change |
| --- | --- | --- |
| `SessionExpiredError` | 401 | 401 |
| `RequestForbiddenError` | never | 403 |
| `RepositoryNotFoundError` | never | code `repository_not_found` |
| `AdminUnavailableError` | any other failure, timeout and invalid 200 included | certainly not applied: invalid id, failed csrf fetch, or code `invalid_request`, `github_error` or `github_unavailable` |
| `UnknownOutcomeError` | never | anything else: network error, timeout, 500, unknown code, success other than 204 |

- Apart from 401 and 403, a change is classified by the code of the body, not
  by the status. A proxy can also answer 404, 502 or 503, and then nothing
  tells whether the change was applied.
- The codes are compared with constants and never kept. The errors have a
  fixed message, no `cause` and no property other than `name`, so no server
  text can reach the page.
- The backend gives these codes before it writes anything
  (`AdminSelectionEndpointTest`, the "WithoutWrite" and "WithoutGithubOrWrite"
  tests; `AdminDeselectionEndpointTest#invalidIdIsGenericBadRequestWithoutGithubOrDelete`).

### An unknown outcome is not a refusal

After a network error or a timeout, the change may have been applied.
Presenting it as refused could show a published repository as unpublished.
`UnknownOutcomeError` says that only the list can tell. Both routes are
idempotent, so making the same change again is safe.

Only a 204 is a success: the backend gives no other, so a 200 would come from
something else.

### 20 s for every admin request

The backend waits for GitHub up to 15 s by default before its 503, for the
list and for the `PUT`. A shorter limit would hide that answer, and would turn
a clear refusal into an unknown outcome. The `DELETE` never calls GitHub, but
keeps the same limit, for a single setting.

The csrf fetch keeps the 10 s of `auth.ts`, so a change lasts 30 s at worst
(`DEDUIT`). As for the project list (ADR 0012), raising
`GITHUB_LOAD_TIMEOUT_MS` to about 20 s or more requires raising
`ADMIN_TIMEOUT_MS` too.

### Guard on the id

An id must be a positive safe integer, both in the list and before a change.
The backend id is a 64-bit integer: above `Number.MAX_SAFE_INTEGER`,
`JSON.parse` rounds it, and it could then name another repository. A change
with an invalid id gives `AdminUnavailableError` without any request, not even
the csrf fetch.

### A validated list, rebuilt with six fields

Every field of every entry is checked, and one invalid entry rejects the whole
list: a partial list would hide a repository without saying so. Each
repository is then rebuilt with exactly `id`, `name`, `description`,
`language`, `pushedAt` and `selected`, so a field added by the backend does
not reach the page unnoticed. The order of the backend is kept.

## CSRF behaviour of the backend

Two facts come from the bytecode of Spring Security 7.1.1, and no test of this
repository covers them:

- `DEDUIT`: `GET /api/auth/csrf` called with an existing CSRF cookie keeps the
  same token and sets no cookie. Simultaneous fetches are then harmless; only
  a browser without the cookie needs the shared fetch.
- `DEDUIT`: a 403 sets a fresh CSRF cookie only when the request carried none.
  When the cookie is present but the header differs, the 403 sets nothing.

The service depends on neither of them: it fetches a token before each change
and never uses the cookie of a 403. No backend test was added.

Tested, on the other hand: a `PUT` or a `DELETE` without a token answers 403
(`AdminSelectionSecurityTest#validCookieWithoutCsrfTokenIsForbiddenWithoutGithubOrWrite`,
`AdminDeselectionSecurityTest#validCookieWithoutCsrfTokenIsForbiddenWithoutGithubOrDelete`),
and the `DELETE` never depends on GitHub
(`AdminDeselectionEndpointTest#githubFailureNeverReachesTheDeselection`).

## Limits

- `LIMITE`: when the browser has `cookieStore`, axios 1.21.1 reads the CSRF
  cookie through it, asynchronously, just before sending (`DEDUIT`,
  `lib/adapters/xhr.js`). jsdom does not have it, so the tests only cover the
  synchronous read of `document.cookie`. Checked by hand in group 5 of slice
  11, in Chrome: the `X-XSRF-TOKEN` of a `PUT` and of a `DELETE` equals the
  `Set-Cookie` of the `GET /api/auth/csrf` just before, then 204.
- `LIMITE`: the tests of the shared fetch prove that a single
  `GET /api/auth/csrf` is sent, not that no race is possible on a real
  network. The sharing also stops at the page: another tab, or a login or a
  logout, makes its own fetch (`DEDUIT`). The worst case is a 403, shown as
  `RequestForbiddenError`, and a new attempt fetches a token again.
- `LIMITE`: a 403 has no code of its own, so the service cannot tell a CSRF
  refusal from a CORS one.
- `LIMITE`: three checks of the tests cannot fail, those that look for the
  server text in the message of an error raised without any answer: the
  timeout of the list, the id guard and the timeout of a change. The checks of
  `cause` and of the properties cover these cases.
- `LIMITE`: `serviceErrors.ts` and `auth.spec.ts` hold the same helpers,
  `SENTINEL`, `caught`, `Outcome` and `track`, and two close checks of what an
  error keeps, `expectNothingKept` and `expectNoServerDetail`. To be merged in
  group 5 of slice 11, keeping both requirements: `name` is the only property
  allowed, and no credential appears in the error. Closed in group 5: one
  `expectNothingKept(error, ...secrets)` in `serviceErrors.ts` holds the union
  of both checks, for the three specs (R72).
