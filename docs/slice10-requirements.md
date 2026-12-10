# Slice 10 requirements traceability

Date: 2026-12-02
Slice: 10 (admin selection endpoints), group 1 (global protection of R19),
group 2 (`GET /api/admin/repositories`, R9 to R22 below), group 3
(`PUT /api/admin/repositories/{id}/selection`, R23 to R35 below), group 4
(`DELETE /api/admin/repositories/{id}/selection`, R36 to R48 below) and
group 5 (closing, R49 and R50 below)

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
  output. Closed in group 5 (R50).
- Slice 10b: `GET /api/auth/me` still gets `Access-Control-Allow-Origin` from
  a listed origin. The risk is low, since no response allows credentials, so
  a browser cannot read a credentialed cross-origin answer. To handle with its
  own tests and its own mutation. Closed in slice 10b
  (`docs/slice10b-requirements.md`, R1 and R2).
- Slice 13: behind an HTTPS reverse proxy, Spring must read the original
  scheme and host (`server.forward-headers-strategy`). Otherwise the admin PUT
  and DELETE requests, for which the browser always sends `Origin`, would look
  cross-origin and be rejected by the CORS configuration without any origin.

## Group 3: `PUT /api/admin/repositories/{id}/selection`

An authenticated admin adds one of my repositories to the selection: no
body, the session cookie and the CSRF token required, 204 without a body.
The checks run in this order: 401 (session), 403 (CSRF), 400 (id), GitHub
(404, 503, 502), then the write; nothing is written when any of them
refuses. The id is received as a `String` and accepted only as
`[1-9][0-9]{0,18}` in ASCII digits within the `long` range. The GitHub check
goes through the same cached `GithubApiClient` as the admin list. Mutations
of group 3 are numbered MP1 to MP14, plus MP11b, MP11c, MP12a and MP12b, and
a counter-proof C1, under the same protocol as group 1, each run after the
commit it targets. Decisions are in
`docs/decisions/0006-selection-persistence.md` (amendment of slice 10).

The leak witness and its 4 searched values are those of group 2. The search
is replayable from `backend/` after a run:

```bash
for v in sentinel-upstream-detail internal.invalid test-token; do printf '%s: ' "$v"; grep -rilF -- "$v" target/surefire-reports | wc -l; done
grep -rioE 'authorization[a-z]*' target/surefire-reports | grep -viE ':authorizationfilter$' | wc -l
```

The second command counts the occurrences of `Authorization` other than the
class name `AuthorizationFilter`, which Spring Security writes in the startup
logs and stack traces of existing classes (5 files on the whole suite). On
the whole suite after group 3, every count is 0.

### Counts

Backend, the 3 test classes added by group 3 and the 3 classes it extends:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `AdminSelectionSecurityTest` (new) | 5 | 0 | 0 | 5 |
| `AdminSelectionEndpointTest` (new) | 4 | 3 | 0 | 18 |
| `AdminSelectionRaceTest` (new) | 1 | 0 | 0 | 1 |
| `AdminRepositoryServiceTest` (2 added) | 5 | 0 | 0 | 5 |
| `AdminRepositoriesCorsTest` (3 added) | 7 | 0 | 0 | 7 |
| `RepositorySelectionRepositoryTest` (1 added) | 4 | 0 | 0 | 4 |
| Group 3 delta | 15 | 3 | 0 | 30 |

Whole backend suite (`./mvnw test`): `Tests run: 624, Failures: 0, Errors: 0,
Skipped: 0` followed by `BUILD SUCCESS`; 86 surefire reports holding 624
`<testcase>` elements. The group 3 delta is 30 cases over the group 2 total
of 594. The masked checks of `AdminRepositoriesEndpointTest` moved to
`GithubFailureAssertions` without any change of behaviour, so that
`AdminSelectionEndpointTest` shares them; no assertion of an existing test
was changed.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R23 | Without a cookie, with a valid CSRF token: 401 `{"error":"unauthorized"}`, without `WWW-Authenticate` or `Set-Cookie`; GitHub is never called and no row is written | `AdminSelectionSecurityTest#withoutCookieIsGenericUnauthorizedWithoutGithubOrWrite` | MP8 (`permitAll` on the PUT before the protected paths): only red of its class, `Status expected:<401> but was:<404>` | Proven, green when written |
| R24 | With an invalid JWT or a JWT expired one second ago, with a valid CSRF token: the same 401, no GitHub call, no row | `AdminSelectionSecurityTest#invalidJwtIsGenericUnauthorizedWithoutGithubOrWrite`, `#jwtExpiredOneSecondAgoIsGenericUnauthorizedWithoutGithubOrWrite` | MP9 (`timestampValidator(clock)` removed): only the expired case red, `Status expected:<401> but was:<404>` | Expired case proven; invalid case with the limit R10; both green when written |
| R25 | With a valid cookie and no CSRF token: 403, no GitHub call, no row. With neither the cookie nor the token: 403 too, observed, not assumed | `AdminSelectionSecurityTest#validCookieWithoutCsrfTokenIsForbiddenWithoutGithubOrWrite`, `#withoutCookieAndWithoutCsrfTokenIsRejectedWithoutGithubOrWrite` | MP10 (CSRF ignored on `/api/admin/**`): both red; with the cookie `Status expected:<403> but was:<404>`; without either, `observed status 401, body: {"error":"unauthorized"}`, the 401 predicted before the run | Proven, with the note R25; green when written |
| R26 | An id among my GitHub repositories: 204 without a body, exactly one row holding that id | `AdminSelectionEndpointTest#selectsAnExistingRepository` | MP12a (`@PostLoad` removed): red through the selection left by `deleteAll()`, `exactly one row ==> expected: <1> but was: <5>` | Red when written; behaviour of the endpoint itself |
| R27 | An id already selected: 204, still one row, and no write is even attempted | `AdminSelectionEndpointTest#selectingAnAlreadySelectedRepositoryKeepsOneRowWithoutWriting` | MP14 (`existsById` removed from `add`): `NeverWantedButInvoked: repositorySelectionRepository.save(...)`; `RepositorySelectionServiceTest#addingSameGithubIdTwiceKeepsOneRow` red as well, `DuplicateKeyException` | Proven |
| R28 | `abc`, `0`, `-1`, `9223372036854775808`, `+5`, `007` and `٤٢` get 400 `{"error":"invalid_request"}`, without a GitHub call or a row | `AdminSelectionEndpointTest#invalidIdIsGenericBadRequestWithoutGithubOrWrite` (7 cases) | MP3 (GitHub called before the id is parsed): the 7 cases, `NoInteractionsWanted`, statuses still 400; MP13 (pattern replaced by `parseLong` and `> 0`): cases [5] to [7] only, `expected: <400> but was: <404>` | Proven |
| R29 | An id absent from my GitHub repositories: 404 `{"error":"repository_not_found"}` as JSON, no row. The JSON body tells it apart from the 404 of a missing route | `AdminSelectionEndpointTest#idAbsentFromGithubIsNotFoundWithoutWrite` | MP1 (GitHub check removed): `expected: <404> but was: <204>`; MP4 (write before the check): `no row may be written ==> expected: <0> but was: <1>`, status unchanged | Proven |
| R30 | `GithubUnavailableException` and `GithubRateLimitExceededException` give 503 `{"error":"github_unavailable"}`, without any fragment of the witness, and no row | `AdminSelectionEndpointTest#githubUnavailableIs503WithoutWrite` (2 cases) | MP1: `expected: <503> but was: <204>`; MP4: `no row may be written ==> expected: <0> but was: <1>` | Proven |
| R31 | Every other `GithubApiException` gives 502 `{"error":"github_error"}`, without any fragment of the witness, and no row | `AdminSelectionEndpointTest#otherGithubFailuresAre502WithoutWrite` (5 cases) | MP1: `expected: <502> but was: <204>`; MP4: `no row may be written ==> expected: <0> but was: <1>` | Proven |
| R32 | A row inserted and committed by another transaction between the check and the write: 204, one row. The violation is real: under MP2 it is the H2 23505 on `PK_REPOSITORY_SELECTION`, raised at the commit of `add()` | `AdminSelectionRaceTest#rowInsertedBetweenCheckAndWriteIsAbsorbed` | MP2 (absorption removed): cause chain `DataIntegrityViolationException` <- `ConstraintViolationException` <- `JdbcSQLIntegrityConstraintViolationException … PK_REPOSITORY_SELECTION … [23505-240]`, and the `JpaTransactionManager` DEBUG log shows `rollback after commit exception` on the transaction of `add()`; MP7 (`@Transactional` on `select`): the same 23505, raised at the commit of the outer transaction `AdminRepositoryService.select`, after the catch | Proven, with the counter-proof C1 |
| R33 | Only the unique violation (SQLState 23505) is absorbed; any other `DataIntegrityViolationException` propagates unchanged | `AdminRepositoryServiceTest#primaryKeyViolationIsAbsorbed`, `#otherIntegrityViolationPropagates` | MP2: `primaryKeyViolationIsAbsorbed` red, `Unexpected exception thrown`; MP6 (every violation absorbed): `otherIntegrityViolationPropagates` red, `nothing was thrown` | Proven |
| R34 | The 204 carries a `Cache-Control` containing `no-store` | `AdminSelectionEndpointTest#selectionIsNeverStored` | MP5 (`cacheControl` disabled): `Cache-Control … but: was null` | Proven, with the limit R17 |
| R35 | From a listed origin, the preflight of the PUT gets 403 without `Access-Control-Allow-Origin`; the CORS source of the security chain answers the PUT path with the admin configuration, which allows no origin; a same-origin PUT with the cookie and the token gets 204 | `AdminRepositoriesCorsTest#selectionPreflightFromListedOriginHasNoAllowOrigin`, `#adminCorsRuleCoversTheSelectionPath`; witness `#sameOriginSelectionIsServed` | MP11 (admin registration removed): `adminCorsRuleCoversTheSelectionPath` red, `no origin may be allowed on the selection path ==> expected: <null> but was: <https://portfolio.example>`, the 2 R19 tests red; MP11b (admin registration removed and `PUT` added to `/api/**`): `selectionPreflightFromListedOriginHasNoAllowOrigin` red, `Response should not contain header 'Access-Control-Allow-Origin'` | Proven, with the note R35; preflight and source test green when written |

Persistence of new selections, needed by R32, and deletion of a loaded
selection, needed by group 4: `RepositorySelectionRepositoryTest#loadedSelectionIsDeleted`
(MP12a, `@PostLoad` removed: `expected: <0> but was: <1>`) and
`RepositorySelectionServiceTest#removeDeletesSelection` (MP12b, `@PrePersist`
removed: `expected: <[]> but was: <[42]>`, only red of the 5 classes run).
Under MP12a, the `deleteAll()` of the `@BeforeEach` methods deleted nothing
as well: 32 more cases of `AdminSelectionEndpointTest`,
`AdminRepositoriesEndpointTest` and `ProjectsEndpointTest` were red, on
leftover rows or on a 23505 when a test inserted its selection again.

### Counter-proof

C1 (absorption removed and `isNew()` always `false`, so `save` merges again):
`AdminSelectionRaceTest` stays green. The merge reads the row the competing
transaction committed, sends no insert, and no violation occurs. Without
`Persistable`, R32 would pass without the absorption it is meant to prove.

### Notes

- R25: without the cookie and without the CSRF token, the observed status is
  403. The order 401 then 403 holds only when the CSRF token is present: the
  CSRF filter runs before the authentication. Under MP10, this case became
  401, as predicted before the run.
- R35, defence in depth: a cross-origin PUT is refused by two layers, the
  empty configuration registered on `/api/admin/**` and the `GET`-only method
  list of `/api/**`. Each layer alone is enough: MP11 alone leaves the
  preflight test green, and MP11c (`PUT` added to `/api/**` alone) leaves the
  whole class green, 7 out of 7. MP11b removes both layers and kills the end
  to end test; `adminCorsRuleCoversTheSelectionPath` proves the admin layer
  on its own.
- MP8 and MP9 fail on 404, not on a 200: the request passes the security
  chain and reaches the controller, whose GitHub client is a mock returning
  an empty list by default, so the id is not found.

### Tests green when written

- R23, R24 (2 cases) and R25 (2 cases): `/api/admin/**` already required the
  cookie and the CSRF token. Proofs: MP8, MP9 (expired case), MP10.
- The preflight of R35 and `adminCorsRuleCoversTheSelectionPath`: the admin
  CORS rule already covered `/api/admin/**`. Proofs: MP11b and MP11.
- `RepositorySelectionRepositoryTest#loadedSelectionIsDeleted`: deletion of a
  loaded entity already worked under `merge`. Proof: MP12a.

### Limits

- `LIMITE` R24: the case `not-a-jwt` has no mutation of its own, as R10.
- `LIMITE` R29: the GitHub check goes through the cached client. A repository
  created on GitHub a moment ago can get 404 until the cache entry expires.
- `LIMITE` R35: `adminCorsRuleCoversTheSelectionPath` reads the private field
  `configSource` of Spring's `CorsFilter`, an internal detail. If Spring
  renames it, the test ends in an error, never in a false green. Exposing the
  source as a bean in `SecurityConfig` was rejected: a change to the security
  configuration for little gain.
- `LIMITE` R32: the race is made deterministic by a Mockito answer on the
  repository. For a Spring Data repository, a JDK proxy, `@MockitoSpyBean`
  builds a mock that delegates to the real bean, not a Mockito spy; the test
  first proves the delegation with a row written by JDBC and read through
  the mock. Under PostgreSQL, a concurrent insert not yet committed would
  make the second insert wait, then fail with the same 23505; this was not
  run.
- MP6 deviates in form: the call `isUniqueViolation(exception);` is kept with
  its result ignored, so that the method stays used.
- MP2 and MP7: the location of the exception was read in the
  `JpaTransactionManager` DEBUG log, enabled for that run only with
  `LOGGING_LEVEL_ORG_SPRINGFRAMEWORK_ORM_JPA=DEBUG`. A class-level variable
  does not work, since Spring Boot lowercases the names of environment
  variables and logger names are case-sensitive.

## Group 4: `DELETE /api/admin/repositories/{id}/selection`

An authenticated admin removes a repository from the selection: no body,
the session cookie and the CSRF token required, 204 without a body whether
the id was selected or not. The checks run in this order: 401 (session),
403 (CSRF), 400 (id), then the deletion. The id gets the same check as the
PUT, through the same private `parseId`. GitHub is never called, so neither
a GitHub failure nor a repository deleted at GitHub can keep a selection.
The deletion is one statement, `RepositorySelectionRepository#deleteSelection`.
Mutations of group 4 are numbered MD1 to MD14, plus MD1b, MD2b and MD6b,
replays against a later test, under the same protocol as group 1, each run
after the commit it targets. Decisions are in
`docs/decisions/0006-selection-persistence.md` (amendment of group 4).

The cache question was settled before the code: the cached client holds the
GitHub list only, keyed by owner, and `ProjectService` reads the selection
from the database on every request. A PUT or a DELETE is therefore visible
on the next `GET /api/projects`, without any eviction (R48).

The leak witness, its 4 searched values and the replayable search are those
of group 3. After every mutation that turned the end-to-end test or a
witness test red (MD1, MD2b, MD14), and on the whole suite after group 4,
every count is 0.

### Counts

Backend, the 4 test classes added by group 4 and the 4 classes it extends:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `AdminDeselectionEndpointTest` (new) | 6 | 2 | 0 | 15 |
| `AdminDeselectionSecurityTest` (new) | 5 | 0 | 0 | 5 |
| `AdminDeselectionRaceTest` (new) | 1 | 0 | 0 | 1 |
| `SelectionLifecycleEndToEndTest` (new) | 1 | 0 | 0 | 1 |
| `RepositorySelectionServiceTest` (3 added) | 9 | 1 | 0 | 11 |
| `RepositorySelectionRepositoryTest` (1 added) | 5 | 0 | 0 | 5 |
| `AdminRepositoryServiceTest` (1 added) | 6 | 0 | 0 | 6 |
| `AdminRepositoriesCorsTest` (2 added) | 9 | 0 | 0 | 9 |
| Group 4 delta | 20 | 2 | 0 | 29 |

Whole backend suite (`./mvnw test`): `Tests run: 653, Failures: 0, Errors: 0,
Skipped: 0` followed by `BUILD SUCCESS`; 90 surefire reports holding 653
`<testcase>` elements, none with a `<failure>` or an `<error>`. The group 4
delta is 29 cases over the group 3 total of 624. No assertion of an existing
test was changed; `RepositorySelectionService.remove` changed its
implementation, and its existing tests stayed green.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R36 | A selected id: 204 without a body; JDBC sees its row deleted and the other row kept; GitHub is not called | `AdminDeselectionEndpointTest#deselectsASelectedRepository` | MD2 (`remove` emptied): `the selected row must be deleted ==> expected: <0> but was: <1>`; MD13 (`@Transactional` removed from `remove`): `TransactionRequiredException`; MD1 (GitHub called in `deselect`): `No interactions wanted here` | Red when written (405); proven |
| R37 | Idempotent: a never selected id and a second DELETE both get 204, rows unchanged | `AdminDeselectionEndpointTest#deselectingANeverSelectedIdIsNoContent`, `#deselectingTwiceIsNoContent` | MD2: the second test, `the row must stay deleted ==> expected: <0> but was: <1>`; MD1 and MD13: both | Proven |
| R38 | An id selected but no longer returned by GitHub: 204, the row is deleted | `AdminDeselectionEndpointTest#deselectsAnOrphanSelection` | MD2: `the orphan row must be deleted ==> expected: <0> but was: <1>`; MD1; MD13 | Proven |
| R39 | GitHub is never called, so a GitHub failure never reaches the DELETE: 204 even when the client would throw the witness, with no body and the checks masked | `AdminDeselectionEndpointTest#githubFailureNeverReachesTheDeselection` (2 cases); `AdminRepositoryServiceTest#deselectRemovesWithoutCallingGithub`; `verifyNoInteractions` in R36 to R38 | MD1: 7 red, `NoInteractionsWanted` and, for the 2 cases, `resolved exception: …GithubUnavailableException: <witness> https://<witness>/v1 token=<witness> ==> expected: <204> but was: <503>` (`<502>` for the second); search 0 file for each of the 4 values | Proven, with the note MD1b |
| R40 | `abc`, `0`, `-1`, `9223372036854775808`, `+5`, `007` and `٤٢` get 400 `{"error":"invalid_request"}`, no GitHub call, and the rows 5, 7 and 42 that a lenient parse would target are all kept | `AdminDeselectionEndpointTest#invalidIdIsGenericBadRequestWithoutGithubOrDelete` (7 cases) | MD3 (pattern replaced by `parseLong` and `> 0`): cases [5] to [7], `resolved exception: none ==> expected: <400> but was: <204>` | Proven |
| R41 | The PUT and the DELETE share the same id check, not a copy | R28 and R40 together | MD3: in the same run, PUT cases [5] to [7] (`RepositoryNotFoundException`, `expected: <400> but was: <404>`) and DELETE cases [5] to [7] red | Proven |
| R42 | Without a cookie, with an invalid JWT or a JWT expired one second ago (with a valid CSRF token): 401 `{"error":"unauthorized"}` without `WWW-Authenticate` or `Set-Cookie`; with a valid cookie and no CSRF token: 403; with neither: 403, observed then asserted exactly. In every case no GitHub call and the row is kept | `AdminDeselectionSecurityTest` (5 methods) | MD7 (`permitAll` on the DELETE): no cookie, `Status expected:<401> but was:<204>`; MD8 (`timestampValidator(clock)` removed): expired case, `expected:<401> but was:<204>`; MD9 (CSRF ignored on `/api/admin/**`): cookie without token `expected:<403> but was:<204>`, neither `observed status 401, body: {"error":"unauthorized"} ==> expected: <403> but was: <401>` | Proven; invalid JWT with the limit R10; green when written |
| R43 | The 204 carries a `Cache-Control` containing `no-store` | `AdminDeselectionEndpointTest#deselectionIsNeverStored` | MD10 (`cacheControl` disabled): `Cache-Control … but: was null` | Proven, with the limit R17 |
| R44 | The 204 carries the CSP, `Referrer-Policy: no-referrer`, `nosniff` and `X-Frame-Options: DENY` | `AdminDeselectionEndpointTest#deselectionCarriesSecurityHeaders` | MD11 (CSP line removed): `Content-Security-Policy expected:<default-src 'none'; …> but was:<null>` | Proven, with the limit R44 |
| R45 | From a listed origin, the preflight of the DELETE gets 403 without `Access-Control-Allow-Origin`; a same-origin DELETE with the cookie and the token gets 204 | `AdminRepositoriesCorsTest#deselectionPreflightFromListedOriginHasNoAllowOrigin`; witness `#sameOriginDeselectionIsServed`; `#adminCorsRuleCoversTheSelectionPath` | MD12 (admin registration removed **and** `DELETE` added to `/api/**`, one edit): the DELETE preflight, `Response should not contain header 'Access-Control-Allow-Origin'`, the source test `expected: <null> but was: <https://portfolio.example>`, and the 2 R19 tests | Proven, with the note R45; green when written |
| R46 | A row deleted and committed by another transaction just before the request's own deletion: 204, 0 row | `AdminDeselectionRaceTest#rowDeletedConcurrentlyIsStillNoContent` | MD4 (`remove` back to `findById` then `delete`): `ServletException` <- `ObjectOptimisticLockingFailureException` <- `StaleObjectStateException` <- `StaleStateException: Unexpected row count (expected row count 1 but was 0) [delete from repository_selection where github_id=?]` | Red when written (405); proven, with the limit R46 |
| R47 | Through a real server, a real login and the CSRF token: `GET /api/projects` gives `[7]`, then `[7, 42]` after the PUT, then `[7]` after the DELETE | `SelectionLifecycleEndToEndTest#selectionChangesReachThePublicListThroughTheCache` | MD2b (MD2 replayed against this test): `public list after the DELETE ==> expected: <[7]> but was: <[7, 42]>`; search 0 file | Proven; green when written |
| R48 | GitHub is called once for the whole run of R47: the cache holds the GitHub list, never the filtered result, and needs no eviction | same test | MD14 (raw client wired instead of the cached one): `GitHub calls over the whole run … ==> expected: <1> but was: <4>`; search 0 file | Proven; green when written |

Persistence of the removal, below the endpoint:

- `RepositorySelectionRepositoryTest#deleteSelectionCountsDeletedRows`: rows
  written and counted by JDBC; the query returns 1, then 0, and the other
  row is kept. Red when written (the method did not exist); no mutation of
  its own, MD2 removes the call to it rather than the query.
- `RepositorySelectionServiceTest#removedSelectionIsNotFoundInTheSameTransaction`:
  MD5 (`clearAutomatically = false`), only red of its class, `a removed
  selection is still served ==> expected: <false> but was: <true>`.
- `RepositorySelectionServiceTest#pendingAdditionSurvivesARemovalEvenWithCommitFlushMode`:
  MD6b (`flushAutomatically = false`), only red of its class, `the pending
  addition of 7 was lost ==> expected: <1> but was: <0>`.
- `RepositorySelectionServiceTest#pendingAdditionSurvivesARemovalInTheSameTransaction`
  (flush mode AUTO): kept as a guard; green under MD6 and MD6b.

### Survivors and counter-proofs

- MD6 (`flushAutomatically = false`, before the COMMIT test existed): the
  whole class stayed green. The Hibernate SQL log showed the pending insert
  sent before the delete statement: in flush mode AUTO, Hibernate flushes
  the tables a DML query touches on its own. The COMMIT test was added, and
  MD6b killed the same mutation.
- MD1b (MD1 replayed against `SelectionLifecycleEndToEndTest`): survives,
  wanted. The extra call goes through the cached client, already filled by
  the first GET, so WireMock sees no extra request. The end-to-end test
  cannot observe R39; it proves R47 and R48. R39 is proven at the right
  level by MD1 (`verifyNoInteractions`, 7 red).

### Notes

- R42: under MD9 the case without the cookie and without the token became
  401: the CSRF filter runs before the authentication, as observed on the
  PUT (R25).
- R45, defence in depth: as for the PUT (R35), a cross-origin DELETE is
  refused by the empty configuration of `/api/admin/**` and by the `GET`-only
  method list of `/api/**`. MD12 removes both layers in one edit. The CORS
  source picks its configuration by path only, so
  `adminCorsRuleCoversTheSelectionPath` covers the DELETE path as it is,
  without a DELETE case of its own.
- MD13: the `TransactionRequiredException` is raised by the explicit flush
  of `deleteSelection` (`flushAutomatically`), before the statement runs.
  Six cases end in an error rather than a failure: they call MockMvc
  directly, which rethrows; their whole cause chain is in the report.

### Tests green when written

- R42 (5 cases): `/api/admin/**` already required the cookie and the CSRF
  token, and the security chain answers before the missing route. Proofs:
  MD7, MD8, MD9.
- R45 (2 cases): the admin CORS rule already covered the path. Proof: MD12.
- R47 and R48: written after the code of the DELETE. Proofs: MD2b, MD14.
- The 3 service tests of the removal: the read then delete of the former
  `remove` already met them. Proofs: MD5, MD6b.

### Limits

- `LIMITE` R44: only the CSP line was mutated. `Referrer-Policy`, `nosniff`
  and `X-Frame-Options` are checked but have no mutation of their own here.
  Lifted in group 5: MC2 to MC4 mutate each of them.
- `LIMITE` R46: the 500 of a read then delete under a race is not observed:
  MockMvc rethrows the exception instead of producing a status. In a
  container, the error dispatch would answer 500; not run. The race was
  only run on H2.
- `LIMITE` R42: the case `not-a-jwt` has no mutation of its own, as R10.

### Debts

- For the slice closing: the PUT has no test of the security headers after
  its 204 (R34 checks `no-store` only), while the DELETE has one (R44).
  Closed in group 5 (R49).

## Group 5: closing

Group 5 adds no production code. It closes the debts and the limit left by
the previous groups: the security headers of the PUT (R49), the leak witness
in the failure reports of `ProjectsEndpointTest` (R50), and a mutation for
each security header (limit R44). The expected CSP of the 8 test classes that
checked it is now one constant, `testsupport.ExpectedSecurityHeaders.API_CSP`,
written in the test sources rather than read from `SecurityConfig`: a test
that reused the production value would follow any change to it. Mutations of
group 5 are numbered MC1 to MC7, under the same protocol as group 1, each run
after the commit it targets, except MC5, run before the fix it proves
necessary.

### Counts

Backend, the classes changed by group 5:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `AdminSelectionEndpointTest` (1 added) | 5 | 3 | 0 | 19 |
| `ProjectsEndpointTest` (3 methods rewritten, none added) | 9 | 1 | 0 | 14 |
| Group 5 delta | 1 | 0 | 0 | 1 |

The 8 classes that held a copy of the CSP now import the shared constant,
with no other change. Whole backend suite (`./mvnw test`): `Tests run: 654,
Failures: 0, Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`; 90 surefire
reports holding 654 `<testcase>` elements. The group 5 delta is 1 case over
the group 4 total of 653.

The 3 GitHub failure methods of `ProjectsEndpointTest` (7 cases) were
rewritten on purpose, to close the debt of group 2. No check was dropped:
status, JSON content type, exact body, the 4 forbidden values, the exception
type and the absence of `Retry-After` are all checked by
`GithubFailureAssertions#assertGenericFailure`, the values and the type now
ignoring case.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R49 | The 204 of the PUT carries the CSP, `Referrer-Policy: no-referrer`, `nosniff` and `X-Frame-Options: DENY`; the 204 is checked first | `AdminSelectionEndpointTest#selectionCarriesSecurityHeaders` | MC1 (CSP line removed): `Content-Security-Policy expected:<default-src 'none'; …> but was:<null>`; MC2 (`NO_REFERRER` changed to `SAME_ORIGIN`): `expected:<no-referrer> but was:<same-origin>`; MC3 (`deny()` changed to `sameOrigin()`): `expected:<DENY> but was:<SAMEORIGIN>`; MC4 (`nosniff` disabled): `expected:<nosniff> but was:<null>` | Proven; green when written |
| R50 | The 7 GitHub failure cases of `GET /api/projects` get the generic 503 or 502 body; neither the failure messages nor the captured output hold the witness unmasked, and a failure before any assertion ends as a masked failure, not an error | `ProjectsEndpointTest#githubUnavailableReturns503WithoutInternalDetails`, `#githubRateLimitReturns503WithoutInternalDetails`, `#otherGithubFailuresReturn502WithoutInternalDetails` (5 cases); `@AutoConfigureMockMvc(print = MockMvcPrint.NONE)` | MC5 (handler bodies return `exception.getMessage()`, run before the fix): the debt observed, 7 red, and the search found the 3 witness values in 2 files, the text and XML reports of the class, inside the 7 `<failure>` messages (`but was` of `content().string`) and the 7 `<system-out>` (MockMvc print); MC6 (MC5 replayed after the fix): 7 red, masked messages `expected response body {"error":"github_…"}, got: {"error":"<witness> …"}`, search 0 file for each of the 4 values; MC7 (advice limited to `AdminRepositoryController`): 7 failures, no error, from `performMasked`, `request failed before any assertion: … GithubUnavailableException: <witness> …`, search 0 file for each of the 4 values | Proven |

MC1 to MC4 were each run against the 9 classes that check the 4 headers:
`AdminSelectionEndpointTest`, `AdminDeselectionEndpointTest`,
`AdminRepositoriesEndpointTest`, `AuthSecurityHeadersTest`,
`RateLimitSecurityHeadersTest`, `SecurityHeadersTest`,
`SecurityHeadersContainerTest`, `CorsConfigTest` and `CorsDefaultConfigTest`.
Each one turned exactly the predicted 28 cases out of 76 red, all failures,
no error. Besides R49, they include R18
(`AdminRepositoriesEndpointTest#successCarriesSecurityHeaders`) and R44
(`AdminDeselectionEndpointTest#deselectionCarriesSecurityHeaders`). The 2
cases that stayed green, the `requestWithoutOriginIsNotTreatedAsCors` methods
of the 2 CORS classes, check no security header. MC2 to MC4 change a value
instead of removing the line: the default headers of Spring Security include
`nosniff` and `X-Frame-Options: DENY`, so a removed line could leave the
header in place and prove nothing. That removal was not run.

### Tests green when written

- R49: the security headers are set for every response by `SecurityConfig`,
  as for the DELETE. Proofs: MC1 to MC4.
- R50: the rewritten checks pass on the correct code by design. Proofs: MC5
  for the debt, MC6 and MC7 for the fix.

### Slice summary

Survivors, all wanted and explained in their group:

- MP11c (`PUT` added to the method list of `/api/**` alone): defence in
  depth, the empty admin CORS configuration refuses on its own (note R35).
- MD1b (MD1 replayed against `SelectionLifecycleEndToEndTest`): the extra
  GitHub call goes through the cache and cannot be seen there; R39 is proven
  by MD1.
- MD6 (`flushAutomatically = false`): survived in flush mode AUTO, where
  Hibernate flushes on its own; killed as MD6b by the COMMIT mode test.

Rows without a mutation of their own:

- R5: non-regression, proven by MR15 of slice 9b (limit R5).
- R6: positive witness of the probe; its role is to stay green under MG1 to
  MG5, which it did.
- R14: characterization, green under MR4, where both branches give `[]`.
- The invalid JWT cases of R10, R24 and R42 (`not-a-jwt`): non-regression of
  the decoder path, covered by `AuthMeSecurityTest`.

Not applicable: the group 1 rule asks for a log test with a fixed witness for
every endpoint that reads a body. `GET /api/admin/repositories`, the PUT and
the DELETE of the selection read no body.

The GitHub leak witness was searched after the mutations listed here, not
after every mutation of the slice: MR13, MR13b and MR14 (group 2), MD1, MD2b
and MD14 (group 4), MC5, MC6 and MC7 (group 5); and on the whole suite at
the end of groups 3, 4 and 5. Every search found 0 file, except MR13 and
MC5, the two runs that showed a defect before its fix. The markers of group 1
were searched after MG3b, with 0 occurrence. MC1 to MC4 involve no witness.
