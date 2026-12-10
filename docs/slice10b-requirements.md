# Slice 10b requirements traceability

Date: 2026-12-10
Slice: 10b (auth routes out of CORS)

## Rule

Every row names at least one executable test, as `Classe#methode`. Test
method counts come from grep of the `@Test` and `@ParameterizedTest`
annotations. Executed case counts come from the `<testcase>` elements of the
Maven surefire reports, per class. No commit hash is recorded here, and no
tracked document refers to an untracked file.

The Mutation column lists only mutations that were observed red. They are
numbered MA1 to MA7, all in `SecurityConfig`. Each one was made after the
commit it targets, on a clean tree, as a single edit. Only the named test
classes were run, with `./mvnw clean test -Dtest='<classes>'`, whose `clean`
empties the previous reports. The cause was read in the report, then the file
was restored with `git restore --worktree` and `git diff` was empty again.
Decisions are in the CORS section of
`docs/decisions/0010-security-hardening.md` and in
`docs/decisions/0012-admin-authentication.md`.

In this document, a listed origin is an origin of
`PORTFOLIO_CORS_ALLOWED_ORIGINS`, ACAO is `Access-Control-Allow-Origin` and
ACAC is `Access-Control-Allow-Credentials`. `OBSERVE` and `DEDUIT` have the
meaning given in ADR 0010.

## Counts

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- |
| `AuthRoutesCorsTest` (added) | 4 | 1 | 9 |
| `AuthCorsConfigTest` (2 methods rewritten, 1 added) | 3 | 1 | 5 |

Whole backend suite (`./mvnw clean test`): `Tests run: 664, Failures: 0,
Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`; 91 surefire reports
holding 664 `<testcase>` elements. The delta is 10 cases over the slice 10
total of 654: 9 in `AuthRoutesCorsTest` and 1 in `AuthCorsConfigTest`.

The reader of the CORS source, private to `AdminRepositoriesCorsTest` in
slice 10, is now shared as `testsupport.CorsSourceReader`, with no change to
the assertions of that class.

## Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R1 | From a listed origin, `GET /api/auth/me` with a valid cookie gets 403 `Invalid CORS request`, without ACAO or ACAC, and the body does not hold the username that the same cookie gets without `Origin` | `AuthRoutesCorsTest#meFromListedOriginHasNoAllowOrigin` | MA1, MA2, MA5: `Response should not contain header 'Access-Control-Allow-Origin'`, `Status expected:<403> but was:<200>`, `Response content expected:<Invalid CORS request> but was:<{"username":"test-admin"}>` | Proven |
| R2 | From a listed origin, the preflight of `GET /api/auth/me` gets the same 403, without ACAO or ACAC | `AuthRoutesCorsTest#mePreflightFromListedOriginHasNoAllowOrigin` | MA1, MA2, MA5: ACAO present, `Status expected:<403> but was:<200>` | Proven |
| R3 | From a listed origin, `GET /api/auth/csrf` and its preflight get the same 403, without ACAO or ACAC; the GET sets no cookie | `AuthCorsConfigTest#getCsrfFromListedOriginIsRejectedWithoutCookie`, `#preflightGetCsrfFromListedOriginIsRejected` | MA1, MA2, MA3, MA5: ACAO present, `Status expected:<403> but was:<204>` and `Set-Cookie` present for the GET, `but was:<200>` for the preflight | Proven |
| R4 | From a listed origin, the preflight of `POST /api/auth/login` and `POST /api/auth/logout` still gets 403 without ACAO or ACAC | `AuthCorsConfigTest#preflightPostFromListedOriginIsRejectedWithoutCredentials` (2 cases, unchanged) | MA6: `Status expected:<403> but was:<200>` for both | Proven, with the note R4; green when written |
| R5 | The CORS source of the security chain answers `csrf`, `login`, `logout`, `me` and an unknown route under `/api/auth` with a configuration that allows no origin, and `/api/projects` with the listed origin | `AuthRoutesCorsTest#authCorsRuleCoversEveryAuthPath` (5 cases) | MA1, MA2, MA5: the 5 cases, `no origin may be allowed on <path> ==> expected: <null> but was: <https://portfolio.example>`; MA3: the same for every path except `/api/auth/me`; MA4: the 5 cases, on their `/api/projects` witness | Proven |
| R6 | A listed origin still reads `/api/projects` with ACAO and without ACAC, on a GET as on a preflight | `AuthRoutesCorsTest#listedOriginStillReadsProjects`; `AuthCorsConfigTest#preflightGetProjectsFromListedOriginIsAllowedWithoutCredentials` | MA4: `Status expected:<200> but was:<403>`, and for the GET `Response header 'Access-Control-Allow-Origin' expected:<https://portfolio.example> but was:<null>` | Proven; positive witness, green when written |
| R7 | With the `Origin` of the API itself, csrf, login, me and logout are served in a row: 204, 204, 200 with the username, 204 | `AuthRoutesCorsTest#sameOriginAuthFlowIsServed` | MA7: `same-origin csrf: unexpected status … expected: <204> but was: <403>` | Same-origin non-regression witness, with the limit R7; green when written |

## Mutations

| # | Edit | Classes run | Red |
| --- | --- | --- | --- |
| MA1 | Registration on `/api/auth/**` removed | `AuthRoutesCorsTest`, `AuthCorsConfigTest` | 9 of 14: R1, R2, R3 (2), R5 (5) |
| MA2 | Registration moved after `/api/**` | the same 2 | 9 of 14, the same as MA1 |
| MA3 | Pattern narrowed to `/api/auth/me` | the same 2 | 6 of 14: R3 (2), R5 (4) |
| MA4 | Pattern widened to the whole API, as `/api/{*path}` | the same 2 and `CorsConfigTest` | 9 of 21: R5 (5), R6 (2), and `CorsConfigTest#allowedOriginGetEchoesThatOriginWithoutCredentials` and `#allowedOriginPreflightForGetAllowsGetOnly` |
| MA5 | The auth rule gets the configuration of `/api/**`, with the listed origins | the same 2 as MA1 | 9 of 14, the same as MA1 |
| MA6 | Registration removed **and** `POST` added to the methods of `/api/**`, in one edit | the same 2 | 12 of 14: those of MA1, R4 (2), and the preflight witness of R6 |
| MA7 | `permitAll` of `GET /api/auth/csrf` removed, outside CORS | `AuthRoutesCorsTest` | 1 of 9: R7 |

No mutation survived.

### Differences from the plan

- MA4: the plan wrote the pattern `/api/**`. The source stores its patterns
  in a `Map`, so the next registration, on that same pattern, would have
  overwritten the empty configuration, and MA4 would have been a copy of MA1
  (`DEDUIT` from the bytecode of `registerCorsConfiguration`, not run).
  `/api/{*path}` covers the same paths under another key.
- MA6: one more red than planned. The preflight witness of R6 also checks the
  exact method list, `Access-Control-Allow-Methods expected:<GET> but
  was:<GET,POST>`.

## Notes

- R3 reverses a tested behaviour on purpose. Until slice 10b,
  `AuthCorsConfigTest` expected ACAO on `/api/auth/csrf`: the former
  `preflightGetCsrfFromListedOriginIsAllowedWithoutCredentials` and
  `getCsrfFromListedOriginNeverAllowsCredentials`, cited by R22 in
  `docs/slice9-requirements.md`. Their role of positive witness moved to
  `/api/projects`, with the same assertions on the preflight.
- R4, defence in depth: a cross-origin POST is refused by the empty
  configuration of `/api/auth/**` and by the `GET`-only method list of
  `/api/**`. MA1 alone leaves R4 green; MA6 removes both layers. R5 proves
  the auth layer on its own.

## Behaviour before the change

The plan deduced the rows below from the configuration. A temporary test
class, deleted after the run and never committed, sent each request from a
listed origin before the change. All the rows are confirmed (`OBSERVE`), and
no response carried ACAC.

| Request | Observed before slice 10b |
| --- | --- |
| `POST /api/auth/login`, with or without the CSRF token | 403 `Invalid CORS request`, no ACAO |
| `POST /api/auth/logout`, with or without the CSRF token | 403 `Invalid CORS request`, no ACAO |
| Preflight of `GET /api/auth/me` | 200, ACAO |
| `GET /api/auth/me` with a valid cookie | 200 with the username, ACAO |
| `GET /api/auth/me` without a cookie | 401 `{"error":"unauthorized"}`, ACAO |
| Preflight of a `GET` on `/api/auth/unknown` and `/api/auth/login` | 200, ACAO |
| `GET /api/auth/unknown` and `GET /api/auth/login` | 403 with an empty body, ACAO |

One deduction stays open, for slice 13: that a browser sends no `Origin` with
a same-origin `GET` (`DEDUIT`, not observed). See the debts.

## Tests green when written

- R4 (2 cases): `/api/**` already refused a cross-origin POST. Proof: MA6.
- R6 (2 cases) and R7: witnesses, which pass by design before and after the
  change. They were seen red under MA4 (R6) and MA7 (R7).

The 9 other cases, R1, R2, R3 (2) and R5 (5), were red before the
implementation.

## Limits

- `LIMITE` R7: only the csrf step was seen red, since MA7 stops the test
  there. The steps login, me and logout are proven by the tests of these
  routes, which send no `Origin`:
  - login: `LoginEndpointTest#validLoginAnswersNoContentWithoutTokenInBody`,
    `#validLoginSetsOneAuthCookieWithEveryAttribute`;
  - me: `AuthMeSecurityTest#validCookieReturnsOnlyTheUsername`,
    `LoginEndpointTest#cookieFromLoginAuthenticatesMe`;
  - logout: `LogoutEndpointTest#logoutWithCsrfAnswersNoContentWithEmptyBody`,
    `CsrfRotationTest#afterLoginTheFrontendFetchesANewTokenAndLogsOutWithIt`.

  R7 stays a non-regression witness of CORS on the same origin.
- `LIMITE` R5: `testsupport.CorsSourceReader` reads the private field
  `configSource` of Spring's `CorsFilter`, as R35 of slice 10. If Spring
  renames it, the tests end in an error, never in a false green.
- `LIMITE`: the frontend was not run through the Vite proxy after the change.
  That it is not affected comes from its relative URLs and from the proxy
  without `changeOrigin`, guarded by `vite-proxy.spec.ts`.

## Debts

- Closed: `GET /api/auth/me` got ACAO from a listed origin, a debt of slice
  10 (R1, R2).
- Slice 13: smoke test of `GET /api/auth/csrf` and `GET /api/auth/me` through
  the production proxy. If Spring does not see the original scheme and host
  (`server.forward-headers-strategy`) and the browser sends `Origin`, the
  empty configuration refuses them.
