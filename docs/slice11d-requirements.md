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

- `testsupport.HomeTables.clear` builds `"DELETE FROM " + table` since slice 11b, against the rule of section 9 of `AGENTS.md` (no SQL built by concatenation, even with a constant). It is fixed at the closing of slice 11d, in a separate `test(home)` commit, with the changed fingerprints announced.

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

- The `insert` helpers of `HomeProfileSchemaTest` and `HomeProfileIdentitySchemaTest` build the list of columns by concatenation (`String.join` of the keys of the test), the values being bound with `?`. It is fixed with `HomeTables.clear`, at the closing of slice 11d.

## Open point for ADR 0021

The LinkedIn rule accepts a query, a fragment, a sub-path, a trailing slash
and `%2F`, and, deduced from the bytecode without being run, an empty port
(`https://linkedin.com:/in/x`). The GitHub rule refuses all of them. Whether
the LinkedIn rule is tightened is decided in ADR 0021.
