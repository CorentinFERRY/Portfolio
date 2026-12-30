# Slice 11d requirements traceability, group 1

Date: 2026-12-19
Slice: 11d (admin writes of the home content), group 1 (write errors and strict
JSON bodies)

## Rule

Every row names at least one executable test, as `Class#method`. Test method
counts come from grep of the `@Test` and `@ParameterizedTest` annotations.
Executed case counts come from the `<testcase>` elements of the Maven surefire
reports. No tracked document refers to an untracked file. No commit hash is
recorded here. The Mutation column lists only mutations that were observed red;
a requirement proven otherwise says so. Mutations are numbered MW1 to MW34. Each
one was made on a clean tree, run on the named test classes only, then restored
with `git restore --worktree`, and `git diff` was empty again. Requirements are
numbered R1 to R18. Decisions will be recorded in ADR 0021 at the end of the
slice.

Short names used below: E is `HomeWriteErrorEndpointTest`, L is
`HomeWriteErrorLeakTest`, S is `StrictJsonBodyEndpointTest`, LG is
`StrictJsonLoginTest`, R18 is `StrictJsonBodyLeakTest`, SR is
`HomeSeedReaderTest`, SRL is `HomeSeedReaderLeakTest`.

## Counts

Backend, the 5 test classes added by group 1:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- |
| `controller.HomeWriteErrorEndpointTest` | 11 | 0 | 11 |
| `controller.HomeWriteErrorLeakTest` | 16 | 0 | 16 |
| `controller.StrictJsonBodyEndpointTest` | 10 | 0 | 10 |
| `controller.StrictJsonBodyLeakTest` | 5 | 0 | 5 |
| `auth.StrictJsonLoginTest` | 2 | 0 | 2 |
| Group 1 total | 44 | 0 | 44 |

Test support added: `testsupport.HomeWriteProbeController`,
`testsupport.HomeWriteUnmarkedProbeController`,
`testsupport.StrictBodyProbeController`; `testsupport.AdminHttp` gained
`postJson`, and `config.ProductionContext` gained what the leak tests need.

Whole backend suite (`./mvnw test`): `Tests run: 1488, Failures: 0, Errors: 0,
Skipped: 0` followed by `BUILD SUCCESS`; 144 surefire reports holding 1488
`<testcase>` elements, none with a `<failure>`, an `<error>` or a `<skipped>`.
The group 1 delta is 44 cases over the slice 11c baseline of 1444 cases.

## Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R1 | The position check is written once, in `ContentRules.position`, and the three entities call it; field and code `out_of_range` unchanged | Existing tests, unchanged (sha256 checked before and after): `HomeBubbleTest#rejectsNegativePosition`, `HomeHobbyTest#rejectsNegativePosition`, `HomeStepTest#rejectsNegativePosition`, `HomeBubbleLeakTest` | MW1, MW2 | Proven |
| R2 | A `ContentRuleViolation` from a marked controller gives exactly 400, `application/json`, body `{"error":"invalid_content","field":…,"rule":…}` | `E#contentRuleViolationIsInvalidContent` | MW3, MW16 | Proven |
| R3 | Field and rule come from the violation: two violations give two bodies | `E#anotherViolationGivesItsOwnFieldAndRule` | MW3, MW5, MW6, MW16 | Proven |
| R4 | A plain `IllegalArgumentException` is not turned into `invalid_content` | `E#plainIllegalArgumentIsNotInvalidContent` | MW4 | Proven |
| R5 | A violation of `uq_home_bubble_group_label_key` gives 409 `duplicate_bubble`; the constraint is recognised by the first word of `getConstraintName()`, without the schema prefix, compared without case; a `null` name gives 500 | `E#duplicateBubbleIsAConflict` | MW7, MW13, MW16 | Proven |
| R6 | A 23505 on `pk_home_profile` (same kind `UNIQUE`, same SQLState) gives 500 `internal_error`, not 409 | `E#secondProfileIsAnInternalError` | MW8, MW9, MW12, MW14, MW16 | Proven |
| R7 | Any other `DataAccessException` gives 500 `internal_error`: a value too long (22001), a bad grammar, an empty result | `E#valueTooLongIsAnInternalError`, `E#badGrammarIsAnInternalError`, `E#emptyResultIsAnInternalError` | MW10, MW12, MW14, MW16 | Proven |
| R8 | With the production configuration and a real HTTP call, the fixed mixed-case witness of a refused write is in neither the body nor the output; the refusal is proven by the status, by "witness in the chain: true" (there was something to leak) and by the number of rows | `L#contentRuleViolationLeaksNothing`, `L#duplicateBubbleLeaksNothing`, `L#duplicateBubbleThroughTheEntityManagerLeaksNothing`, `L#secondProfileLeaksNothing`, `L#valueTooLongLeaksNothing`, `L#badGrammarLeaksNothing`, `L#otherPersistenceFailureLeaksNothing` | MW3, MW7, MW8, MW9, MW10, MW11, MW12, MW13, MW19, MW20 | Proven |
| R9 | `Content-Type` is exactly `application/json` on the 400, 409 and 500 | The nine E cases of R2, R3, R5, R6, R7 and R12 | MW16 | Proven |
| R10 | An exception from a controller without the marker keeps the default handling | `E#unmarkedControllerKeepsTheDefaultHandling` | MW15 | Proven, with a limit (see Limits) |
| R11 | A 500 `internal_error` writes exactly one ERROR line: a fixed text, the simple name of the root cause and its SQLState when there is one, never the message, the stack or the value; a 400 or a 409 writes no line at WARN or ERROR, from any logger | `L#secondProfileWritesOneErrorLine`, `L#valueTooLongWritesOneErrorLine`, `L#badGrammarWritesOneErrorLine`, `L#otherPersistenceFailureWritesOneErrorLine`, `L#failureWithoutSqlStateWritesOneErrorLineWithoutIt`, `L#contentRuleViolationWritesNoWarnOrErrorLine`, `L#duplicateBubbleWritesNoWarnOrErrorLine`; control `L#levelsOfAFailureAreRead` | MW3, MW7, MW8, MW9, MW10, MW11, MW17, MW18, MW19, MW21, MW22 | Proven |
| R12 | The handler also covers `jakarta.persistence.PersistenceException`; the 409 is recognised by walking the cause chain up to Hibernate's `ConstraintViolationException`, whatever the head type: a duplicate through the `EntityManager` gives 409, another `PersistenceException` gives 500 | `E#duplicateBubbleThroughTheEntityManagerIsAConflict`, `E#otherPersistenceFailureIsAnInternalError` | MW7, MW12, MW13, MW14, MW16, MW19, MW20 | Proven |
| R13 | The strict JSON settings have one source, `home.StrictJson`, shared by `HomeSeedReader` and the strict converter | Seed tests unchanged (sha256) and green before and after: SR, SRL, `HomeInitialContentFileTest`, `HomeSeederCommitRefusalTest`; the sharing is shown by the seed reds under MW24 to MW28 and MW32 | MW24, MW25, MW26, MW27, MW28, MW32 (seed tests red with the converter tests) | Proven |
| R14 | The strict converter comes before `JacksonJsonHttpMessageConverter` and writes nothing; the real order is printed when the case fails | `S#strictConverterComesBeforeTheOneOfBootAndWritesNothing` | MW29, MW34 | Proven |
| R15 | A body marked `@StrictJsonBody` refuses, with 400 `invalid_request`, each form the mapper of Boot accepts: unknown field, duplicate key, `"2020"` for an integer, `2020.5` and `2020.0` for an integer, `2020` for a text, `0` for an enum | `S#unknownFieldIsRefused`, `S#duplicateKeyIsRefused`, `S#textForANumberIsRefused`, `S#fractionForANumberIsRefused`, `S#wholeFloatForANumberIsRefused`, `S#numberForATextIsRefused`, `S#numberForAnEnumIsRefused`; control `S#validBodyIsRead` | MW23, MW24, MW25, MW26, MW27, MW28, MW29, MW32 | Proven |
| R16 | A body that is not marked keeps the reading of Boot: a valid login with an unknown field answers exactly 204, like the valid login without it | `LG#validLoginWithAnUnknownFieldAnswersNoContent`; control `LG#validLoginAnswersNoContent` | MW30 | Proven, with a limit (see Limits) |
| R17 | In a marked body, `null` on a required number passes the JSON reading and is then refused by the content rules: 400 `invalid_content`, field kept, rule `missing` | `S#nullNumberIsRefusedByTheContentRules` | MW31 | Proven |
| R18 | The strict reader leaks nothing of a refused body: with the production configuration and a real HTTP call, a fixed mixed-case witness placed where the reader refuses it (an unknown field name, a text for a number) is in neither the body nor the output, the refusal is exactly 400 `invalid_request`, the message of Jackson quotes the witness (there is something to leak), and no line at WARN or ERROR is written | `R18#unknownFieldLeaksNothing`, `R18#textForANumberLeaksNothing`, `R18#unknownFieldWritesNoWarnOrErrorLine`, `R18#textForANumberWritesNoWarnOrErrorLine`; control `R18#warningsReachTheCapturedOutputAndTheirLevelIsRead` | MW23, MW25, MW29 (refusal of the unknown field), MW33 | Proven |

## Mutations

| # | Mutation | Observed red | Verdict |
| --- | --- | --- | --- |
| MW1 | Bound `< -1` in `ContentRules.position` | `HomeBubbleTest`, `HomeHobbyTest`, `HomeStepTest` `#rejectsNegativePosition`; `HomeBubbleLeakTest`, 4 tests, negative position case | As announced |
| MW2 | Code `MISSING` in `ContentRules.position` | The three `#rejectsNegativePosition` | As announced |
| MW3 | Handler of `ContentRuleViolation` removed | `E#contentRuleViolationIsInvalidContent`, `E#anotherViolationGivesItsOwnFieldAndRule` (500, Boot body); `L#contentRuleViolationLeaksNothing`; `L#contentRuleViolationWritesNoWarnOrErrorLine` (the Tomcat ERROR line, masked) | As announced |
| MW4 | 400 handler added for `IllegalArgumentException` | `E#plainIllegalArgumentIsNotInvalidContent` | As announced |
| MW5 | Fixed field `bubble.label` in the body | `E#anotherViolationGivesItsOwnFieldAndRule` | As announced |
| MW6 | Fixed rule `too_long` in the body | `E#anotherViolationGivesItsOwnFieldAndRule` | As announced |
| MW7 | `if (false)` instead of the 409 recognition | `E#duplicateBubbleIsAConflict`, `E#duplicateBubbleThroughTheEntityManagerIsAConflict` (500); `L#duplicateBubbleLeaksNothing`, `L#duplicateBubbleThroughTheEntityManagerLeaksNothing`; `L#duplicateBubbleWritesNoWarnOrErrorLine` | As announced |
| MW8 | Recognition by SQLState 23505 | `E#secondProfileIsAnInternalError` (409); `L#secondProfileLeaksNothing`; `L#secondProfileWritesOneErrorLine` | As announced |
| MW9 | Recognition by `getKind() == UNIQUE` | Same three as MW8 | As announced |
| MW10 | `@ExceptionHandler(PersistenceException.class)` alone | `E#valueTooLongIsAnInternalError`, `E#badGrammarIsAnInternalError`, `E#emptyResultIsAnInternalError`; `L#valueTooLongLeaksNothing`, `L#badGrammarLeaksNothing`; `L#valueTooLongWritesOneErrorLine`, `L#badGrammarWritesOneErrorLine`, `L#failureWithoutSqlStateWritesOneErrorLineWithoutIt` | 8 reds instead of the 15 first announced; corrected announcement accepted (see below) |
| MW11 | `LOGGER.warn("Write refused", failure)` at the head of the database handler (artificial) | The six database cases of R8 (`in the output: true`); `L#levelsOfAFailureAreRead`; `L#duplicateBubbleWritesNoWarnOrErrorLine` | As announced, witness in the output on purpose |
| MW12 | Message of the exception in the 500 body (artificial) | `E#secondProfileIsAnInternalError`, the three R7 cases, `E#otherPersistenceFailureIsAnInternalError`; `L#secondProfileLeaksNothing`, `L#valueTooLongLeaksNothing`, `L#badGrammarLeaksNothing`, `L#otherPersistenceFailureLeaksNothing` | As announced |
| MW13 | 409 replaced by 400 | `E#duplicateBubbleIsAConflict`, `E#duplicateBubbleThroughTheEntityManagerIsAConflict`; `L#duplicateBubbleLeaksNothing`, `L#duplicateBubbleThroughTheEntityManagerLeaksNothing` | As announced |
| MW14 | Code `server_error` instead of `internal_error` | The five 500 cases of E | As announced |
| MW15 | `@RestControllerAdvice` without `annotations` | `E#unmarkedControllerKeepsTheDefaultHandling` | As announced |
| MW16 | `application/problem+json` instead of `application/json` | The nine E cases of R9 | As announced |
| MW17 | ERROR line written without `, SQLState …` | `L#secondProfileWritesOneErrorLine`, `L#valueTooLongWritesOneErrorLine`, `L#badGrammarWritesOneErrorLine`, `L#otherPersistenceFailureWritesOneErrorLine` | As announced |
| MW18 | ERROR line removed | `L#levelsOfAFailureAreRead` and the five `…WritesOneErrorLine…` tests | As announced |
| MW19 | `@ExceptionHandler(DataAccessException.class)` alone | `E#duplicateBubbleThroughTheEntityManagerIsAConflict`, `E#otherPersistenceFailureIsAnInternalError`; `L#duplicateBubbleThroughTheEntityManagerLeaksNothing`, `L#otherPersistenceFailureLeaksNothing`; `L#otherPersistenceFailureWritesOneErrorLine` | As announced, witness in the output on purpose (Boot's error path) |
| MW20 | 409 recognition reads only `failure.getCause()` | `E#duplicateBubbleThroughTheEntityManagerIsAConflict`; `L#duplicateBubbleThroughTheEntityManagerLeaksNothing` | As announced |
| MW21 | `LOGGER.warn` in the 400 handler | `L#contentRuleViolationWritesNoWarnOrErrorLine` | As announced |
| MW22 | `LOGGER.error` in the 409 branch | `L#duplicateBubbleWritesNoWarnOrErrorLine` | As announced |
| MW23 | Strict converter built on `JsonMapper.builder()` instead of `StrictJson.builder()` (label changed: the settings one by one are MW24 to MW28 and MW32, so MW23 proves that the converter takes its settings from the one source) | The seven R15 cases (204); `R18#unknownFieldLeaksNothing` (204); seed tests green | As announced |
| MW24 | `STRICT_DUPLICATE_DETECTION` removed from `StrictJson` | `S#duplicateKeyIsRefused`; `SR#rejectsDuplicateKey` (3 cases); SRL, duplicate key case, 4 tests | As announced |
| MW25 | `FAIL_ON_UNKNOWN_PROPERTIES` removed from `StrictJson` (disabled by default in Jackson 3.1.5) | `S#unknownFieldIsRefused`; `R18#unknownFieldLeaksNothing`; `SR#rejectsUnknownField` (4 cases); SRL, unknown field case, 4 tests | As announced |
| MW26 | `ACCEPT_FLOAT_AS_INT` enabled in `StrictJson` | `S#fractionForANumberIsRefused`, `S#wholeFloatForANumberIsRefused`; `SR#rejectsConversion`, decimal for an integer | As announced; the doubt was settled: `2003.5` is truncated and accepted |
| MW27 | `ALLOW_COERCION_OF_SCALARS` enabled in `StrictJson` | `S#textForANumberIsRefused`; `SR#rejectsConversion`, digits in a text and empty text for an integer | As announced; the doubt was settled: the empty text is accepted too |
| MW28 | `FAIL_ON_NUMBERS_FOR_ENUMS` removed from `StrictJson` | `S#numberForAnEnumIsRefused`; `SR#rejectsConversion`, number for a code | As announced; an index used as a group key stays refused |
| MW29 | Converter added at the end of the list (`configureMessageConvertersList`) | `S#strictConverterComesBeforeTheOneOfBootAndWritesNothing` (order printed, strict converter last); the seven R15 cases; `R18#unknownFieldLeaksNothing` | As announced; the doubt (no effect) did not occur |
| MW30 | `canRead` without the marker | `LG#validLoginWithAnUnknownFieldAnswersNoContent` (400 `invalid_request`) | As announced |
| MW31 | `FAIL_ON_NULL_CREATOR_PROPERTIES` enabled in the constructor of the converter (label changed: in `StrictJson` it would also refuse the absent optionals of the seed, which is not what R17 is about) | `S#nullNumberIsRefusedByTheContentRules` (400 `invalid_request`) | As announced |
| MW32 | Textual `withCoercionConfig` removed from `StrictJson` | `S#numberForATextIsRefused`; `SR#rejectsConversion`, integer, decimal and boolean for a text; SRL, number for a text case, 4 tests | As announced |
| MW33 | Refused body written at WARN, then rethrown (artificial) | `R18#unknownFieldLeaksNothing`, `R18#textForANumberLeaksNothing` (`in the output: true`); `R18#unknownFieldWritesNoWarnOrErrorLine`, `R18#textForANumberWritesNoWarnOrErrorLine` (one masked WARN line) | As announced, witness in the output on purpose, never in a failure message |
| MW34 | `canWrite` answers as the parent converter | `S#strictConverterComesBeforeTheOneOfBootAndWritesNothing` only (`writes: true`), on the whole suite (144 classes, 1488 cases) | As announced |

MW10: detected only by the `JdbcTemplate` cases. A repository write is still
handled, because Spring looks for a handler of the exception type, then, if
none matches, of its cause, recursively: the cause of the repository's
`DataIntegrityViolationException` is Hibernate's `ConstraintViolationException`,
a `PersistenceException`. Only the `JdbcTemplate` exceptions, which have no
`PersistenceException` in their chain, depend on `DataAccessException` in the
annotation.

Real order of the converters, printed by `S#strictConverterComesBeforeTheOneOfBootAndWritesNothing`
under MW34: `StrictJsonHttpMessageConverter`, `ProjectingJacksonHttpMessageConverter`,
`ByteArrayHttpMessageConverter`, `StringHttpMessageConverter`,
`ResourceHttpMessageConverter`, `ResourceRegionHttpMessageConverter`,
`AllEncompassingFormHttpMessageConverter`, `JacksonJsonHttpMessageConverter`,
`Jaxb2RootElementHttpMessageConverter`.

Crossing of every assertion added by group 1 with the reds of the 34 runs: 44
assertions, 40 seen red by an assertion failure, 0 seen red by an error only,
4 never red (the controls below), 0 red outside an assertion. 36 reds fell in
tests that group 1 did not change, all announced: MW1 and MW2 on the position
tests, MW24 to MW28 and MW32 on the seed tests. No failure message of any run
holds a witness.

## Controls never red

These four assertions are controls: they prove that the other assertions of
their class can fail, so no mutation of the code under test should make them
red.

| Control | Why it is never red |
| --- | --- |
| `L#productionWarningsReachTheCapturedOutput` | A WARN line written by the test reaches the captured output. Without it, a silent console would make every absence of L green for nothing. It depends on the logging setup, not on the advice. |
| `S#validBodyIsRead` | A valid marked body gives 204. Without it, every refusal of R15 could have another cause (authentication, CSRF, route). |
| `LG#validLoginAnswersNoContent` | A valid login without an extra field gives exactly 204, the answer R16 compares to. |
| `R18#warningsReachTheCapturedOutputAndTheirLevelIsRead` | A WARN line written by the test is captured and its level is read as `WARN`. Without it, a silent console or a new log format would make the absences of R18 green for nothing. |

## Rules of form

- No primitive type in an admin DTO: numbers are `Integer`, so that `null` reaches the content rules.
- No `Integer` of a DTO is unboxed (passed to an `int` parameter) before it has gone through `ContentRules.required`: an unboxed `null` would be a `NullPointerException`, a 500.
- No DTO carries a position: positions come from the server.
- `getConstraintName()` is never written anywhere (log, body, assertion message), because under H2 the name may hold the value. It is never compared whole: only its first word is kept, without the schema prefix, and compared without case (`toLowerCase(Locale.ROOT).equals(…)`, the same effect as a comparison without case, since `String.equalsIgnoreCase` takes no `Locale`).

## Limits

- MW15 and R10 are measured on the one unmarked probe controller only. A guard test over every controller comes in group 3.
- R16 is measured on the login only, the one unmarked JSON body of the API today.
- The constraint name is read from the message of H2 by Hibernate's `H2Dialect`; with H2 2.4.240 it holds the constraint and its index, and it may hold the value. To check again on PostgreSQL in slice 13.
- `adminToken()` is copied between `HomeWriteErrorLeakTest` and `StrictJsonBodyLeakTest`. It is factored only if one of them changes for another reason.

## Debt

- `testsupport.HomeTables.clear` builds `"DELETE FROM " + table` since slice 11b, against the rule of section 9 of `AGENTS.md` (no SQL built by concatenation, even with a constant). It is fixed at the closing of slice 11d, in a separate `test(home)` commit, with the changed fingerprints announced. Settled in group 5 (R91).

# Slice 11d requirements traceability, group 2

Date: 2026-12-21
Slice: 11d (admin writes of the home content), group 2 (full name and GitHub
link of the home profile)

## Rule

The rule of group 1 applies. Requirements are numbered R19 to R35 and
mutations MW35 to MW96. Group 2 has two commits: the GitHub link rule of the
content rules (R19 to R22, MW35 to MW61), then the full name and the GitHub
link of the profile, from the schema to `GET /api/home` (R23 to R35, MW62 to
MW96). Each mutation was written down, with its exact form, the classes run
and the reds expected by name, before it was played. A red is a failure when
an assertion failed, and an error when the test stopped on an exception; the
two are written apart. Decisions will be recorded in ADR 0021 at the end of
the slice.

Short names used below: G is `ContentRulesGitHubTest`, GL is
`ContentRulesGitHubLeakTest`, CRT is `ContentRulesTest`, PI is
`HomeProfileIdentityTest`, PIL is `HomeProfileIdentityLeakTest`, PIS is
`HomeProfileIdentitySchemaTest`, PIR is `HomeProfileIdentityRepositoryTest`,
SRI is `HomeSeedReaderIdentityTest`, SI is `HomeSeederIdentityTest`, EP is
`controller.HomeEndpointTest`, RS is `HomeReadServiceTest`. A number in
brackets is the index of a case of a parameterized test, a number after a
colon a line of the test file.

## Counts

Backend, the 8 test classes added by group 2:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- |
| `home.ContentRulesGitHubTest` | 1 | 2 | 35 |
| `home.ContentRulesGitHubLeakTest` | 0 | 1 | 5 |
| `home.HomeProfileIdentityTest` | 5 | 2 | 12 |
| `home.HomeProfileIdentityLeakTest` | 0 | 1 | 4 |
| `home.HomeProfileIdentitySchemaTest` | 3 | 2 | 7 |
| `home.HomeProfileIdentityRepositoryTest` | 3 | 0 | 3 |
| `home.HomeSeedReaderIdentityTest` | 2 | 2 | 6 |
| `home.HomeSeederIdentityTest` | 2 | 1 | 4 |
| Group 2 total | 16 | 11 | 76 |

Changed test classes: `CRT#ruleCodesAreTheContract` (the two new codes), EP
and RS (the two new fields in the expected profiles), and, for the new
columns only, `HomeCorsConfigTest`, `HomeSecurityConfigTest`,
`HomeEndpointLeakTest`, `HomeProfileSchemaTest`, `HomeProfileCheckSessionTest`,
`HomeSeederTest`, `HomeSeederOutputTest`, `home.ProfileFields`,
`testsupport.HomeWriteProbeController` and the test resource
`home/test-content.json`.

Whole backend suite (`./mvnw test`): `Tests run: 1564, Failures: 0, Errors: 0,
Skipped: 0` followed by `BUILD SUCCESS`; 152 surefire reports holding 1564
`<testcase>` elements, none with a `<failure>`, an `<error>` or a `<skipped>`.
The group 2 delta is 76 cases over the group 1 total of 1488 cases.

## Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R19 | A GitHub link is accepted, stripped of its edges, when it is `https`, its authority is exactly `github.com` whatever its case, and its path is `/` and one identifier of 1 to 39 ASCII letters, digits or hyphens, without a hyphen at either end and without a double hyphen | `G#acceptsGitHubProfiles` (6 cases) | MW39, MW44, MW48, MW49 | Proven |
| R20 | An absent link is `null`; any other link is refused with its code: `not_https`, `user_info`, `github_host` (another host, a subdomain, an explicit or an empty port), `github_path` (no identifier, a trailing slash, two segments, a query or a fragment even empty, `%2F`, a hyphen at an end or doubled, 40 characters, an underscore, an accented letter), `blank`, `not_a_url`, `line_break`, `too_long` at 256 code points | `G#returnsNullForAbsentLink`, `G#rejectsGitHubLink` (28 cases) | MW35, MW36, MW37, MW38, MW40, MW41, MW42, MW43, MW45, MW46, MW47, MW50, MW51, MW52, MW53, MW55, MW56, MW61 | Proven |
| R21 | `ContentRule` has 21 codes; `github_host` and `github_path` are the last two, and the codes are the contract | `CRT#ruleCodesAreTheContract` | MW54 | Proven |
| R22 | A GitHub link the rules refuse never leaves them: for another host, two segments, a query, a user info and 256 code points, the rule code is checked first, the violation has no cause and no suppressed exception, and the fixed witness is in neither its message, its `toString`, its stack trace nor the captured output | `GL#violationLeaksNothing` (5 cases) | MW35, MW40, MW42, MW53, MW55, MW56, MW57, MW58, MW59, MW60, MW61 | Proven |
| R23 | The full name is a required line of at most 80 code points, refused under `profile.fullName` with `missing`, `blank`, `line_break` or `too_long`; 80 ASCII letters and 80 code points outside the BMP are accepted | `PI#rejectsFullName` (5 cases), `PI#acceptsFullNameAtLimit` (2 cases) | MW62, MW63, MW64, MW65, MW66 | Proven |
| R24 | The full name is stored normalized: edges stripped, decomposed accents composed (NFC) | `PI#storesNormalizedFullName` | MW67 | Proven |
| R25 | The GitHub link of the profile is optional: `null` stays `null`, an empty text is refused (`blank`), a link is refused by the GitHub rule under `profile.githubUrl`, and it is stored normalized | `PI#keepsAbsentGitHubUrl`, `PI#rejectsEmptyGitHubUrl`, `PI#rejectsGitHubUrlByItsRule`, `PI#storesNormalizedGitHubUrl` | MW68, MW69, MW70, MW77 | Proven |
| R26 | A full name or a GitHub link the profile refuses never leaves it: for a name too long or with a line feed, and a link on another host or with two segments, field and rule are checked first, there is no cause and no suppressed exception, and the fixed witness is in neither the message, the `toString`, the stack trace nor the captured output | `PIL#identityViolationLeaksNothing` (4 cases) | MW63, MW64, MW66, MW69, MW86, MW87, MW88, MW89, MW90, MW91, MW92, MW93, MW94 | Proven |
| R27 | The `full_name` column refuses `NULL` (SQLState 23502); the `github_url` column accepts it; control: the row the other cases change is valid | `PIS#rejectsNullFullName`, `PIS#acceptsNullGitHubUrl`; control `PIS#acceptsValidRow` | MW71, MW72, MW95 (control) | Proven |
| R28 | `full_name` holds 160 and `github_url` 510 UTF-16 units, twice the Java limits: 80 and 255 code points outside the BMP are accepted | `PIS#columnLengthsAreTwiceTheJavaLimits` (2 cases), `PIS#acceptsLimitInAstralCodePoints` (2 cases) | MW73, MW74, MW95 | Proven |
| R29 | The full name and the GitHub link go through JPA and back, an absent link included, and each lands in its own column, next to the title and the LinkedIn link | `PIR#roundTripKeepsNameAndGitHubLink`, `PIR#roundTripKeepsAbsentGitHubLink`, `PIR#storesEachInItsColumn` | MW68, MW75, MW76, MW77 (and MW72, by error) | Proven |
| R30 | The reader gives the full name and the GitHub link of the file to the profile, in their places, and accepts a valid file; an absent or `null` link is kept as `null`; an absent or `null` name refuses the file with `profile.fullName: missing`, a link refused by its rule with `profile.githubUrl: github_host` | `SRI#readsNameAndGitHubLink`, `SRI#keepsAbsentGitHubLinkAsNull` (2 cases), `SRI#refusesFileWithoutFullName` (2 cases), `SRI#refusesGitHubLinkByItsRule` | MW62, MW66, MW68, MW69, MW77, MW78, MW79, MW96 | Proven |
| R31 | A file without a full name stops the startup with the exact message, and every table stays empty | `SI#refusesToStartWithoutTheFullName` | MW62, MW66, MW78 | Proven |
| R32 | A full name of 81 code points or a GitHub link on another host stops the startup with the exact message, every table stays empty, and no output line holds a part of the witness | `SI#refusesToStartOnAnIdentityRule` (2 cases) | MW64, MW66, MW69, MW78, MW79 (message); MW85, MW89, MW93 (output) | Proven |
| R33 | The real initial content file is valid with the two new fields, and the production configuration fills an empty database with it | `HomeInitialContentFileTest` (unchanged: `isAccepted`, `holdsBubblesInEveryGroup` 5 cases, `holdsSteps`, `holdsMainHobbies`), `HomeSeedProductionDefaultTest#productionFillsAnEmptyDatabase` | MW83, MW84 | Proven |
| R34 | `GET /api/home` serves `fullName` and `githubUrl` in their places; an absent link is written as `null`, never left out | `EP#servesTheWholeContent`, `EP#keepsEveryAbsentOptionalAsNull`, `EP#givesAnOngoingStepWithoutAnEnd`, `RS#givesEveryProfileFieldItsOwnPlace`, `RS#keepsAbsentProfileOptionalsAsNull` | MW68, MW77, MW80, MW81, MW82 (and MW72, by error) | Proven |
| R35 | The filling of an empty database writes the full name and the GitHub link of the file in their own columns, read back without the entity | `SI#fillsTheNameAndTheGitHubLink` | MW75, MW76, MW78, MW79, MW96 | Proven |

## Mutations

MW35 to MW61 change `ContentRules.optionalGitHub` or its helpers, except MW54
(the enum `ContentRule`) and MW60 (a test). MW62 to MW70, MW77 and MW86 to
MW93 change `HomeProfile`, never `ContentRules`, which every field shares.

| # | Mutation | Observed red | Verdict |
| --- | --- | --- | --- |
| MW35 | Authority check removed | G [2] to [7] (`www`, `github.com.evil.com`, `evilgithub`, `gist`, `:443`, empty port); GL [1] :49 | As announced |
| MW36 | `getHost()` alone, port ignored | G [6] `:443`, [7] empty port | As announced |
| MW37 | `getHost()` and `getPort()` instead of the raw authority | G [7] empty port | As announced |
| MW38 | Authority compared with `endsWith("github.com")` | G [2] `www`, [4] `evilgithub`, [5] `gist` | As announced |
| MW39 | Authority compared with `equals`, case sensitive | `G#acceptsGitHubProfiles` [2], upper case host | As announced |
| MW40 | Query check removed | G [13] query, [14] empty query; GL [3] :49 | As announced |
| MW41 | Fragment check removed | G [15] fragment, [16] empty fragment | As announced |
| MW42 | Identifier check removed | G [9] to [12] (no path, `/`, trailing slash, two segments), [17] to [23] (`%2F`, `-x`, `x-`, `a--b`, 40 characters, `a_b`, accented letter); GL [2] :49 | As announced |
| MW43 | Maximum 40 | G [21] 40 characters | As announced |
| MW44 | Maximum 38 | `G#acceptsGitHubProfiles` [5], 39 characters | As announced |
| MW45 | Leading hyphen allowed | G [18] `-x` | As announced |
| MW46 | Trailing hyphen allowed | G [19] `x-` | As announced |
| MW47 | Double hyphen allowed | G [20] `a--b` | As announced |
| MW48 | Digits removed from the allowed characters | `G#acceptsGitHubProfiles` [4] `a-b1` | As announced |
| MW49 | Hyphen removed from the allowed characters | `G#acceptsGitHubProfiles` [4] `a-b1` | As announced |
| MW50 | `Character.isLetterOrDigit` instead of the ASCII check | G [23] accented letter | As announced |
| MW51 | Empty identifier allowed | G [10] `/` | As announced |
| MW52 | `""` returned for an absent link | `G#returnsNullForAbsentLink` :47 | As announced |
| MW53 | Maximum length 256 | G [28] 256 code points; GL [5] :51 | As announced |
| MW54 | `GITHUB_HOST` and `GITHUB_PATH` swapped in the enum | `CRT#ruleCodesAreTheContract` :536 | As announced |
| MW55 | `github_path` thrown instead of `github_host` | G [2] to [7]; GL [1] :51 | As announced |
| MW56 | Link put in the field of the host violation (artificial) | G [2] to [7]; GL [1] :66, witness masked | As announced |
| MW57 | Link printed before the host refusal (artificial) | GL [1] :66; witness in the output and the log on purpose, never in a failure message | As announced |
| MW58 | Cause without the value added to the host violation | GL [1] :54 | As announced |
| MW59 | Suppressed exception without the value added | GL [1] :55 | As announced |
| MW60 | Test mutation: the `places.put` lines of GL replaced by empty lines | GL [1] to [5] :62; fingerprint of GL equal before and after | As announced |
| MW61 | `httpsUri` replaced by `new URI(link)`, without the scheme and user info checks | G [1] `http`, [8] `user@`, [26] opaque; GL [4] :51 | As announced |
| MW62 | `requiredLine` replaced by `optionalLine` for the full name | `PI#rejectsFullName` [1] absent; `SRI#refusesFileWithoutFullName` [1] and [2] :56; `SI#refusesToStartWithoutTheFullName` :55 (refused by the database, SQLState 23502) | As announced, 4 failures |
| MW63 | `requiredLine` replaced by `requiredText` | `PI#rejectsFullName` [4] line feed; PIL [2] :50 (nothing thrown) | As announced, 2 failures |
| MW64 | Maximum 81 | `PI#rejectsFullName` [5]; PIL [1] :50; SI refusal [1] :67 | As announced, 3 failures |
| MW65 | Maximum 79 | `PI#acceptsFullNameAtLimit` [1] and [2] | As announced, 2 failures |
| MW66 | Field `profile.title` instead of `profile.fullName` | `PI#rejectsFullName` [1] to [5]; PIL [1] and [2] :52; `SRI#refusesFileWithoutFullName` [1] and [2]; `SI#refusesToStartWithoutTheFullName`, SI refusal [1] :67 | As announced, 11 failures |
| MW67 | Rule called, raw value stored | `PI#storesNormalizedFullName` | As announced, 1 failure |
| MW68 | Absent link stored as `""` | `PI#keepsAbsentGitHubUrl`; `PIR#roundTripKeepsAbsentGitHubLink`; `SRI#keepsAbsentGitHubLinkAsNull` [1] and [2]; `EP#keepsEveryAbsentOptionalAsNull`; `RS#keepsAbsentProfileOptionalsAsNull` | As announced, 6 failures |
| MW69 | Field `profile.linkedin` instead of `profile.githubUrl` | `PI#rejectsEmptyGitHubUrl`, `PI#rejectsGitHubUrlByItsRule`; PIL [3] and [4] :52; `SRI#refusesGitHubLinkByItsRule`; SI refusal [2] :67 | As announced, 6 failures |
| MW70 | GitHub rule called, raw value stored | `PI#storesNormalizedGitHubUrl` | As announced, 1 failure |
| MW71 | `NOT NULL` removed from `full_name` | `PIS#rejectsNullFullName` | As announced, 1 failure |
| MW72 | `NOT NULL` added to `github_url` | 1 failure: `PIS#acceptsNullGitHubUrl`; 3 errors at the save (`NULL not allowed for column "GITHUB_URL"`): `PIR#roundTripKeepsAbsentGitHubLink`, `EP#keepsEveryAbsentOptionalAsNull`, `RS#keepsAbsentProfileOptionalsAsNull`; the other cases of those classes stay green, so the context runs | As announced, 1 failure and 3 errors |
| MW73 | `full_name VARCHAR(80)` | `PIS#columnLengthsAreTwiceTheJavaLimits` [1], `PIS#acceptsLimitInAstralCodePoints` [1] | As announced, 2 failures |
| MW74 | `github_url VARCHAR(255)` | `PIS#columnLengthsAreTwiceTheJavaLimits` [2], `PIS#acceptsLimitInAstralCodePoints` [2] | As announced, 2 failures |
| MW75 | `@Column` names of the full name and the title swapped | `PIR#storesEachInItsColumn`; `SI#fillsTheNameAndTheGitHubLink`; unchanged tests `HomeProfileRepositoryTest#storesEachFieldInItsColumn` :71 and `HomeSeederFillingTest#savesTheProfile` | As announced, 4 failures |
| MW76 | `@Column` names of the GitHub and LinkedIn links swapped | The same four | As announced, 4 failures |
| MW77 | `githubUrl()` returns the LinkedIn link | `PI#storesNormalizedGitHubUrl`, `PI#keepsAbsentGitHubUrl`; `PIR#roundTripKeepsNameAndGitHubLink`, `PIR#roundTripKeepsAbsentGitHubLink`; `SRI#readsNameAndGitHubLink` :37, `SRI#keepsAbsentGitHubLinkAsNull` [1] and [2]; `EP#servesTheWholeContent`, `EP#givesAnOngoingStepWithoutAnEnd`; `RS#givesEveryProfileFieldItsOwnPlace` | As announced, 10 failures |
| MW78 | The reader gives the title for the full name | `SRI#readsNameAndGitHubLink` :37, `SRI#refusesFileWithoutFullName` [1] and [2]; `SI#refusesToStartWithoutTheFullName`, SI refusal [1] :67, `SI#fillsTheNameAndTheGitHubLink` | As announced, 6 failures |
| MW79 | The reader gives `null` for the GitHub link | `SRI#readsNameAndGitHubLink` :37, `SRI#refusesGitHubLinkByItsRule`; SI refusal [2] :67, `SI#fillsTheNameAndTheGitHubLink` | As announced, 4 failures |
| MW80 | `HomeReadService` gives the title for the full name | The three EP cases of R34; the two RS cases of R34 | As announced, 5 failures |
| MW81 | `HomeReadService` swaps the LinkedIn and GitHub links | `EP#servesTheWholeContent`, `EP#givesAnOngoingStepWithoutAnEnd`, `RS#givesEveryProfileFieldItsOwnPlace` | As announced, 3 failures |
| MW82 | `@JsonInclude(NON_NULL)` on `githubUrl` of `HomeResponse.Profile` | `EP#keepsEveryAbsentOptionalAsNull` | As announced, 1 failure |
| MW83 | Full name removed from the initial content file | 8 failures: `HomeInitialContentFileTest`, its 8 cases (the test catches the refusal and fails); 1 error: `HomeSeedProductionDefaultTest#productionFillsAnEmptyDatabase` (startup refused); cause `profile.fullName: missing` everywhere | 9 reds as announced; the announcement said 9 errors, the nature observed is 8 failures and 1 error (accepted) |
| MW84 | `www.github.com` host in the initial content file | 8 failures and 1 error, the same cases; cause `profile.githubUrl: github_host` everywhere | As announced after MW83, 8 failures and 1 error |
| MW85 | The reader prints the refused values (artificial) | SI refusal [1] and [2] :70; witness in the output and the log on purpose, never in a failure message | As announced, 2 failures |
| MW86 | Cause with a fixed text, without the value, added to a refused full name | PIL [1] and [2] :55 | As announced, 2 failures |
| MW87 | Suppressed exception with a fixed text added to a refused full name | PIL [1] and [2] :56 | As announced, 2 failures |
| MW88 | Refused full name thrown as a violation whose `toString` adds the value | PIL [1] and [2] :67 (`toString`), witness masked | As announced, 2 failures |
| MW89 | Refused full name printed (artificial) | PIL [1] and [2] :67 (captured output); SI refusal [1] :70; witness in the output and the log on purpose, never in a failure message | As announced, 3 failures |
| MW90 | MW86 for the GitHub link | PIL [3] and [4] :55 | As announced, 2 failures |
| MW91 | MW87 for the GitHub link | PIL [3] and [4] :56 | As announced, 2 failures |
| MW92 | MW88 for the GitHub link | PIL [3] and [4] :67, witness masked | As announced, 2 failures |
| MW93 | MW89 for the GitHub link (artificial) | PIL [3] and [4] :67; SI refusal [2] :70; witness in the output and the log on purpose, never in a failure message | As announced, 3 failures |
| MW94 | Test mutation: the `places.put` lines of PIL replaced by empty lines | PIL [1] to [4] :63; fingerprint of PIL equal before and after | As announced, 4 failures |
| MW95 | `CHECK (github_url <> 'https://github.com/valid-row')` added to `home_profile` | `PIS#acceptsValidRow`, `PIS#acceptsLimitInAstralCodePoints` [1] (SQLState 23513); `PIS#rejectsNullFullName` stays green, since H2 checks `NOT NULL` before `CHECK` | As announced, 2 failures |
| MW96 | The reader adds `/x` to a present GitHub link | `SRI#readsNameAndGitHubLink` :35; `SI#fillsTheNameAndTheGitHubLink`; cause `profile.githubUrl: github_path` | Added after the crossing, which showed `SRI` :35 never red; as announced, 2 failures |

"SI refusal" is `SI#refusesToStartOnAnIdentityRule`: [1] is the name of 81
code points, [2] the link on another host. Under MW63 and MW64 the PIL cases
turn red at :50, where `violationOf` fails because nothing was thrown, before
the check of field and rule at :52.

## Crossing

Crossing of every assertion added by the slice so far (group 1 and group 2)
with the reds of the 96 runs: 89 assertions (44 of group 1, 10 of the first
commit of group 2, 35 of the second), 85 seen red by an assertion failure, 0
seen red by an error only, 4 never red (the four controls of group 1), 0 red
outside an assertion. The lines of group 1 and of the first commit are the
same as in the crossing made before the second commit. 56 reds fell in tests
that the slice did not change, all announced: the 36 of group 1, MW75 and MW76
on `HomeProfileRepositoryTest` and `HomeSeederFillingTest` (4), MW83 and MW84
on `HomeInitialContentFileTest` (16). 5 errors are not counted: the 3 of MW72
and the error of `HomeSeedProductionDefaultTest` under MW83 and under MW84. A
witness was found only where a mutation prints it on purpose (MW57, MW85,
MW89, MW93), in the output and the log, never in a failure message; MW56,
MW88 and MW92 show it masked.

## Classes left out of the mutation runs

`HomeCorsConfigTest`, `HomeSecurityConfigTest`, `HomeEndpointLeakTest`,
`HomeProfileSchemaTest`, `HomeProfileCheckSessionTest`, `HomeSeederTest`,
`HomeSeederOutputTest`, and the classes that depend on
`testsupport.HomeWriteProbeController` (`HomeWriteErrorEndpointTest`,
`HomeWriteErrorLeakTest`) were not run under the mutations of the second
commit. The second commit changed them, or the probe they use, only to give
the profile its two new values; a red there would fall on a line the commit
did not add, in a file the slice changed, which the crossing reports as
outside the rule. They pass in the whole suite.

## Rows [0, 0, 0, 0] of `SI`

The refusal tests of `SI` check that every table stays empty (`rows [0, 0, 0,
0]`), and no mutation of group 2 turns that part red on its own. This is
expected: the reader refuses the file before anything is written, a guarantee
proven since slice 11b by `HomeSeederTest#refusesToStartOnABrokenRule`.

## Limits

- GitHub link: only the refusal at 256 code points is tested; no accepted link reaches 255 code points.
- `GithubProperties.isValidOwner` accepts letters outside ASCII (`Character.isLetterOrDigit`, per `char`), which the GitHub rule of the profile refuses.
- `HomeEndpointLeakTest` carries the witness in the two new fields, but no mutation of group 2 targets it.
- Under MW72, the write probe of group 1 would change its cause of refusal; its tests were not run under that mutation.

## Debt

- The `insert` helpers of `HomeProfileSchemaTest` and `HomeProfileIdentitySchemaTest` build the list of columns by concatenation (`String.join` of the keys of the test), the values being bound with `?`. It is fixed with `HomeTables.clear`, at the closing of slice 11d. Settled in group 5 ("Literal SQL").

## Open point for ADR 0021

The LinkedIn rule accepts a query, a fragment, a sub-path, a trailing slash
and `%2F`, and, deduced from the bytecode without being run, an empty port
(`https://linkedin.com:/in/x`). The GitHub rule refuses all of them. Whether
the LinkedIn rule is tightened is decided in ADR 0021. Answered there: it stays
as it is. The empty port was then observed in group 5, request 9.

# Slice 11d requirements traceability, group 3

Date: 2026-12-22
Slice: 11d (admin writes of the home content), group 3 (admin read of the home
content, admin update of the profile, refusal without a profile)

## Rule

The rule of group 1 applies. Requirements are numbered R36 to R59 and
mutations MW97 to MW156. Group 3 has five code and test commits: the update of
the entity (1), the admin read (2), the admin update (3a), its leak tests (3b),
the guards of the security and of the routes (4). Each mutation was written
down, with its exact form, the classes run and the reds expected by name,
before it was played. MW105, MW106 and MW108 were played twice, `a` on the
entity test after commit 1, `b` on the endpoint test after commit 3b: 60
numbers, 63 runs. Decisions will be recorded in ADR 0021 at the end of the
slice.

Short names used below: PU is `HomeProfileUpdateTest`, AT is
`HomeReadServiceAdminTransactionTest`, AR is `AdminHomeReadEndpointTest`, AU is
`AdminProfileUpdateEndpointTest`, AJ is `AdminProfileStrictJsonTest`, AL is
`AdminProfileLeakTest`, AD is `AdminProfileDatabaseErrorLeakTest`, AS is
`AdminHomeSecurityTest`, AC is `AdminHomeCorsTest`, AG is
`AdminHomeRoutesGuardTest`, EP is `HomeEndpointTest`. A number in brackets is
the index of a case of a parameterized test, a number after a colon a line of
the test file. A is the stored profile, B the valid body sent to replace it.

## Counts

Backend, the 10 test classes added by group 3:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- |
| `home.HomeProfileUpdateTest` | 4 | 0 | 4 |
| `home.HomeReadServiceAdminTransactionTest` | 1 | 0 | 1 |
| `controller.AdminHomeReadEndpointTest` | 5 | 0 | 5 |
| `controller.AdminProfileUpdateEndpointTest` | 6 | 4 | 42 |
| `controller.AdminProfileStrictJsonTest` | 3 | 1 | 13 |
| `controller.AdminProfileLeakTest` | 10 | 0 | 10 |
| `controller.AdminProfileDatabaseErrorLeakTest` | 3 | 0 | 3 |
| `controller.AdminHomeSecurityTest` | 6 | 0 | 6 |
| `config.AdminHomeCorsTest` | 4 | 0 | 4 |
| `controller.AdminHomeRoutesGuardTest` | 4 | 0 | 4 |
| Group 3 total | 46 | 5 | 92 |

Test support added: `testsupport.ProductionAdminToken`,
`testsupport.AdminHomeRoutes`; `testsupport.AdminHttp` gained `put` and
`putJson`. No existing test class changed.

Whole backend suite (`./mvnw test`): `Tests run: 1656, Failures: 0, Errors: 0,
Skipped: 0` followed by `BUILD SUCCESS`; 162 surefire reports. The group 3
delta is 92 cases over the group 2 total of 1564 cases.

## Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R36 | `GET /api/admin/home` answers 200, exactly `application/json`, with the public content plus the id of each bubble, step and main hobby, and neither position nor label key; the body is compared strictly | `AR#servesTheWholeContentWithIds` :111, :112, :113 | MW109, MW111, MW112, MW113, MW114, MW116, MW135, MW136, MW137, MW141, MW142, MW143, MW144, MW145 | Proven |
| R37 | The five bubble groups are always there, in the display order, an empty group included as an empty array | `AR#servesTheWholeContentWithIds` :113, `AR#keepsAnEmptyGroup` :169, :170, :171 | MW109, MW110, MW111, MW112, MW113, MW114, MW116, MW135, MW136, MW137, MW141, MW142, MW143, MW144, MW145 | Proven |
| R38 | An absent optional value is written as `null`, never left out; an ongoing step has no end | `AR#keepsEveryAbsentOptionalAsNull` :211, :212, :213 | MW109, MW110, MW112, MW113, MW116, MW135, MW136, MW137, MW144, MW145 | Proven |
| R39 | Without a profile the admin read answers exactly 503 `profile_unavailable`, with empty tables and with rows in the other tables | `AR#answersUnavailableOnEmptyTables` :250, `AR#answersUnavailableWhenOnlyTheProfileIsMissing` :261 | MW115, MW144 (and MW124, by error) | Proven |
| R40 | The four reads of `readForAdmin` run in one transaction, active, read-only and named after it | `AT#readsEverythingInTheReadOnlyTransaction` :84, :88 | MW117, MW131, MW141, MW142, MW143, MW145 | Proven |
| R41 | The public answer still has no id | Existing tests, unchanged by group 3: `EP#servesTheWholeContent` :105, `EP#keepsEveryAbsentOptionalAsNull` :153, `EP#givesAnOngoingStepWithoutAnEnd` :194 | MW118 | Proven |
| R42 | A valid `PUT /api/admin/home/profile` answers 204 without a body; each of the 12 values, all distinct and all different from the old ones, is read back by JDBC in its own column; the id stays 1, one row only | `AU#updatesEveryFieldInItsPlace` :125 | MW99, MW100, MW105b, MW106b, MW107, MW127 | Proven |
| R43 | The values are stored normalized, by the rules of the constructor | `AU#storesNormalizedValues` :148 | MW99, MW100, MW105b, MW106b, MW107, MW127, MW148 | Proven |
| R44 | An optional value `null` or left out clears the old one | `AU#clearsOptional` :159 (10 cases) | MW99, MW100, MW105b, MW106b, MW107, MW108b, MW127 | Proven |
| R45 | A required value `null` or left out, the two enums included, gives 400 `invalid_content` with its field and the rule `missing`; the profile and the other tables are unchanged | `AU#refusesMissingRequired` :169 (14 cases) | MW97, MW107, MW132, MW133, MW135 | Proven |
| R46 | A broken rule gives 400 `invalid_content` with the field and the rule, never the value; the profile and the other tables are unchanged | `AU#refusesBrokenRule` :181 (10 cases) | MW97, MW107, MW132, MW133, MW135 | Proven |
| R47 | The body is read strictly on the real endpoint: unknown field, duplicate key, number for an enum, unknown enum, lower case enum, `""` for an enum, number for a text, empty body, `null` and `[]` give 400 `invalid_request`; the profile is unchanged | `AJ#refuses` :90 (10 cases) | MW98, MW135, MW146 | Proven, with a limit (see Limits) |
| R48 | `application/merge-patch+json` is read strictly too; `text/plain` and a missing `Content-Type` give 400 `invalid_request`; the profile is unchanged | `AJ#readsMergePatchJsonStrictly` :96, `AJ#refusesTextPlain` :102, `AJ#refusesMissingContentType` :108 | MW98, MW123, MW135, MW146, MW147 | Proven, with a limit (see Limits) |
| R49 | Without a profile, a valid body gives 503 and creates no row; an invalid content gives 503 too; an unreadable body gives 400 `invalid_request` | `AU#answersUnavailableWithAValidBody` :202, `AU#answersUnavailableBeforeTheContentRules` :211, `AU#refusesUnreadableBodyBeforeTheProfileCheck` :217 | MW101, MW102, MW103, MW124, MW134, MW135, MW146 | Proven |
| R50 | The update of the entity is all or nothing: a refused value, the last one checked or the first one, changes no value; an accepted update changes the 12 values and keeps the id | `PU#updatesEveryValue` :33, :38, `PU#clearsEveryOptional` :48, :51, `PU#lastValidatedFieldInvalidChangesNothing` :62, `PU#firstValidatedFieldInvalidChangesNothing` :74 | MW104, MW105a, MW106a, MW108a, MW132, MW139, MW140 | Proven |
| R51 | A write of the profile touches one table: bubbles, steps and main hobbies are the same row by row after an accepted and after a refused update | `AU#leavesTheOtherTablesUnchanged` :196 (2 cases) | MW97, MW126, MW127, MW133 | Proven |
| R52 | Right after the update, `GET /api/home` and `GET /api/admin/home` both show the new values | `AU#bothReadsShowTheUpdate` :228 | MW99, MW100, MW105b, MW106b, MW107, MW127, MW135 | Proven |
| R53 | With the production configuration and a real HTTP call, the fixed mixed-case witness of an unreadable body, of a broken rule and of a database error is in neither the answer nor the output; the refusal is proven by the status, the body and the unchanged profile | `AL#unreadableJsonLeaksNothing` :144, `AL#ruleViolationLeaksNothing` :156, `AD#databaseErrorLeaksNothing` :112 | MW97, MW98, MW99, MW100, MW107, MW125, MW128, MW132, MW135, MW146, MW151, MW153, MW154 | Proven |
| R54 | A database error writes exactly one ERROR line, the fixed text with the SQLState; a 400 and a 503 write no line at WARN or ERROR; an accepted update and the admin read never write the content | `AL#unreadableJsonWritesNoWarnOrErrorLine` :164, `AL#ruleViolationWritesNoWarnOrErrorLine` :169, `AL#absentProfileWritesNoWarnOrErrorLine` :176, `AL#acceptedUpdateNeverLogsTheContent` :183, `AL#adminReadNeverLogsTheContent` :195, `AD#databaseErrorWritesOneErrorLine` :128; control `AL#warningsReachTheCapturedOutputAndTheirLevelIsRead` :139 | MW97, MW98, MW99, MW100, MW101, MW103, MW124, MW125, MW127, MW128, MW135, MW151, MW152, MW153; MW150 (control) | Proven |
| R55 | Every route found under `/api/admin/home`, with GET, HEAD, POST, PUT, PATCH, DELETE and OPTIONS: 401 `unauthorized` without the cookie; 403 for an unsafe method without the CSRF token, with or without the cookie; each request carries a valid body, and the profile is unchanged | `AS#refusesWithoutCookie` :135, `AS#refusesWithoutCsrf` :151, `AS#refusesWithoutCookieAndCsrf` :167; non-emptiness `AS#routesAreNotEmpty` :119 and :125, :141, :157 | MW119, MW120, MW129 | Proven, with a limit (see Limits) |
| R56 | A method a route is not meant to serve, sent with the cookie and the token, gives 405; the profile is unchanged | `AS#refusesUnmappedMethods` :191, non-emptiness :180; `AL#unmappedMethodIsRefused` :206 (real HTTP) | MW129, MW149 | Proven |
| R57 | The security headers and `Cache-Control` are on the 200, 204, 400, 401, 403 and 503 answers of the admin home | `AS#everyAnswerCarriesTheSecurityHeaders` :210 | MW120, MW122 | Proven |
| R58 | A listed origin gets a 403 without `Access-Control-Allow-Origin` on the GET and on the preflight of the PUT; a PUT from the same origin is served; the CORS configuration of both paths has no origin | `AC#listedOriginGetsNoAllowOrigin` :95, `AC#putPreflightFromListedOriginIsRefused` :106, `AC#adminCorsRuleCoversBothPaths` :141; positive witness `AC#sameOriginUpdateIsServed` :120 | MW121, MW155 | Proven, with a limit (see Limits) |
| R59 | Every route under `/api/admin/home`, found in the handler mapping, is on a controller marked `@HomeContentWrites`; the type of every body is marked `@StrictJsonBody` and has no primitive component; the two routes of today are found | `AG#findsTheKnownRoutes` :61, `AG#everyRouteIsOnAMarkedController` :70, :78, `AG#everyBodyIsStrict` :85, :93, `AG#everyBodyHasNoPrimitive` :100, :106 | MW97, MW98, MW129, MW130, MW138, MW156 | Proven |

The plan named one more test for R37, `keepsEveryGroupInDisplayOrder`: it was
merged into `AR#servesTheWholeContentWithIds`, which compares the whole body in
its order.

## Mutations

Numbers follow the order in which the mutations were written, not the order in
which they were played. No number is missing. What was renumbered or replaced
before being played:

- MW117b of the plan, the second form of MW117, is MW131.
- The plan announced an end at MW139 while its table stopped at MW130. MW131 to MW139 were then given to real mutations, and MW140 to MW156 were added later: MW140 after commit 1, MW141 to MW145 with commit 2, MW146 to MW154 with commits 3a and 3b, MW155 and MW156 with commit 4.
- MW115 was first `orElse(null)`, which gave errors only; it is replaced by the form below, which gives failures.
- The first expected reds of MW97, MW98, MW119 to MW122, MW129, MW130, MW138 and MW149 were written before the tests of commit 4 existed. They were replaced, before any of these mutations was played, by expected reds checked against the real tests. The table gives the observed ones.

| # | Mutation | Classes run | Observed red | Verdict |
| --- | --- | --- | --- | --- |
| MW97 | `@HomeContentWrites` removed from `AdminHomeController` | AG, AU, AJ, AL, AD | AG :78; AU :169 [1] to [14], :181 [1] to [10], :196 [2] (500 of `/error`); AL :156, :169; AD :112, :128 (the ERROR line of Tomcat) | As announced, 30 failures; witness in the output on purpose (stack trace of Tomcat, the leak the advice prevents) |
| MW98 | `@StrictJsonBody` removed from `AdminProfileRequest` | AG, AJ, AL, AU | AG :93; AJ :90 [1], [2], [3], [7], :96; AL :144, :164 (204, profile changed) | As announced, 8 failures |
| MW99 | `@Transactional` removed from `updateProfile` | AU, AL, AD | AU :125, :148, :159 [1] to [10], :228 (204, A kept); AL :183; AD :112, :128 (204) | As announced, 16 failures |
| MW100 | `@Transactional(readOnly = true)` on `updateProfile` | AU, AL, AD | The same 16 as MW99: nothing is flushed | As announced, 16 failures |
| MW101 | An absent profile is created (`saveAndFlush`) instead of refused | AU, AL | AU :202 (204, one row), :211 (400); AL :176 (204) | As announced, 3 failures |
| MW102 | The profile is required after the candidate is built | AU | AU :211 (400 instead of 503) | As announced, 1 failure |
| MW103 | `orElse(null)` instead of `orElseThrow` in `requireProfile` | AU, AL | AU :202, :211 (500); AL :176 (500, ERROR line of Tomcat) | As announced, 3 failures |
| MW104 | `update` checks and assigns value by value | PU | PU :62 (11 values already changed) | As announced, 1 failure |
| MW105a | `copyFrom` leaves out the work rhythm | PU | PU :38, :51 | As announced, 2 failures |
| MW105b | Same form | AU | AU :125, :148, :159 [1] to [10], :228 | As announced, 13 failures |
| MW106a | `copyFrom` puts the LinkedIn link in the GitHub link | PU | PU :38 | As announced, 1 failure |
| MW106b | Same form | AU | AU :125, :148, :159 [1] to [10], :228 | As announced, 13 failures |
| MW107 | The controller swaps the title and the location | AU, AL, AD | AU :125, :148, :159 [1] to [10], :169 [7] to [10], :181 [2], [3], :228; AL :156 (field `profile.title`) | As announced, 20 failures |
| MW108a | A `null` LinkedIn link keeps the old one in `copyFrom` | PU | PU :51 | As announced, 1 failure |
| MW108b | Same form | AU | AU :159 [3], [4] | As announced, 2 failures |
| MW109 | `readForAdmin` follows `BubbleGroup.values()` instead of the display order | AR | AR :113, :171, :213 | As announced, 3 failures |
| MW110 | A group without a bubble is left out | AR | AR :171, :213 | As announced, 2 failures |
| MW111 | The id of a bubble replaced by its position | AR | AR :113, :171 | As announced, 2 failures |
| MW112 | `@JsonInclude(NON_NULL)` on the admin step | AR | AR :113, :213 | As announced, 2 failures |
| MW113 | `position` added to the admin step | AR | AR :113, :213 | As announced, 2 failures |
| MW114 | The label key served instead of the label | AR | AR :113, :171 | As announced, 2 failures |
| MW115 | A fallback profile served instead of the refusal (`orElseGet`) | AR | AR :250, :261 (200) | As announced, 2 failures |
| MW116 | `produces` with a charset on the admin GET | AR | AR :112, :170, :212 | As announced, 3 failures |
| MW117 | `@Transactional` removed from `readForAdmin` | AT | AT :88 (no transaction) | As announced, 1 failure |
| MW118 | `Long id` added to the step of the public answer (artificial) | EP | EP :105, :153, :194 (`Unexpected: id`) | As announced, 3 failures |
| MW119 | `permitAll` for the PUT of the profile, before the protected paths | AS | AS :135 (204, profile B) | As announced, 1 failure |
| MW120 | The CSRF check ignores `/api/admin/home/**` | AS | AS :151 (PUT 204, the others 405), :167 (401), :210 (204 instead of 403) | As announced, 3 failures |
| MW121 | `/api/admin/home/**` registered with the CORS configuration of `/api/**`, before `/api/admin/**` | AC | AC :95 (200, origin allowed), :141 | As announced, 2 failures |
| MW122 | `X-Frame-Options` disabled | AS | AS :210 (the six answers) | As announced, 1 failure |
| MW123 | The strict converter reads `application/json` only | AJ | AJ :96 (204, read by the converter of Boot) | As announced, 1 failure |
| MW124 | `HomeUnavailableAdvice` limited to `HomeController` | AR, AU, AL | 3 failures: AU :202, :211 (500), AL :176; 2 errors: AR :250, :261 (`ServletException` under MockMvc) | As announced, 3 failures and 2 errors |
| MW125 | The controller writes the body at WARN (artificial) | AL, AD | AL :156, :169, :176, :183; AD :112, :128 | As announced, 6 failures; witness in the output on purpose |
| MW126 | The service also deletes the bubbles after the update (artificial) | AU | AU :196 [1] | As announced, 1 failure |
| MW127 | The PUT answers 200 with the body received | AU, AL | AU :125, :148, :159 [1] to [10], :196 [1], :228; AL :183 | As announced, 15 failures |
| MW128 | Test mutation: the `ALTER` line of AD replaced by an empty line | AD | AD :112, :128 (204); fingerprint of AD equal before and after | As announced, 2 failures |
| MW129 | Test support mutation: `AdminHomeRoutes` looks for `/api/admin/homex` | AG, AS | AG :61, :70, :85, :100; AS :119, :125, :141, :157, :180; fingerprints equal before and after | As announced, 9 failures |
| MW130 | The GET moved to a separate controller without the marker | AG | AG :78 | As announced, 1 failure |
| MW131 | `readOnly = false` on `readForAdmin` (MW117b of the plan) | AT | AT :88 | As announced, 1 failure |
| MW132 | MW104 with `noRollbackFor = ContentRuleViolation.class` on `updateProfile` | PU, AU, AL | PU :62; AU :169 [3] to [14], :181 [2] to [10] (same 400, profile changed in part); AL :156 | As announced, 23 failures |
| MW133 | The bubbles deleted before the candidate is built, with the same `noRollbackFor` | AU | AU :169 [1] to [14], :181 [1] to [10], :196 [1], [2] | As announced, 26 failures |
| MW134 | An absent profile is created, then refused, with `noRollbackFor = HomeUnavailableException.class` (artificial) | AU | AU :202 (503 with one row), :211 (400) | As announced, 2 failures |
| MW135 | A `@ModelAttribute` method writes a fixed profile before the body is read (artificial) | AJ, AU, AR, AL | AJ :90 [1] to [10], :96, :102, :108; AU :169 [1] to [14], :181 [1] to [10], :217, :228; AR :113, :171, :213; AL :144, :156, :195 | 45 failures instead of the 44 announced: AU :228 was left out of the announcement (accepted, see Decisions) |
| MW136 | The id of a step replaced by its position | AR | AR :113, :213 | As announced, 2 failures |
| MW137 | The id of a main hobby replaced by its position | AR | AR :113, :213 | As announced, 2 failures |
| MW138 | `int revision` added to `AdminProfileRequest` | AG | AG :106 | As announced, 1 failure |
| MW139 | `update` assigns the 12 raw values, then builds the candidate that checks them | PU | PU :62, :74 | As announced, 2 failures |
| MW140 | `update` swaps the location and the email in the call of the constructor | PU | PU :33, :48, :62 | Added after the crossing of commit 1, which showed PU :33 and :48 never red; as announced, 3 failures |
| MW141 | Bubbles read by `findAll()`, unsorted | AR, AT | AR :113, :171; AT :88 | As announced, 3 failures |
| MW142 | Steps read by `findAll()`, unsorted | AR, AT | AR :113; AT :88 | As announced, 2 failures |
| MW143 | Main hobbies read by `findAll()`, unsorted | AR, AT | AR :113; AT :88 | As announced, 2 failures |
| MW144 | The admin GET mapped to `/api/admin/home/content` | AR | AR :111, :169, :211, :250, :261 (404) | As announced, 5 failures |
| MW145 | `readForAdmin` refuses a present profile | AR, AT | AR :111, :169, :211 (503); AT :84 | As announced, 4 failures |
| MW146 | `HttpMessageNotReadableException` removed from `InvalidRequestAdvice` | AU, AJ, AL | AU :217; AJ :90 [1] to [10], :96; AL :144 (400 with the body of `/error`) | 13 failures instead of the 12 announced: AJ :96 was left out of the announcement (accepted, see Decisions) |
| MW147 | `HttpMediaTypeNotSupportedException` removed from `InvalidRequestAdvice` | AJ | AJ :102, :108 (415) | As announced, 2 failures |
| MW148 | `update` builds the candidate, then assigns the raw values | AU, PU | AU :148 | As announced, 1 failure |
| MW149 | The PUT of the profile also mapped to POST | AL, AS | AL :206, AS :191 (POST 204, profile B) | As announced, 2 failures |
| MW150 | The logger of the controllers set to ERROR in `application.yml` | AL | AL :139 | As announced, 1 failure |
| MW151 | `InvalidRequestAdvice` writes the message of the exception at WARN (artificial) | AL | AL :144, :164 | As announced, 2 failures; witness in the output on purpose |
| MW152 | `readForAdmin` writes its answer at INFO (artificial) | AL | AL :195 | As announced, 1 failure; witness in the output on purpose |
| MW153 | The ERROR line of `HomeContentWriteAdvice` holds the message of the root cause | AD | AD :112, :128 | As announced, 2 failures; witness in the output on purpose |
| MW154 | The 500 answer holds the message of the root cause | AD | AD :112 (`in the answer: true`) | As announced, 1 failure; witness in the answer on purpose |
| MW155 | `/api/admin/home/**` registered with the listed origins for GET and PUT, before `/api/admin/**` | AC | AC :95, :106 (200, origin allowed), :141 | As announced, 3 failures |
| MW156 | Test support mutation: `AdminHomeRoutes` takes every path that starts with `/api/admin/home` | AG | AG :78 (the unmarked probe); fingerprints equal before and after | As announced, 1 failure |

Under MW119, MW120 and MW149, the requests sent to the profile route after the
accepted write show profile B too, in the same assertion: the test stores
profile A once, before its loop. The statuses of these requests do not change.

## Decisions

The plan was approved with its five design points and its ten questions:

- D1: the refusal without a profile is `HomeContentWriteService.requireProfile()`, private, which raises the existing `HomeUnavailableException`. The next writes of the home content go in the same service. `HomeUnavailableAdvice` stays the only source of the 503.
- D2: order of the refusals: unreadable JSON (400), then absent profile (503), then content rule (400).
- D3: one controller, `AdminHomeController`, marked `@HomeContentWrites`, for the GET and the PUT, so that a database error of the read is handled like the one of a write.
- D4: `AdminHomeResponse` shares no record with `HomeResponse`, so that an id added for the admin cannot reach the public answer.
- D5: `HomeProfile.update` builds a candidate with the constructor, which checks everything, then copies its 12 values without the id. The rules and their order stay written once.
- Q1: a bubble group is served as `{"group", "bubbles": [{"id", "label"}]}`.
- Q2: the request record is in `controller`, and the service takes 12 parameters, like the constructor.
- Q3: `putJson` is added to `testsupport.AdminHttp`, not written locally.
- Q4: `testsupport.ProductionAdminToken` serves AL and AD only; the two older copies stay as a debt.
- Q5: the read-only transaction of the admin read has its own test, AT.
- Q6: a method that is not mapped gives 405.
- Q7: the database error comes from an `ALTER` of the location column, in an in-memory database that only AD uses.
- Q8: names `AdminHomeController`, `AdminProfileRequest`, `AdminHomeResponse` and `HomeContentWriteService`.
- Q9: the keys of the PUT are those of the public profile.
- Q10: D5 is done with the candidate, not by rewriting the constructor.

Decisions taken during the group:

- The bubbles, steps and main hobbies of AR are inserted by JDBC with fixed ids, different from the positions and between kinds, instead of being read back: the expected bodies are written in full.
- Commit 3 of the plan was split: 3a holds the PUT with AU and AJ, 3b the leak tests AL and AD. Their mutations were played after 3b, with one crossing.
- The 405 was observed over real HTTP, with the production configuration and a valid cookie and token, before AL :206 was written. The security configuration did not change.
- AL :156 expects `witness in the refusal: false`: a `ContentRuleViolation` names the field and the rule, never the value. What could leak there is the body, written by a log line (MW125).
- 56 reds in unchanged tests, not 59: EP was changed by group 2, so its three reds under MW118 fall on assertions of the slice.
- MW135 (AU :228) and MW146 (AJ :96) each gave one red that was not announced. Both have the cause of the announced reds of the same mutation; the announcement was wrong, not the test nor the code. Under MW135 the admin read rewrites the profile before it answers; under MW146 the merge-patch body is refused by the same exception as the ten cases of AJ :90.
- Rule since then, kept for group 4: a red that was not announced is noted, and the run goes on, when it has the cause of the announced reds of the same mutation and falls on an assertion another mutation has already turned red. A failure instead of an error, or the reverse, with the same number, cases and cause, is noted too. Any other difference stops the run.

## Crossing

Crossing of every assertion added by the slice so far (groups 1 to 3) with the
reds of the 159 runs: 156 assertions (89 of groups 1 and 2, 67 of group 3), 149
seen red by an assertion failure, 0 seen red by an error only, 7 never red, 0
red outside an assertion. 56 reds fell in tests that the slice did not change,
the same as at the end of group 2. 7 errors are not counted: the 5 of group 2
(3 of MW72, 1 of MW83, 1 of MW84) and the 2 of MW124. Within group 3, a witness
was found only where a mutation prints it on purpose (MW97, MW125, MW151, MW152
and MW153 in the output, MW154 in the answer), never in a failure message.

The 7 assertions never red, by file and line:

| Assertion | Test | Why it is never red |
| --- | --- | --- |
| `HomeWriteErrorLeakTest.java:98` | `productionWarningsReachTheCapturedOutput` | Control of group 1: a WARN line written by the test reaches the captured output |
| `StrictJsonBodyEndpointTest.java:73` | `validBodyIsRead` | Control of group 1: a valid marked body gives 204, so the refusals have no other cause |
| `StrictJsonLoginTest.java:55` | `validLoginAnswersNoContent` | Control of group 1: the valid login that R16 compares to |
| `StrictJsonBodyLeakTest.java:96` | `warningsReachTheCapturedOutputAndTheirLevelIsRead` | Control of group 1: a WARN line is captured and its level is read |
| `AdminProfileLeakTest.java:125` | `usesItsOwnInMemoryDatabase` | Precondition: the class uses its own in-memory database. A mutation of the address could reach the local database file |
| `AdminProfileDatabaseErrorLeakTest.java:103` | `usesItsOwnInMemoryDatabase` | Precondition, for the same reason: the `ALTER` must never reach the local database file |
| `AdminHomeCorsTest.java:120` | `sameOriginUpdateIsServed` | Positive witness: a request from the same origin is not CORS, so no mutation of the CORS configuration changes it |

## Limits

- Two admin tabs: the last PUT wins, without a warning (no version, no `If-Match`).
- The PUT replaces the whole profile: a client that leaves out an optional value clears it. This is wanted (R44).
- The database error of AD comes from a column shortened by `ALTER`. With the real schema the content rules are stricter than the columns, so this error is not expected through this endpoint.
- The body of the 405 comes from the `/error` page of Boot, not from an advice of the application. Under MockMvc it is empty; AL :206 proves it over real HTTP.
- HEAD on a GET route and OPTIONS on every route are served by Spring by default. AS checks that they are refused without the cookie, and does not try them as unmapped methods.
- "Profile unchanged" in AJ is isolated by MW135 only, which is artificial: the refusal comes while the body is read, before any code of the endpoint.
- "Profile unchanged" in AS is not isolated by any mutation: the refusal comes in the security filters. MW119 and MW120 change the status and the profile in the same assertion.
- `AdminHomeCorsTest.java:120` is a positive witness, never red.
- The admin read runs at the default isolation, like the public one: its transaction does not give one view of the four tables, and an old profile may be read with new bubbles.
- R59 guards the routes under `/api/admin/home` only, not every controller of the application.

## Debt

- `adminToken()` is still copied between `HomeWriteErrorLeakTest` and `StrictJsonBodyLeakTest` (group 1). `testsupport.ProductionAdminToken` could replace both; it is done only if one of them changes for another reason.
- `testsupport.HomeTables.clear` and the lists of columns built by concatenation in the schema tests: fixed at the closing of the slice, in group 5. Settled in group 5 (R91, "Literal SQL").
- AS sends its requests to the paths as they are declared. A route with a variable, in group 4, will need an example value for each variable, and a test that fails when a variable has none. Each new route must also be declared in `INTENDED`, the methods AS expects; otherwise `AS#refusesUnmappedMethods` fails. Settled in group 4 (R90).

# Slice 11d requirements traceability, group 4

Date: 2026-12-23
Slice: 11d (admin writes of the home content), group 4 (admin creation, rename,
deletion and ordering of the bubbles)

## Rule

The rule of group 1 applies. Requirements are numbered R60 to R90 and mutations
MW157 to MW259. Group 4 has nine code and test commits: the entity (C1), the
limit of a group (C2), the routes declared in one place (C2b), the creation
(C3), the rename (C4), the deletion (C5), the ordering (C6), the strict JSON and
leak tests (C7), the security tests (C8). Each mutation was written down, with
its exact form, the classes run and the reds expected by name, before it was
played. Two mutations were replayed: MW129 of group 3 after C2b, and MW211 after
C7. 103 numbers, 103 runs kept. Decisions will be recorded in ADR 0021 at the
end of the slice.

Short names used below: BU is `HomeBubbleUpdateTest`, BG is
`HomeBubblesGroupTest`, SL is `HomeSeedReaderLimitTest`, SS is
`HomeSeederLimitTest`, BC is `AdminBubbleCreateEndpointTest`, BR is
`AdminBubbleRenameEndpointTest`, BE is `AdminHomeRouteExamplesTest`, BN is
`AdminBubbleUniqueNetTest`, BD is `AdminBubbleDeleteEndpointTest`, BF is
`AdminBubbleDeleteFailureTest`, BO is `AdminBubbleOrderEndpointTest`, BJ is
`AdminBubbleStrictJsonTest`, BK is `AdminBubbleLeakTest`, BX is
`AdminBubbleDatabaseErrorLeakTest`, BS is `AdminBubbleSecurityTest`. Older
classes: HB is `HomeBubblesTest`, HL is `HomeBubblesLeakTest`, SR is
`HomeSeedReaderTest`, AS is `AdminHomeSecurityTest`, AC is `AdminHomeCorsTest`,
AG is `AdminHomeRoutesGuardTest`. A number in brackets is the index of a case of
a parameterized test, a number after a colon a line of the test file.

The routes, all under `/api/admin/home`:

| Route | Body | Accepted |
| --- | --- | --- |
| `POST /bubbles` | `group`, `label` | 201 with the id and the normalized label |
| `PUT /bubbles/{id}` | `label` | 204 |
| `DELETE /bubbles/{id}` | none | 204 |
| `PUT /bubbles/groups/{group}/order` | `ids`, all the ids of the group | 204 |

## Counts

Backend, the 15 test classes added by group 4:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- |
| `home.HomeBubbleUpdateTest` | 4 | 0 | 4 |
| `home.HomeBubblesGroupTest` | 0 | 2 | 6 |
| `home.HomeSeedReaderLimitTest` | 2 | 1 | 7 |
| `home.HomeSeederLimitTest` | 2 | 0 | 2 |
| `controller.AdminBubbleCreateEndpointTest` | 10 | 4 | 25 |
| `controller.AdminBubbleRenameEndpointTest` | 9 | 5 | 31 |
| `controller.AdminHomeRouteExamplesTest` | 1 | 0 | 1 |
| `controller.AdminBubbleUniqueNetTest` | 3 | 1 | 5 |
| `controller.AdminBubbleDeleteEndpointTest` | 3 | 4 | 19 |
| `controller.AdminBubbleDeleteFailureTest` | 2 | 0 | 2 |
| `controller.AdminBubbleOrderEndpointTest` | 3 | 7 | 33 |
| `controller.AdminBubbleStrictJsonTest` | 0 | 1 | 9 |
| `controller.AdminBubbleLeakTest` | 2 | 3 | 18 |
| `controller.AdminBubbleDatabaseErrorLeakTest` | 4 | 0 | 4 |
| `controller.AdminBubbleSecurityTest` | 1 | 4 | 29 |
| Group 4 total | 46 | 32 | 195 |

Test support added: `testsupport.HiddenBubbles` and `home.SeedBubbles`;
`testsupport.AdminHttp` gained `delete`; `testsupport.AdminHomeRoutes` gained
`INTENDED`, moved from AS, and an example value for each path variable. AS is
the only existing test class changed: it reads both from there, and its
assertions did not change.

Whole backend suite (`./mvnw test`): `Tests run: 1851, Failures: 0, Errors: 0,
Skipped: 0` followed by `BUILD SUCCESS`; 177 surefire reports. The group 4
delta is 195 cases and 15 reports over the group 3 total of 1656 cases and 162
reports. Of the 195 cases, 193 were seen red by an assertion failure; the other
two are the preconditions BK :114 and BX :115.

## Requirements and observed mutations

The mutation column holds every mutation of group 4 that turned an assertion of
the row red, except for R84, which holds only the four that touch another table.
The assertions of AS and AG also have mutations of group 3.

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R60 | Renaming a bubble is all or nothing: the label and its key change together, normalized; a refused label changes no value | `BU#renamesLabelAndKey` :28, `BU#refusedLabelChangesNothing` :37 | MW157, MW158 | Proven |
| R61 | Moving a bubble is all or nothing: the position changes; a refused position changes no value | `BU#movesToThePosition` :45, `BU#refusedPositionChangesNothing` :53 | MW159, MW160 | Proven |
| R62 | One rule tells a duplicate, for the initial content and for the admin writes: same group and same label key | `BG#tellsADuplicate` :26 (3 cases) | MW165, MW235, MW236 | Proven |
| R63 | One rule tells whether a group is full: 19 and 20 bubbles fit, 21 do not | `BG#fitsInAGroup` :43 (3 cases) | MW161, MW162, MW237 | Proven |
| R64 | The initial content follows this limit group by group, and the refusal names the group; an absent group is still refused as missing | `SL#acceptsTwentyInEveryGroup` :26, `SL#refusesTwentyOneInAGroup` :40 (5 cases), `SL#refusesANullGroup` :46 | MW161, MW162, MW163, MW164, MW235, MW236, MW237, MW239 | Proven |
| R65 | An initial content with 21 bubbles in one group stops the startup and saves nothing; no refused label is in the exception nor in the output | `SS#refusesToStart` :49, `SS#refusalLeaksNothing` :64 | MW161, MW163, MW166, MW237, MW238 | Proven |
| R66 | A valid POST answers 201 with the id and the label, and stores the bubble after the last position of its group, gaps included, or at 0 in an empty group | `BC#createsAtTheEnd` :118, `BC#appendsAfterAGap` :130, `BC#createsTheFirst` :138 | MW167, MW168, MW174, MW225 | Proven |
| R67 | The label is stored and answered normalized | `BC#storesNormalizedLabel` :147 | MW173, MW174, MW225 | Proven |
| R68 | On the POST, a broken rule, a missing group included, gives 400 `invalid_content` with the field and the rule, never the value; nothing is stored | `BC#refusesBrokenRule` :156 (7 cases) | MW220, MW240 | Proven |
| R69 | On the POST, a label already in the group, whatever its case, gives 409 `duplicate_bubble`; the same label in another group is accepted | `BC#refusesDuplicate` :163 (2 cases), `BC#duplicateInAFullGroupIsADuplicate` :172, `BC#acceptsTheSameLabelInAnotherGroup` :180 | MW169, MW174, MW204, MW206, MW208, MW220, MW223, MW225, MW241, MW242 | Proven |
| R70 | The twentieth bubble of a group is accepted; with 20 or 21 already there, the POST gives 409 `limit_reached` and stores nothing; a full group does not block the others | `BC#respectsTheLimit` :193 (3 cases), `BC#fullGroupDoesNotBlockTheOthers` :204 | MW168, MW170, MW171, MW172, MW174, MW176, MW177, MW220, MW225 | Proven |
| R71 | Order of the refusals of the POST: unreadable body, absent profile, content, duplicate, limit | `BC#duplicateInAFullGroupIsADuplicate` :172, `BC#brokenRuleInAFullGroupIsABrokenRule` :213, `BC#answersUnavailableFirst` :223 (3 cases), `BC#refusesUnreadableBodyBeforeTheProfileCheck` :232 | MW169, MW175, MW204, MW206, MW208, MW220, MW232, MW241, MW242, MW243 | Proven, with a limit (see Limits) |
| R72 | A valid PUT of a bubble answers 204 without a body and changes the label and its key only, normalized; the limit does not apply to a full group | `BR#renamesInPlace` :122, `BR#storesNormalizedLabel` :129, `BR#renamesInAFullGroup` :143 | MW179, MW185, MW186, MW224, MW226 | Proven |
| R73 | A bubble is not its own duplicate: a change of case only, or the same label, is accepted | `BR#acceptsACaseChangeOfItsOwnLabel` :149, `BR#acceptsTheSameLabel` :156 | MW178, MW179, MW185, MW186, MW226 | Proven |
| R74 | A rename to the label of another bubble of the group, placed before or after, gives 409 `duplicate_bubble`; a label of another group is accepted | `BR#refusesDuplicateOfAnother` :163 (2 cases), `BR#acceptsALabelOfAnotherGroup` :169 | MW179, MW185, MW186, MW206, MW208, MW223, MW226 | Proven |
| R75 | On the PUT, a broken rule gives 400 `invalid_content` with the field and the rule, never the value; nothing changes | `BR#refusesBrokenRule` :177 (5 cases) | MW186 | Proven, with a limit (see Limits) |
| R76 | On the PUT and the DELETE, only the exact writing of a positive long is an id, otherwise 400 `invalid_request`; an id that no bubble has gives 404 `bubble_not_found`; nothing changes | `BR#refusesInvalidId` :185 (8 cases), `BR#refusesUnknownId` :193 (3 cases), `BD#refusesInvalidId` :149 (8 cases), `BD#refusesUnknownId` :156 (2 cases) | MW180, MW181, MW182, MW183, MW184, MW247, MW248 | Proven |
| R77 | Order of the refusals of the PUT and of the DELETE: unreadable body or invalid id, absent profile, unknown id, then for the PUT content and duplicate | `BR#refusesUnknownId` :193, `BR#answersUnavailableFirst` :203 (4 cases), `BR#refusesInvalidIdBeforeTheProfileCheck` :211, `BR#refusesUnreadableBodyFirst` :219, `BD#answersUnavailableFirst` :165 (2 cases), `BD#refusesInvalidIdBeforeTheProfileCheck` :173 | MW180, MW181, MW184, MW188, MW194, MW229, MW230, MW233, MW247 | Proven, with a limit (see Limits) |
| R78 | A valid DELETE answers 204 without a body and gives the other bubbles of the group the positions 0 to n-1, in the same order, gaps included; the other groups keep theirs | `BD#deletesAndRenumbers` :127 (4 cases), `BD#renumbersAGroupWithGaps` :142 | MW189, MW190, MW191, MW192, MW227, MW250 | Proven |
| R79 | The deletion and the renumbering are one transaction: a renumbering refused by the database gives 500 and keeps the bubble and every position | `BF#failedRenumberingKeepsTheBubble` :119 | MW189, MW193, MW250 | Proven |
| R80 | A valid order answers 204 without a body and gives the group the positions 0 to n-1 in the order of the ids; the order already stored is accepted and closes the gaps; an empty list is accepted for an empty group | `BO#ordersTheGroup` :127 (3 cases), `BO#keepsTheSameOrder` :134 (2 cases), `BO#acceptsAnEmptyListForAnEmptyGroup` :140 | MW199, MW203, MW228, MW256 | Proven |
| R81 | A list that is not exactly the group (unknown id, missing one, id of another group, empty list) gives 409 `stale_order`; no position changes | `BO#refusesStaleList` :147 (7 cases) | MW195, MW196, MW201, MW203, MW254 | Proven |
| R82 | An unusable list (absent, `null`, `null` element, text, decimal, zero, negative, repeated id, unreadable JSON) or a group that is not an exact code gives 400 `invalid_request`, before the absent profile; the absent profile is answered before `stale_order` | `BO#refusesMalformedList` :154 (9 cases), `BO#refusesInvalidGroup` :161 (4 cases), `BO#refusesMalformedBeforeTheProfileCheck` :170 (3 cases), `BO#refusesInvalidGroupBeforeTheProfileCheck` :178, `BO#answersUnavailableBeforeStale` :187 (2 cases) | MW197, MW198, MW200, MW202, MW211, MW231, MW234, MW251, MW252, MW253, MW255 | Proven |
| R83 | Right after each write, `GET /api/home` and `GET /api/admin/home` both show the change | `BC#bothReadsShowTheChange` :241, `BR#bothReadsShowTheChange` :228, `BD#bothReadsShowTheChange` :181, `BO#bothReadsShowTheChange` :195 | MW168, MW174, MW179, MW185, MW186, MW189, MW190, MW191, MW192, MW199, MW225, MW227, MW228, MW256 | Proven |
| R84 | A write of the bubbles touches one table: profile, steps and main hobbies are the same row by row | The rows of the four tables are part of every assertion of BC, BR, BD and BO, except `BC#bothReadsShowTheChange` and `BR#bothReadsShowTheChange`; among them `BC#createsAtTheEnd` :118, `BR#renamesInPlace` :122, `BD#deletesAndRenumbers` :127, `BO#ordersTheGroup` :127 | MW225, MW226, MW227, MW228 | Proven |
| R85 | The Java check refuses a duplicate first; when it saw nothing, the unique constraint refuses it with the same 409 `duplicate_bubble`, on the creation and on the rename | `BN#javaRefusesFirst` :95 (2 cases), `BN#databaseRefusesTheCreation` :104, `BN#databaseRefusesTheRename` :114; control `BN#spyReachesTheDatabase` :123 | MW204, MW205, MW206, MW207, MW216, MW246; MW244 (control) | Proven |
| R86 | The three bodies are read strictly on the real routes: unknown field, repeated key, number for an enum, number for a text give 400 `invalid_request`; nothing changes | `BJ#refuses` :90 (9 cases), `AG#everyBodyIsStrict` :93 | MW209, MW210, MW211 | Proven |
| R87 | With the production configuration and real HTTP, what the client sent, in the path or in the body, is in neither the answer nor the output, and a refusal writes no line at WARN or ERROR; an accepted write never logs the content | `BK#refusalLeaksNothing` :136 (7 cases), `BK#refusalWritesNoLine` :151 (7 cases), `BK#acceptedWriteNeverLogsTheContent` :163 (2 cases); control `BK#warningsReachTheCapturedOutputAndTheirLevelIsRead` :124 | MW209, MW212, MW213; MW257 (control) | Proven, with a limit (see Limits) |
| R88 | A creation refused by the database shows no value, in the answer or in the output: 500 `internal_error` with one ERROR line, the fixed text with the SQLState, or 409 from the unique constraint; a failed deletion does not write the labels it has read | `BX#databaseErrorLeaksNothing` :127, `BX#databaseErrorWritesOneErrorLine` :140, `BX#uniqueNetLeaksNothing` :155, `BF#failedRenumberingLeaksNothing` :129 | MW189, MW214, MW215, MW249, MW250 | Proven, with a limit (see Limits) |
| R89 | The four routes serve a valid request with the cookie and the token; without the cookie they give one same 401, whatever the body, the path and the existence of the id; without the token, 403; a listed origin and its preflight, 403 without any CORS permission; the tables are unchanged after each refusal; a route without its valid request here fails | `BS#acceptsWithCookieAndCsrf` :136 (4 cases), `BS#refusesWithoutCookie` :143 (12 cases), `BS#refusesWithoutCsrf` :150 (4 cases), `BS#listedOriginIsRefused` :161 (8 cases), `BS#coversEveryBubbleRoute` :173; `AS#refusesWithoutCookie` :135, `AS#refusesWithoutCsrf` :151, `AS#refusesWithoutCookieAndCsrf` :167, `AS#refusesUnmappedMethods` :191; `AG#everyRouteIsOnAMarkedController` :78 | MW217, MW218, MW219, MW220, MW221, MW222, MW258, MW259 | Proven, with a limit (see Limits) |
| R90 | Every path variable of the admin home routes has an example value, so that the guards request a real route | `BE#everyVariableHasAnExample` :48 (non-emptiness), :59 | MW187, MW221, MW245 | Proven |

## Mutations

No number is missing. The numbers do not follow the order of the runs:

- MW222, planned with the security tests, was played after C2b, which it concerns.
- MW204 to MW208 and MW216 were planned with the leak tests; they were played after C4, on BN and the two endpoint tests.
- MW211 was moved forward from C7 to C6, because MW253 proves the form of the 400 only, not the strict reading.
- MW240 to MW259 were added to the plan, each before it was played, most of them for an assertion or a case that nothing turned red.
- MW160 changed its form before it was played: an empty `moveTo` would also have turned BU :53 red.

Replays:

- MW129 (group 3), after C2b changed `AdminHomeRoutes`, the file it mutates: the same 9 reds as in group 3, with the same messages: AG :61, :70, :85, :100; AS :119, :125, :141, :157, :180.
- MW211, first played after C6 on BO only: 2 failures, BO :154 [4], [5]. Replayed after C7 on BJ, AG and BO: 5 failures. The table gives the replay.

The logs and reports of the replaced runs are kept apart and are not in the
crossing.

| # | Mutation | Classes run | Observed red | Verdict |
| --- | --- | --- | --- | --- |
| MW157 | `rename` does not assign the label key | BU | BU :28 | As announced, 1 failure |
| MW158 | `rename` assigns the raw label before the check | BU | BU :37 | As announced, 1 failure |
| MW159 | `moveTo` assigns the raw position before the check | BU | BU :53 | As announced, 1 failure |
| MW160 | `moveTo` checks and does not assign | BU | BU :45 | As announced, 1 failure |
| MW161 | Limit of 21 | BG, SL, SS, HB, HL | BG :43 [3]; SL :40 [1] to [5]; SS :49, :64 | As announced, 8 failures |
| MW162 | Limit of 19 | BG, SL, SS, HB, HL | BG :43 [2]; SL :26, :40 [2] to [5] | As announced, 6 failures |
| MW163 | The limit removed from `HomeSeedReader` | BG, SL, SS, HB, HL | SL :40 [1] to [5]; SS :49, :64 | As announced, 7 failures |
| MW164 | The reader counts the bubbles of all the groups read so far | BG, SL, SS, HB, HL | SL :26, :40 [3], [4], [5] | As announced, 4 failures |
| MW165 | `holdsDuplicate` never finds one | BG, SL, SS, HB, HL | BG :26 [1]; HB :27, :32, :37; HL :39, :54, :64, :71 | As announced, 8 failures |
| MW166 | The reader prints the refused labels (artificial) | BG, SL, SS, HB, HL | SS :64 | As announced, 1 failure; witness in the output on purpose |
| MW167 | Position = number of bubbles, not last position + 1 | BC | BC :130 | As announced, 1 failure |
| MW168 | The new bubble stays at position 0 | BC | BC :118, :130, :193 [1], :204, :241 | As announced, 5 failures |
| MW169 | The limit checked before the duplicate | BC | BC :172 (`limit_reached`) | As announced, 1 failure |
| MW170 | The limit removed from the creation | BC | BC :193 [2], [3] (201) | As announced, 2 failures |
| MW171 | `fitsInGroup` refuses 21 only | BC, BG | BC :193 [3] (201) | As announced, 1 failure |
| MW172 | The limit counts the whole table | BC | BC :193 [1], :204 (409) | As announced, 2 failures |
| MW173 | The answer holds the label as received | BC | BC :147 | As announced, 1 failure |
| MW174 | The creation answers 200 | BC | BC :118, :130, :138, :147, :180, :193 [1], :204, :241 | As announced, 8 failures |
| MW175 | The bubble is built before the profile is required | BC | BC :223 [2] (400) | As announced, 1 failure |
| MW176 | The bubble is saved before the limit is checked, with `noRollbackFor = BubbleLimitException.class` | BC | BC :193 [2], [3] (same 409, one row too many) | As announced, 2 failures |
| MW177 | The handler of `BubbleLimitException` removed | BC | BC :193 [2], [3] (500) | As announced, 2 failures |
| MW178 | A renamed bubble is compared with itself too | BR | BR :149, :156 (409) | As announced, 2 failures |
| MW179 | `@Transactional` removed from the rename | BR | BR :122, :129, :143, :149, :169, :228 (204, nothing written) | As announced, 6 failures |
| MW180 | The content checked before the id is looked up | BR | BR :193 [3] (400) | As announced, 1 failure |
| MW181 | An unknown id is ignored by the rename | BR | BR :193 [1], [2], [3] (204) | As announced, 3 failures |
| MW182 | The id pattern accepts a leading zero | BR | BR :185 [1], [2] (404) | As announced, 2 failures |
| MW183 | The overflow of the id is not handled | BR | BR :185 [7] (500) | As announced, 1 failure |
| MW184 | `InvalidHomeRequestException` removed from `InvalidRequestAdvice` | BR | BR :185 [1] to [8], :211 (500) | As announced, 9 failures |
| MW185 | The rename moves the bubble to the end of its group | BR | BR :122, :129, :143, :149, :156, :169, :228 | As announced, 7 failures |
| MW186 | The rename moves the bubble far away before its checks, with `noRollbackFor` on the content and duplicate refusals | BR | BR :122, :129, :143, :149, :156, :163 [1], [2], :169, :177 [1] to [5], :228 (right answers, position changed) | As announced, 14 failures |
| MW187 | Test support mutation: no example value for `id` | BE, AS | BE :59; by error, AS :132, :148, :164, :188 (`IllegalArgumentException`) | As announced, 1 failure and 4 errors |
| MW188 | The profile is not required by the rename | BR | BR :203 [1] to [4] (204, 404, 400, 409) | As announced, 4 failures |
| MW189 | The deletion does not renumber | BD, BF | BD :127 [1], [2], :142, :181; BF :119, :129 (204) | As announced, 6 failures |
| MW190 | The renumbering starts at 1 | BD, BF | BD :127 [1], [2], [3], :142, :181 | As announced, 5 failures |
| MW191 | The renumbering covers every group | BD, BF | BD :127 [1] to [4], :142, :181 | As announced, 6 failures |
| MW192 | The bubble is not deleted, the others are renumbered | BD, BF | BD :127 [1] to [4], :142, :181 | As announced, 6 failures |
| MW193 | `@Transactional` removed from the deletion, with an explicit save of the others | BD, BF | BF :119 (same 500, the bubble is gone) | As announced, 1 failure |
| MW194 | The profile is not required by the deletion | BD, BF | BD :165 [1], [2] (204, 404) | As announced, 2 failures |
| MW195 | The order compares the sizes only | BO | BO :147 [1], [4] (500) | As announced, 2 failures |
| MW196 | A missing id is accepted in the order | BO | BO :147 [3], [6] (204) | As announced, 2 failures |
| MW197 | A repeated id is not refused by the record | BO | BO :154 [8], :170 [2] (204, 503) | As announced, 2 failures |
| MW198 | Zero and a negative id are not refused by the record | BO | BO :154 [6], [7] (409) | As announced, 2 failures |
| MW199 | The order is written backwards | BO | BO :127 [1], [2], :134 [1], [2], :195 | As announced, 5 failures |
| MW200 | The group is compared in upper case | BO | BO :161 [1], :178 (204, 503) | As announced, 2 failures |
| MW201 | The known ids are moved before the list is checked, with `noRollbackFor = StaleBubbleOrderException.class` | BO | BO :147 [1] to [5] (same 409, positions changed) | As announced, 5 failures |
| MW202 | The profile is not required by the order | BO | BO :187 [1], [2] (204, 409) | As announced, 2 failures |
| MW203 | An empty list is refused by the record | BO | BO :140, :147 [6] (400) | As announced, 2 failures |
| MW204 | The Java check of the duplicate removed, in the creation and the rename | BN, BC, BR | BN :95 [1], [2] (refused by the database); BC :172 (`limit_reached`) | As announced, 3 failures |
| MW205 | The unique constraint is not recognised by `HomeContentWriteAdvice` | BN, BC, BR | BN :104, :114 (500) | As announced, 2 failures |
| MW206 | MW204 and MW205 together | BN, BC, BR | BN :95 [1], [2], :104, :114; BC :163 [1], [2], :172; BR :163 [1], [2] | As announced, 9 failures |
| MW207 | The unique constraint removed from `schema.sql` | BN, BC, BR | BN :104, :114 (201, 204, duplicate stored) | As announced, 2 failures |
| MW208 | MW204 and MW207 together | BC, BR | BC :163 [1], [2], :172; BR :163 [1], [2] | As announced, 5 failures |
| MW209 | `@StrictJsonBody` removed from `AdminBubbleRequest` | BJ, AG, BK | BJ :90 [1] to [4] (201); AG :93; BK :136 [1], :151 [1] (201) | As announced, 7 failures |
| MW210 | `@StrictJsonBody` removed from `AdminBubbleLabelRequest` | BJ, AG | BJ :90 [5], [6], [7] (204); AG :93 | As announced, 4 failures |
| MW211 | `@StrictJsonBody` removed from `AdminBubbleOrderRequest` | BJ, AG, BO | BJ :90 [8], [9]; AG :93; BO :154 [4], [5] (204, new order written) | As announced, 5 failures (replay) |
| MW212 | The controller writes the body at WARN, in the three methods that read one | BK | BK :136 [2], [5], [6], :151 [2] to [6], :163 [1], [2] | As announced, 10 failures; witness in the output on purpose |
| MW213 | The controller writes the path variable at WARN, in the three methods that have one | BK | BK :136 [3], [4], [7], :151 [3], [4], [5], [7] | As announced, 7 failures; witness in the output on purpose |
| MW214 | The 409 of the constraint writes the message of the exception at WARN | BX | BX :155 | As announced, 1 failure; witness in the output on purpose |
| MW215 | The ERROR line holds the message of the root cause | BX | BX :127, :140 | As announced, 2 failures; witness in the output on purpose |
| MW216 | Test mutation: the lines that hide the stored bubble replaced by empty lines | BN | BN :104, :114 (refused by Java) | As announced, 2 failures |
| MW217 | `permitAll` for the bubble routes, before the protected paths | AS, BS | AS :135; BS :143 [1] to [12] | As announced, 13 failures |
| MW218 | The CSRF check ignores the bubble routes | AS, BS | AS :151, :167; BS :150 [1] to [4] | As announced, 6 failures |
| MW219 | The creation also mapped to PUT | AS, BS | AS :191; BS :173 | As announced, 2 failures |
| MW220 | `@HomeContentWrites` removed from `AdminHomeBubbleController` | AG, BC | AG :78; BC :156 [1] to [7], :163 [1], [2], :172, :193 [2], [3], :213 (500 of `/error`) | As announced, 14 failures |
| MW221 | Test support mutation: `AdminHomeRoutes` looks for `/api/admin/homex` (form of MW129) | AS, BE, BS | AS :119, :125, :141, :157, :180; BE :48; BS :173 | As announced, 7 failures |
| MW222 | Test support mutation: the profile route removed from `INTENDED` | AS, AG | AS :191 (204, the route is named) | As announced, 1 failure |
| MW223 | The duplicate looked for in every group: list and key without the group | BC, BR | BC :180; BR :169 (409) | As announced, 2 failures |
| MW224 | The limit also applied to the rename | BR | BR :143 (409) | As announced, 1 failure |
| MW225 | The creation also deletes the profile (artificial) | BC | BC :118, :130, :138, :147, :180, :193 [1], :204, :241 | As announced, 8 failures |
| MW226 | The rename also deletes the steps (artificial) | BR | BR :122, :129, :143, :149, :156, :169 | As announced, 6 failures |
| MW227 | The deletion also deletes the main hobbies (artificial) | BD, BF | BD :127 [1] to [4], :142, :181 | As announced, 6 failures |
| MW228 | The order also deletes the profile (artificial) | BO | BO :127 [1], [2], [3], :134 [1], [2], :140, :195 | As announced, 7 failures |
| MW229 | The profile required before the id is read, on the rename | BR | BR :211 (503) | As announced, 1 failure |
| MW230 | The same, on the deletion | BD, BF | BD :173 (503) | As announced, 1 failure |
| MW231 | The profile required before the group is read, on the order | BO | BO :178 (503) | As announced, 1 failure |
| MW232 | The profile required before the body is read, by a `@ModelAttribute` method (artificial) | BC | BC :232 (503) | As announced, 1 failure |
| MW233 | Same form | BR | BR :211, :219 (503) | As announced, 2 failures |
| MW234 | Same form | BO | BO :170 [1], [2], [3], :178 (503) | As announced, 4 failures |
| MW235 | The key of `holdsDuplicate` without the group | BG, SL, SS, HB, HL | BG :26 [2]; HB :45; SL :26 | As announced, 3 failures |
| MW236 | `holdsDuplicate` always finds one | BG, SL, SS, HB, HL | BG :26 [2], [3]; HB :45, :50, :55, :60; SL :26 | As announced, 7 failures |
| MW237 | `fitsInGroup` accepts 20 only | BG, SL, SS, HB, HL | BG :43 [1]; SL :46; SS :49, :64 | As announced, 4 failures |
| MW238 | The refusal of the reader has a cause that holds the labels (artificial) | BG, SL, SS, HB, HL | SS :64 | As announced, 1 failure; witness in the output on purpose |
| MW239 | The size of a group read before its presence is checked | BG, SL, SS, HB, HL, SR | SL :46; SR :314 [1] to [5] | As announced, 6 failures |
| MW240 | A missing group replaced by a default one | BC | BC :156 [1], [2] (201) | As announced, 2 failures |
| MW241 | The handler of `DuplicateBubbleException` removed | BC | BC :163 [1], [2], :172 (500) | As announced, 3 failures |
| MW242 | The limit checked before the content | BC | BC :172, :213 (`limit_reached`) | As announced, 2 failures |
| MW243 | The profile is not required by the creation | BC | BC :223 [1], [2], [3] (201, 400, 409) | As announced, 3 failures |
| MW244 | Test support mutation: `HiddenBubbles` hides every bubble | BN | BN :95 [1], [2], :104, :114, :123 | As announced, 5 failures |
| MW245 | Test support mutation: `AdminHomeRoutes` finds `/api/admin/home` only | BE | BE :48 | As announced, 1 failure |
| MW246 | The bubble renamed before its group is read | BN, BR | BN :95 [2], :114 (refused during the read, not at the commit) | As announced, 2 failures |
| MW247 | The deletion reads the id with `Long.parseLong` alone | BD, BF | BD :149 [1] to [8], :173 (404, or 500) | As announced, 9 failures |
| MW248 | An unknown id is ignored by the deletion | BD, BF | BD :156 [1], [2] (204) | As announced, 2 failures |
| MW249 | The deletion writes the label at INFO (artificial) | BD, BF | BF :129 | As announced, 1 failure; witness in the output on purpose |
| MW250 | The bubbles after the deleted one move by one, instead of 0 to n-1 | BD, BF | BD :142; BF :119, :129 (204) | As announced, 3 failures |
| MW251 | An absent or `null` list read as an empty one | BO | BO :154 [1], [2], :170 [1] (409, 503) | As announced, 3 failures |
| MW252 | The `null` elements dropped from the list | BO | BO :154 [3] (204) | As announced, 1 failure |
| MW253 | `HttpMessageNotReadableException` removed from `InvalidRequestAdvice` | BO | BO :154 [4], [5], [9], :170 [3] (400 with the body of `/error`) | As announced, 4 failures |
| MW254 | An id too many is accepted in the order | BO | BO :147 [2], [5], [7] (500) | As announced, 3 failures |
| MW255 | The group read with `BubbleGroup.valueOf` | BO | BO :161 [1] to [4], :178 (500) | As announced, 5 failures |
| MW256 | `@Transactional` removed from the order | BO | BO :127 [1], [2], [3], :134 [2], :195 (204, nothing written) | As announced, 5 failures |
| MW257 | The logger of the controllers set to ERROR in `application.yml` | BK | BK :124 | As announced, 1 failure |
| MW258 | `denyAll` for the bubble routes, before the protected paths | AS, BS | AS :191; BS :136 [1] to [4] (403) | As announced, 5 failures |
| MW259 | The bubble routes registered with the listed origins and their methods, before `/api/admin/**` | AC, BS | BS :161 [1] to [8] | As announced, 8 failures |

In all, 395 failures and 4 errors over the 103 runs, all announced.

Under MW217 and MW218, the messages of the four valid requests show the wrong
status and the changed rows together. So the comparison of the tables in BS is
proven to work, and does not only repeat the status.

## Decisions

Order of the refusals, by route. The 401 and the 403 of the security filters
come before all of them:

| Route | Order |
| --- | --- |
| `POST /bubbles` | Unusable body (400 `invalid_request`), absent profile (503 `profile_unavailable`), content (400 `invalid_content`), duplicate (409 `duplicate_bubble`), limit (409 `limit_reached`) |
| `PUT /bubbles/{id}` | Unusable body or id (400 `invalid_request`), absent profile (503), unknown id (404 `bubble_not_found`), content (400 `invalid_content`), duplicate (409 `duplicate_bubble`) |
| `DELETE /bubbles/{id}` | Invalid id (400 `invalid_request`), absent profile (503), unknown id (404 `bubble_not_found`) |
| `PUT /bubbles/groups/{group}/order` | Unusable body, list or group (400 `invalid_request`), absent profile (503), outdated list (409 `stale_order`) |

- Duplicate before limit: in a full group, a label already there is answered `duplicate_bubble`. Deleting another bubble would not make this label acceptable, so `limit_reached` would mislead.
- 409 `stale_order`: the list must hold exactly the ids of the group. A list that differs was made from an outdated page; it is refused whole, never applied in part, and the dashboard has to read the group again. A list that no group could match (absent, repeated id, id that is not positive) is a malformed request, 400.
- The deletion and the renumbering are one transaction. If the renumbering fails, the bubble comes back. MW193 proves it: with separate transactions, the answer is the same 500 but the bubble is gone.
- The order has no test of a failure in the middle. Without `@Transactional` nothing at all is written (MW256), so every position leaves in one transaction, and no deletion could be committed apart.
- The end of a group is its last position plus one, not its number of bubbles: a group may have gaps. A deletion and an order close them.
- A rename keeps the id, the group and the place, and is compared with the other bubbles of the group only. The limit does not apply to it.
- The limit of 20 is one constant of `HomeBubbles`, used by the initial content and by the creation. The initial content is refused with its own message; no `ContentRule` was added.
- The duplicate has two defences, the Java check and the unique constraint, with the same answer. Each was mutated alone, then both together (MW204 to MW208). The refusal of the database comes at the save for a creation, and at the commit for a rename.
- The group is read before the bubble is modified: a query sends the pending changes first, so a rename made earlier would leave during that read (MW246).
- The id and the group are received as text and compared exactly. The conversion of Spring would accept other writings, and quote the refused value.
- The ids are checked in the constructor of the request record, before the controller runs, and the exception holds no id.
- Strict reading matters for the order: without it, an id sent as a text or as a decimal is converted to a known id, and the group is reordered with 204 (MW211).
- No lock, no version and no `@DynamicUpdate`: one admin, and the last write wins, as for the profile.
- C7 and C8 add tests only. They were green when written, so the mutations alone prove them.

## Crossing

Crossing of every assertion added by the slice so far (groups 1 to 4) with the
reds of the 262 runs: 235 assertions (156 of groups 1 to 3, 79 of group 4), 226
seen red by an assertion failure, 0 seen red by an error only, 9 never red, 0
red outside an assertion. 73 reds fell in tests that the slice did not change:
the 56 of group 3, and 17 of group 4 (7 of MW165, 1 of MW235, 4 of MW236, 5 of
MW239). 11 errors are not counted: the 7 of group 3 and the 4 of MW187. Within
group 4, a witness was found only in the output, and only where a mutation
prints it on purpose (MW166, MW212, MW213, MW214, MW215, MW238 and MW249), never
in a failure message.

The 9 assertions never red, by file and line:

| Assertion | Test | Why it is never red |
| --- | --- | --- |
| `HomeWriteErrorLeakTest.java:98` | `productionWarningsReachTheCapturedOutput` | Control of group 1: a WARN line written by the test reaches the captured output |
| `StrictJsonBodyEndpointTest.java:73` | `validBodyIsRead` | Control of group 1: a valid marked body gives 204, so the refusals have no other cause |
| `StrictJsonLoginTest.java:55` | `validLoginAnswersNoContent` | Control of group 1: the valid login that R16 compares to |
| `StrictJsonBodyLeakTest.java:96` | `warningsReachTheCapturedOutputAndTheirLevelIsRead` | Control of group 1: a WARN line is captured and its level is read |
| `AdminProfileLeakTest.java:125` | `usesItsOwnInMemoryDatabase` | Precondition of group 3: the class uses its own in-memory database. A mutation of the address could reach the local database file |
| `AdminProfileDatabaseErrorLeakTest.java:103` | `usesItsOwnInMemoryDatabase` | Precondition of group 3, for the same reason: the `ALTER` must never reach the local database file |
| `AdminHomeCorsTest.java:120` | `sameOriginUpdateIsServed` | Positive witness of group 3: a request from the same origin is not CORS, so no mutation of the CORS configuration changes it |
| `AdminBubbleLeakTest.java:114` | `usesItsOwnInMemoryDatabase` | Precondition of group 4: the rows of the class live in its own in-memory database. Only a change of the test or of its start could turn it red, not a change of the production code |
| `AdminBubbleDatabaseErrorLeakTest.java:115` | `usesItsOwnInMemoryDatabase` | Precondition of group 4, for the same reason: the `ALTER` must never reach the local database file |

## Limits

Two requests at the same time, without a lock. These three cases are deduced
from the code, not tested:

- Two DELETE of the same bubble can give a 500 for one of them, instead of a 404.
- Two POST in the same group can exceed 20 bubbles: each counts the group before the other is committed. With the same label, the unique constraint still refuses one of them (R85).
- An order can write back the old label of a bubble renamed in the meantime: Hibernate updates every column of a changed row.

What the tests cannot see:

- "Content before duplicate" is not observable (R71, R77): a refused label has no key, so no body is both invalid and a duplicate. Both orders give the same answer.
- "Unreadable body" and "invalid id" are not ordered by a test (R77): both give the same 400 `invalid_request`.
- R75 has one mutation, MW186, which leaves the 400 right and changes the row. So "nothing changes" is isolated on the rename, but the status and the body of this 400 are not. The same exception and the same handler are proven on the creation (MW220, MW240).
- The message of H2 for a refused CHECK quotes no value. So `AdminBubbleDeleteFailureTest.java:129` proves only that our code does not write a label it has read (MW249), not that a message of the database stays inside. That is proven by BX, where H2 quotes the witness.
- `BK#refusalLeaksNothing` [1], the unreadable JSON: MW209 proves the refusal, not the absence of a leak. The absence is proven by MW151 on the profile, with the same handler.
- "Witness in the answer" was not seen red in C7. It was by MW12 (group 1) and MW154 (group 3), for the body of the 500.
- The empty body of the 403 in BS is the one of MockMvc, which does not go through `/error`. The real body will be seen in the curl scenario of group 5. Seen there: `timestamp`, `status`, `error` and `path` only (group 5, "The 403 and the 401").
- The paths refused by the firewall of Spring (an encoded slash such as `a%2Fb`, or `;`) are not tested.

What the routes do not do:

- In the initial content, the limit is refused before an invalid label; on the POST, the content comes first. The two orders differ, and this is accepted.
- Two bubbles of a group cannot exchange their labels in one request: the first rename is a duplicate.

## Debt

- The pattern of an id is written twice, in `selection.AdminRepositoryService` and in `controller.HomePathVariables`. This was accepted when the plan of the group was approved.
- `adminToken()` is still copied between `HomeWriteErrorLeakTest` and `StrictJsonBodyLeakTest`, as in group 3. Group 4 adds no copy.
- `testsupport.HomeTables.clear` still builds its SQL by concatenation. It is fixed at the closing of the slice, in group 5, with the lists of columns of the schema tests. Settled in group 5 (R91, "Literal SQL").

# Slice 11d requirements traceability, group 5

Date: 2026-12-30
Slice: 11d (admin writes of the home content), group 5 (closing: literal SQL in
the tests, full build, requests sent to the packaged jar, documentation)

## Rule

The rule of group 1 applies. Group 5 adds one requirement, R91, and four
mutations, MW260 to MW263. No production code changed. Each mutation was
written down, with its exact form and the red expected, before it was played.
The decisions of the slice are recorded in
`docs/decisions/0021-admin-home-writes.md`.

Short names used below: HT is `home.HomeTablesTest`, PIS is
`HomeProfileIdentitySchemaTest`. A number in brackets is the index of a case of
a parameterized test, a number after a colon a line of the test file.

## Counts

One test class added, `home.HomeTablesTest`: 1 `@Test` method, 1 executed case.

Whole backend suite, by `./mvnw clean verify`: `Tests run: 1852, Failures: 0,
Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`; 178 surefire reports. The
group 5 delta is 1 case and 1 report over the group 4 total of 1851 cases and
177 reports.

## Requirement and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R91 | `testsupport.HomeTables.clear` empties each of the four tables of the home content; the counts before, one row in each table, are in the same assertion | `HT#clearEmptiesTheFourTables` :49 | MW260, MW261, MW262, MW263 | Proven |

| # | Mutation | Class run | Observed red | Verdict |
| --- | --- | --- | --- | --- |
| MW260 | Test support mutation: the `DELETE` of `home_profile` replaced by an empty line | HT | HT :49, `after [1, 0, 0, 0]` | As announced, 1 failure |
| MW261 | The same for `home_bubble` | HT | HT :49, `after [0, 1, 0, 0]` | As announced, 1 failure |
| MW262 | The same for `home_step` | HT | HT :49, `after [0, 0, 1, 0]` | As announced, 1 failure |
| MW263 | The same for `home_hobby` | HT | HT :49, `after [0, 0, 0, 1]` | As announced, 1 failure |

## Literal SQL

- `HomeTables.clear`, and the row counts of `HomeReadServiceAbsenceTest` and `SeedStartup`, name each table in a literal statement.
- The `insert` helpers of the five schema tests (`HomeProfileSchemaTest`, `HomeProfileIdentitySchemaTest`, `HomeBubbleSchemaTest`, `HomeStepSchemaTest`, `HomeHobbySchemaTest`) use a literal statement with named parameters.
- **Guard on the columns.** With named parameters, a value whose name is in no parameter would be ignored in silence. Each helper therefore refuses a row that holds a name outside `COLUMNS`, the set of the columns of its table. No mutation targets this guard.
- No assertion of these eight files changed.

The schema tests were proven again after the change, by mutations of
`schema.sql` that had already been played, with the same tests and the same
cases red as before:

| # | Mutation | Observed red |
| --- | --- | --- |
| MW71 | `full_name` without `NOT NULL` | 1 failure in PIS |
| MW72 | `github_url` with `NOT NULL` | 1 failure in PIS, 3 errors in the classes of group 2 |
| MW73 | `full_name` of 80 | 2 failures in PIS |
| MW74 | `github_url` of 255 | 2 failures in PIS |
| MW95 | `github_url` refuses the valid row | 2 failures in PIS |
| MH119 | `home_profile.location` of 80 | 2 failures in `HomeProfileSchemaTest` |
| MH162 | `home_bubble.label` of 40 | 2 failures in `HomeBubbleSchemaTest` |
| MH267 | `home_step.place` of 120 | 2 failures in `HomeStepSchemaTest` |
| MH331 | `home_hobby.description` of 1000 | 2 failures in `HomeHobbySchemaTest` |

The five MW replays replace the first runs in the crossing. The four MH
mutations belong to slice 11b and are not in it.

## Crossing

Crossing of every assertion added by the slice (groups 1 to 5) with the reds of
the 266 runs: 236 assertions, 227 seen red by an assertion failure, 0 seen red
by an error only, 9 never red, 0 red outside an assertion. 73 reds fell in
tests that the slice did not change, and 11 errors are not counted. The 9
assertions never red, the 73 reds and the 11 errors are those of group 4.

## Requests to the packaged jar

`OBSERVE` on 2026-12-23. The jar of the full build was started on a new
database, with dummy values, and requested with curl 8.18.0 over plain HTTP on
`localhost`. Curl kept and sent back the two `Secure` cookies.

After `Started PortfolioBackendApplication`, `GET /api/home` answered 503 once,
then 200 less than 0.4 s later: the initial content is saved after that line.

The paths of requests 4 to 18, except 8, are under `/api/admin/home`.

| # | Request | Answer |
| --- | --- | --- |
| 1 | `GET /api/auth/csrf` | 204, CSRF cookie |
| 2 | `POST /api/auth/login` | 204, session cookie, CSRF cookie cleared |
| 3 | `GET /api/auth/csrf` | 204, new CSRF cookie |
| 4 | `GET` | 200, with the ids |
| 5 | `PUT /profile`, 12 values | 204, empty |
| 6 | `POST /bubbles`, a new label in `TOOL` | 201, `id` and `label` |
| 7 | The same `POST` | 409 `duplicate_bubble` |
| 8 | `GET /api/home`, without a cookie | 200, new profile, new bubble last in `TOOL`, no id |
| 9 | `PUT /profile`, LinkedIn link with an empty port | 204, empty |
| 10 | `GET` | 200, the link as it was sent, `:` included |
| 11 | `POST /bubbles`, both cookies, without the CSRF header | 403 |
| 12 | `POST /bubbles`, without any cookie | 403, same body: the CSRF check comes first |
| 13 | `POST /bubbles`, valid CSRF token, without a session | 401 `unauthorized` |
| 14 | `PUT /bubbles/{id}`, a new label | 204, empty |
| 15 | `PUT /bubbles/groups/TOOL/order`, reversed | 204, empty |
| 16 | `GET` | 200, reversed order, new label |
| 17 | `DELETE /bubbles/{id}` | 204, empty |
| 18 | `PUT /profile`, GitHub link with two segments | 400 `invalid_content`, `profile.githubUrl`, `github_path`, without the value |
| 19 | `GET /api/home` | 200, without the deleted bubble nor those of 11 to 13, order of 15 without it, profile of 9 |

No line of the output was at WARN or ERROR, and none held the password, its
hash, the JWT secret, the GitHub token, the session or CSRF tokens, the labels
or the values of the profile that were sent.

### The 403 and the 401

The body of the 403 of requests 11 and 12, with an example timestamp:

```json
{"timestamp":"2026-01-01T00:00:00.000Z","status":403,"error":"Forbidden","path":"/api/admin/home/bubbles"}
```

It holds neither message, nor stack, nor a value that was sent. The body of the
401 of request 13 is `{"error":"unauthorized"}`. The three answers carry the
CSP, `Referrer-Policy: no-referrer`, `X-Content-Type-Options: nosniff`,
`X-Frame-Options: DENY` and `Cache-Control: no-cache, no-store, max-age=0,
must-revalidate`.

## Limits

- The CSRF cookie is cleared by the answer to every authenticated request (ADR 0021). Curl read the token of request 3 from a file that it did not write again, so the sequence of a browser was not run.
- The query, the fragment, the sub-path and `%2F` in a LinkedIn link stay deduced from the code. Only the trailing slash is tested, and the empty port observed.
