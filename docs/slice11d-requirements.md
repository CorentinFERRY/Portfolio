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
