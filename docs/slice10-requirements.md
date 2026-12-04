# Slice 10 requirements traceability

Date: 2026-12-02
Slice: 10 (admin selection endpoints), group 1 (global protection of R19)
and group 2 (`GET /api/admin/repositories`, R9 to R22 below)

## Rule

Every row names at least one executable test, as `Classe#methode`. Test
method counts come from grep of the `@Test`, `@ParameterizedTest` and
`@RepeatedTest` annotations. Executed case counts come from the `<testcase>`
elements of the Maven surefire reports, per class. No commit hash is recorded
here, and no tracked document refers to an untracked file. The Mutation
column lists only mutations that were observed red. Mutations of group 1 are
numbered MG1 to MG6, plus MG3b, a replay of MG3. Each one was made on a clean
tree with `target/surefire-reports` emptied, only the named test classes were
run, the cause was read in the report, then the file was restored with
`git restore --worktree` and `git diff` was empty again. Decisions are in
`docs/decisions/0014-invalid-request-handling.md`.

Witness values are fixed, start with a marker (`rq10bodyprobe`,
`rq10rejectprobe`, `rq10typeprobe`, `rq10loginprobe`) and are searched whole
by marker and by a fragment of their suffix, ignoring case, in every captured
line, at every captured level, and in the response body.

## Counts

Backend, the 2 test classes added by group 1:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `InvalidRequestLoggingTest` | 5 | 0 | 0 | 5 |
| `ExceptionResolverLoggingLevelGuardTest` | 1 | 0 | 0 | 1 |
| Group 1 total | 6 | 0 | 0 | 6 |

The test-only probe `testsupport.JsonBodyProbeController` (`POST
/api/admin/json-probe`, cookie and CSRF required, 204 when the body is
accepted) is imported by `InvalidRequestLoggingTest` only.

Whole backend suite (`./mvnw test`): `Tests run: 569, Failures: 0, Errors: 0,
Skipped: 0` followed by `BUILD SUCCESS`; 79 surefire reports holding 569
`<testcase>` elements, none with a `<failure>` or an `<error>`. The group 1
delta is 6 cases over the slice 9b baseline of 563 cases. No existing test was
changed.

## Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R1 | An unreadable JSON body on any endpoint (proven on the test-only admin probe) gets exactly 400 `{"error":"invalid_request"}`; neither the logs nor the body hold the witness or a fragment of it | `InvalidRequestLoggingTest#unreadableBodyLeaksNothing` | MG1 (`@RestControllerAdvice` removed): WARN `DefaultHandlerExceptionResolver : Resolved [HttpMessageNotReadableException: JSON parse error: Unrecognized token 'x<marker>…'`, `expected: <0> but was: <1>` for the marker and the fragment, Boot `/error` body; MG2 (message written at WARN by the advice): line `InvalidRequestAdvice : JSON parse error: …`; MG3 and MG3b (message returned in the body): `response body quotes the marker` | Proven |
| R2 | A value rejected by validation (`MethodArgumentNotValidException`) gets the same 400, without the rejected value in the logs or the body | `InvalidRequestLoggingTest#rejectedValueLeaksNothing` | MG4 (exception removed from the advice): only red test of the run, `Resolved [MethodArgumentNotValidException: … rejected value [<marker>…]]`; MG1, MG2, MG3, MG3b | Proven |
| R3 | An unsupported Content-Type gets 400 `invalid_request` instead of 415, on the whole API, without the Content-Type in the logs or the body; Spring lowercases it, and the search ignores case | `InvalidRequestLoggingTest#unsupportedContentTypeLeaksNothing`; `LoginValidationTest#unreadableRequestIsTheGenericInvalidRequest` (cases `text/plain` and no Content-Type) | MG5 (exception removed from the advice): `expected: <400> but was: <415>` and `Resolved [HttpMediaTypeNotSupportedException: Content-Type 'application/x-<marker>…' is not supported]` for the probe, 415 for the 2 login cases; MG1, MG2, MG3, MG3b | Proven |
| R4 | The login keeps exactly its answer, now from the global handler: an unreadable body or a wrong Content-Type gets 400 `invalid_request`, and the unreadable body leaks nothing | `InvalidRequestLoggingTest#unreadableLoginBodyLeaksNothing`; `LoginValidationTest#unreadableRequestIsTheGenericInvalidRequest` (5 cases) | Identical answer: MG1 (the 5 cases of `LoginValidationTest` red, Boot body or 415, and `unreadableLoginBodyLeaksNothing` red on its body), MG3 and MG3b (the 5 cases of `LoginValidationTest` red, the body quotes the exception message). No leak: MG1 (`unreadableLoginBodyLeaksNothing` red with the WARN `Resolved [...]` quoting the marker), MG2 (line `InvalidRequestAdvice : JSON parse error: …`) | Proven, with the limit R4 |
| R5 | An unreadable login body takes no login attempt | `LoginRateLimitTest#unreadableBodiesTakeNoAttempt`, green without change | none in this group: not run under mutation here; proven in slice 9b by MR15 | Non-regression, with the limit R5 |
| R6 | The probe is reached with the cookie and the CSRF token used by R1 to R3, so that their 400 never comes from a 401 or a 403 | `InvalidRequestLoggingTest#acceptedBodyReachesTheProbe` (204); exact status 400 checked by every case | none: positive witness, green under MG1 to MG5 and MG3b | Witness |
| R7 | In the production configuration (`application.yml`, no test profile), the effective level of `org.springframework.web.servlet.mvc.support.DefaultHandlerExceptionResolver` is strictly above WARN | `ExceptionResolverLoggingLevelGuardTest#productionConfigurationKeepsTheExceptionResolverAboveWarn` | MG6 (line removed from `application.yml`): only red, `… must run strictly above WARN in production, effective level: INFO` | Proven |
| R8 | No failure message of the leak tests holds the witness unmasked | `InvalidRequestLoggingTest` (4 leak methods) | MG3 (message returned in the body): the defect observed, the `but was: <…>` that `assertEquals` appends to the body check showed the raw witness in the report; MG3b (MG3 replayed after the body check moved from `assertEquals` to `assertTrue` with a masked message): 9 tests red, as under MG3 (`unreadableBodyLeaksNothing`, `rejectedValueLeaksNothing`, `unsupportedContentTypeLeaksNothing`, `unreadableLoginBodyLeaksNothing`, and `LoginValidationTest#unreadableRequestIsTheGenericInvalidRequest` cases 1 to 5), and a case-insensitive search of the 4 markers and 4 fragments in the whole `target/surefire-reports` finds 0 occurrence | Proven |

## Limits

- `LIMITE` R4: `InvalidRequestLoggingTest#unreadableLoginBodyLeaksNothing`
  was green as soon as it was written, since the local handler of
  `AuthController` still protected the login. Its proof is MG1, run after the
  local handler was removed: the login case turns red with the WARN line.
- `LIMITE` R5: MG1 to MG3 prove that the login answer is unchanged, not that
  an unreadable body takes no attempt. `LoginRateLimitTest` was not run under
  mutation in this group. `LoginRateLimitTest#unreadableBodiesTakeNoAttempt`
  stayed green without change in the whole suite, and its proof is MR15 of
  slice 9b; the move of the 400 to the global handler has no mutation of its
  own for this requirement.
- `LIMITE` (capture): the capture witness is a WARN line written by the test
  itself through the resolver's logger. `InvalidRequestLoggingTest` sets that
  logger to WARN by property, so that the absences still mean something once
  the production configuration sets it to ERROR.
- MG2 needed a logger as well as the exception parameter: the mutation calls
  `LoggerFactory` by its full name inside the method, without adding a field
  or an import.
- MG3b was replayed with the corrected test staged but not yet committed. The
  rule for the following mutations is to mutate after the commit only.
- The fragment check of R3 first passed on a real leak: it compared the case,
  and Spring lowercases the Content-Type. The search now ignores case on both
  sides, and the Content-Type witness keeps a mixed case to prove it.
- Rule for the following groups: every endpoint that reads a body gets its own
  log test, with a fixed witness and a capture witness, on the model of
  `InvalidRequestLoggingTest`. The global handler is not a reason to skip it.

## Group 2: `GET /api/admin/repositories`

An authenticated admin reads every repository GitHub returns, as
`AdminRepositoryResponse` with exactly 6 fields (`id`, `name`, `description`,
`language`, `pushedAt`, `selected`), in the order of the public cards. A
repository is identified by its GitHub id. Mutations of group 2 are numbered
MR1 to MR16, plus MR13b, a replay of MR13, under the same protocol as group 1,
each run after the commit it targets.

The leak witness is `GithubLeakWitness.MESSAGE`, shared with
`ProjectsEndpointTest`. It is searched, ignoring case, through the 4 values
of `GithubLeakWitness.FORBIDDEN_FRAGMENTS`: `sentinel-upstream-detail` (the
marker), `internal.invalid`, `test-token` and `Authorization`. The last one is
not part of the witness: it is the name of the header that carries the token
at GitHub, searched as well, with a baseline of 0 file.

### Counts

Backend, the 4 test classes added by group 2:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `AdminRepositoriesSecurityTest` | 3 | 0 | 0 | 3 |
| `AdminRepositoriesEndpointTest` | 8 | 2 | 0 | 15 |
| `AdminRepositoryServiceTest` | 3 | 0 | 0 | 3 |
| `AdminRepositoriesCorsTest` | 4 | 0 | 0 | 4 |
| Group 2 total | 18 | 2 | 0 | 25 |

Whole backend suite (`./mvnw test`): `Tests run: 594, Failures: 0, Errors: 0,
Skipped: 0` followed by `BUILD SUCCESS`; 83 surefire reports holding 594
`<testcase>` elements, none with a `<failure>` or an `<error>`. The group 2
delta is 25 cases over the group 1 total of 569. No assertion of an existing
test was changed: `ProjectsEndpointTest` now reads its witness from
`GithubLeakWitness` and its order from the shared `PushedAtOrder`, with the
same checks.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R9 | Without a cookie: 401 `{"error":"unauthorized"}`, without `WWW-Authenticate` or `Set-Cookie`, and GitHub is never called | `AdminRepositoriesSecurityTest#withoutCookieIsGenericUnauthorizedWithoutCallingGithub` | MR1 (`permitAll` on the route before the protected paths): only red of its class, `Status expected:<401> but was:<200>` | Proven, green when written |
| R10 | With an invalid JWT or a JWT expired one second ago: the same 401, and GitHub is never called | `AdminRepositoriesSecurityTest#invalidJwtIsGenericUnauthorizedWithoutCallingGithub`, `#jwtExpiredOneSecondAgoIsGenericUnauthorizedWithoutCallingGithub` | MR2 (`timestampValidator(clock)` removed from `JwtConfig`): only the expired case red, `Status expected:<401> but was:<200>` | Expired case proven; invalid case with the limit R10; both green when written |
| R11 | With a valid cookie: 200, a JSON array where every element has exactly the 6 fields, values taken from GitHub; a repository with an `http` URL and null fields is still listed | `AdminRepositoriesEndpointTest#listsEveryGithubRepositoryWithExactlySixFields` | MR5 (`getHtmlUrl()` added to the record): `$[0].*` size 7; MR16 (https filter on `htmlUrl` in the service): size 1 instead of 2 | Proven |
| R12 | `selected` is `true` only for the selected ids | `AdminRepositoriesEndpointTest#marksOnlySelectedRepositoriesAsSelected`; `AdminRepositoryServiceTest#marksOnlySelectedIds` | MR3 (`selected` always `false`): both red, `"$[0].selected" expected:<true> but was:<false>` | Proven |
| R13 | GitHub is called even when nothing is selected | `AdminRepositoriesEndpointTest#callsGithubEvenWhenNothingIsSelected` | MR4 (empty list when the selection is empty): `collection size was <0>` instead of 2 | Proven |
| R14 | An empty GitHub list gives 200 and `[]` | `AdminRepositoriesEndpointTest#emptyGithubListIsAnEmptyArray` | none: green under MR4, where both branches give `[]` | Characterization |
| R15 | Sorted by `pushedAt` descending, null last, through the comparator shared with `/api/projects` | `AdminRepositoriesEndpointTest#sortsByPushedAtDescendingWithNullLast`; `AdminRepositoryServiceTest#sortsNewestFirstWithNullLast` | MR6 (`nullsFirst` in `PushedAtOrder`): both red, with `ProjectsEndpointTest#getProjectsSortsByPushedAtDescending` and R11, which holds a null `pushedAt`; MR7 (`.sorted(...)` removed from the admin service): the 2 tests of R15 only | Proven |
| R16 | A selected id that GitHub does not return is not listed | `AdminRepositoriesEndpointTest#selectedIdMissingFromGithubIsNotListed` | MR8 (missing ids added with null fields): size 2 | Proven |
| R17 | The 200 carries a `Cache-Control` containing `no-store` | `AdminRepositoriesEndpointTest#successIsNeverStored` | MR9 (`cacheControl` disabled): `Cache-Control` null | Proven, with the limit R17 |
| R18 | The 200 carries the CSP, `Referrer-Policy`, `nosniff` and `X-Frame-Options: DENY` | `AdminRepositoriesEndpointTest#successCarriesSecurityHeaders` | MR10 (CSP line removed): `Content-Security-Policy` null | Proven |
| R19 | From a listed origin, neither the GET with a valid cookie nor the preflight of a GET gets `Access-Control-Allow-Origin`, and both get 403; a listed origin still reads `/api/projects`, and a same-origin request with an `Origin` header still gets the admin list | `AdminRepositoriesCorsTest#getFromListedOriginHasNoAllowOrigin`, `#preflightFromListedOriginHasNoAllowOrigin`; witnesses `#listedOriginStillReadsProjects`, `#sameOriginRequestStillReachesAdminList` | MR11 (registration on `/api/admin/**` removed): the 2 R19 tests red, `Response should not contain header 'Access-Control-Allow-Origin'`; both witnesses green | Proven; witnesses green when written |
| R20 | `GithubUnavailableException` and `GithubRateLimitExceededException` give 503 `{"error":"github_unavailable"}`, as on `/api/projects` | `AdminRepositoriesEndpointTest#githubUnavailableIs503WithoutInternalDetails` (2 cases) | MR12 (rate limit removed from the 503 handler): case [2] only, `expected: <503> but was: <502>`; MR13, MR13b and MR14: the 2 cases | Proven |
| R21 | Every other `GithubApiException` gives 502 `{"error":"github_error"}` | `AdminRepositoriesEndpointTest#otherGithubFailuresAre502WithoutInternalDetails` (5 cases) | MR13, MR13b and MR14: the 5 cases | Proven |
| R22 | The 503 and 502 bodies hold no fragment of the witness, no exception type and no `Retry-After`; neither the failure messages nor the captured output of the R20 and R21 tests hold the witness unmasked | R20 and R21 (7 cases): body checked with `assertTrue` and a masked message, status matcher and `performMasked` showing the masked cause chain, `@AutoConfigureMockMvc(print = MockMvcPrint.NONE)` | MR13 (handler bodies return `exception.getMessage()`): 7 red, masked messages, but the search found the witness in the `<system-out>` of the report, printed by MockMvc on failure; MR13b (MR13 replayed after `print = NONE` and `performMasked`): 7 red, search 0 file for each of the 4 values; MR14 (advice limited to `ProjectController`): 7 failures, not errors, from `performMasked`, search 0 file for each of the 4 values | Proven |

Duplicate GitHub ids are listed once, keeping the first occurrence:
`AdminRepositoryServiceTest#duplicateGithubIdsAreListedOnce`, with a first
occurrence older than the second, so that a sort cannot keep the right one by
chance. MR15 (duplicates kept): 2 elements instead of 1.

### Tests green when written

- R9 and R10 (3 cases): the protected paths of slice 9 already covered
  `/api/admin/**`. Proofs: MR1 for R9, MR2 for the expired case of R10.
- The 2 witnesses of R19: they pass by design before and after the change.
  Their role is to stay green under MR11, which they did.
- R17 was expected green, since Spring Security writes `no-store` by default,
  but it was red when written: it checks the 200 before the header, and the
  route did not exist yet. Its proof is MR9.

### Limits

- `LIMITE` R10: the case `not-a-jwt` has no mutation of its own. A malformed
  token is rejected by the decoder, as on `/api/auth/me`, and that path is
  covered by `AuthMeSecurityTest`; it is a non-regression here.
- `LIMITE` R17: `no-store` comes from the Spring Security default, not from
  an explicit setting. MR9 proves that the test sees it disappear.
- MR5 deviates in form: a 7th record component would break the compilation of
  the service tests, so the mutation adds a `getHtmlUrl()` accessor, which
  Jackson serializes as a 7th field.
- The log test required for every endpoint that reads a body (group 1 rule)
  does not apply: `GET /api/admin/repositories` reads no body.

### Debts

- For the slice closing: `ProjectsEndpointTest` still has a helper that shows
  the response body unmasked in its failure messages, and it keeps the
  MockMvc print on failure, which writes the whole response to the captured
  output.
- Slice 10b: `GET /api/auth/me` still gets `Access-Control-Allow-Origin` from
  a listed origin. The risk is low, since no response allows credentials, so
  a browser cannot read a credentialed cross-origin answer. To handle with its
  own tests and its own mutation.
- Slice 13: behind an HTTPS reverse proxy, Spring must read the original
  scheme and host (`server.forward-headers-strategy`). Otherwise the admin PUT
  and DELETE requests, for which the browser always sends `Origin`, would look
  cross-origin and be rejected by the CORS configuration without any origin.
