# Slice 10 requirements traceability

Date: 2026-12-02
Slice: 10 (admin selection endpoints), group 1 (global protection of R19)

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
