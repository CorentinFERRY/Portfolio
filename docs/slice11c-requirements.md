# Slice 11c requirements traceability

Date: 2026-12-18
Slice: 11c (public read of the home page content), group 1 (the read service
and its response, R1 to R8 below) and group 2 (the public route
`GET /api/home`, R9 to R18 below)

## Rule

Every row names at least one executable test, as `Classe#methode`. Test
method counts come from grep of the `@Test`, `@ParameterizedTest` and
`@RepeatedTest` annotations. Executed case counts come from the `<testcase>`
elements of the Maven surefire reports, per class. No commit hash is recorded
here, and no tracked document refers to an untracked file. The Mutation
column lists only mutations that were observed red. Mutations of slice 11c
are numbered MO1 onwards, without a gap over the whole slice.

Each mutation was made on a clean tree with `target/surefire-reports`
emptied (`./mvnw -o clean test -DtrimStackTrace=false -Dtest=...`), only the
named test classes were run, the cause was read in the report, then the file
was restored with `git restore --worktree` and `git diff` was empty again.
MO1 to MO18 ran `HomeReadServiceTest`; MO5 ran only
`HomeReadServiceTest#showsEveryBubbleGroupExactlyOnce`; MO19 to MO25 ran the
three classes of the group; MO26 ran `HomeReadServiceTransactionTest`. MO24
and MO25 change a test file; the hashes of the four test files of the group
were the same after each restore.

Each red was attributed to an assertion by the last stack frame under
`src/test`, which is the test method at the line that calls the assertion. A
case outside that rule was reported, never guessed. A Mockito verification
(`verify...`) counts as an assertion, and its `NoInteractionsWanted` failure
as a red. The final crossing, over 26 runs, gives 19 assertions added by the
group: 19 seen red, 0 seen red by error only, 0 never red, 0 outside the
rule, 0 other error.

The leak witnesses of slice 11b were searched in the report and the log of
every run, as in slice 11b: none was found.

## Group 1

The service reads the profile first, then the bubbles, the steps and the main
hobbies, in one read-only transaction. Without a profile it raises
`HomeUnavailableException` and reads nothing else. The bubble groups come in
the display order of the page (`QUALITY`, `OTHER_HOBBY`, `LANGUAGE`,
`FRAMEWORK`, `TOOL`), which is neither the order of the enum nor the
alphabetical order of the repository.

### Counts

Backend, the 3 test classes added by group 1:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `HomeReadServiceTest` | 9 | 0 | 0 | 9 |
| `HomeReadServiceAbsenceTest` | 3 | 0 | 0 | 3 |
| `HomeReadServiceTransactionTest` | 1 | 0 | 0 | 1 |
| Group 1 total | 13 | 0 | 0 | 13 |

Whole backend suite (`./mvnw -o clean test -DtrimStackTrace=false`): `Tests
run: 1403, Failures: 0, Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`;
135 surefire reports holding 1403 `<testcase>` elements, none with a
`<failure>`, an `<error>` or a `<skipped>`.
The group 1 delta is 13 cases over the slice 11b total of 1390 cases. No
test of slice 11b was changed.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R1 | Each field of the profile reaches its own place in the response | `HomeReadServiceTest#givesEveryProfileFieldItsOwnPlace` | MO9 (title and location swapped); MO10 (note and work rhythm swapped); MO11 (LinkedIn and CV link swapped); MO12 (email filled with the location) | Proven |
| R2 | An absent optional value stays `null`, in the profile and in a step | `HomeReadServiceTest#keepsAbsentProfileOptionalsAsNull`, `#keepsAbsentStepOptionalsAsNull` | MO18 (absent LinkedIn given as an empty text); MO9, MO12; MO15 (years swapped) | Proven, with the limit R2 |
| R3 | The steps come in display order, with their type and their dates flat, an ongoing step without an end | `HomeReadServiceTest#givesTheStepsInDisplayOrderWithEveryField`, `#givesAnOngoingStepWithoutAnEnd` | MO7 (steps read unsorted); MO13 (place and detail swapped); MO14 (months swapped); MO15; MO16 (type always `EDUCATION`) | Proven, with the limit R3 |
| R4 | The main hobbies come in display order | `HomeReadServiceTest#givesTheMainHobbiesInDisplayOrder` | MO8 (hobbies read unsorted); MO17 (title and description swapped) | Proven, with the limit R3 |
| R5 | The bubble groups come in display order with their labels in order; a group without a bubble is kept with no label | `HomeReadServiceTest#givesTheBubbleGroupsInDisplayOrder`, `#keepsAnEmptyGroupWithNoLabel` | MO1 (order of the enum); MO2 (alphabetical order); MO3 (empty group left out); MO4 (`TOOL` left out); MO6 (bubbles read unsorted) | Proven, with the limit R3 |
| R6 | Every bubble group is shown exactly once | `HomeReadServiceTest#showsEveryBubbleGroupExactlyOnce` | MO5 (constant added to the enum, artificial); MO3, MO4 | Proven |
| R7 | Without a profile, the read raises `HomeUnavailableException` with its fixed message and reads no other table, even when the other tables hold rows | `HomeReadServiceAbsenceTest#refusesEmptyTables`, `#refusesRowsWithoutAProfileWithoutReadingThem`, `#readsNoOtherTableWithoutAProfile` | MO19 (check of the profile removed: `NullPointerException`); MO20 (bubbles read before the check); MO23 (message changed); MO24, MO25 (one row of each precondition removed, test mutations) | Proven |
| R8 | The four reads run in one active, read-only transaction named `io.github.corentinferry.home.HomeReadService.read` | `HomeReadServiceTransactionTest#readsEverythingInTheReadOnlyTransactionOfTheService` | MO21 (`@Transactional` removed: `[false, false, null]` for the four reads); MO22 (`readOnly = false`: `[true, false, name]`); MO26 (present profile refused: the read fails) | Proven |

### Mutations

"Extra red" means a red the plan did not target, announced before the run.

| # | Mutation | Verdict |
| --- | --- | --- |
| MO1 | groups in the order of the enum | red, as announced: `HomeReadServiceTest` lines 159 and 174 (extra red) |
| MO2 | groups in alphabetical order | red, as announced: lines 159 and 174 (extra red) |
| MO3 | group without a bubble left out | red, as announced: lines 174 and 194 (extra red) |
| MO4 | `TOOL` removed from the display order | red, as announced: lines 159, 174 and 194 |
| MO5 | constant `MUSIC` added to `BubbleGroup` (artificial) | red, as announced: line 194 |
| MO6 to MO8 | bubbles, steps, then hobbies read with `findAll()` | red, as announced: lines 159, 114, then 140 |
| MO9 | title and location swapped | red, as announced: lines 68 and 84 (extra red) |
| MO10 | availability note and work rhythm swapped | red, as announced: line 68 |
| MO11 | LinkedIn and CV link swapped | red, as announced: line 68 |
| MO12 | email filled with the location | red, as announced: lines 68 and 84 (extra red) |
| MO13 | place and detail of a step swapped | red, as announced: lines 114 and 128 (extra red) |
| MO14 | start and end months swapped | red, as announced: lines 114 and 128 (extra red) |
| MO15 | start and end years swapped | red, as announced: lines 114, 128 and 99 (extra reds) |
| MO16 | type of a step always `EDUCATION` | red, as announced: line 114 |
| MO17 | title and description of a hobby swapped | red, as announced: line 140 |
| MO18 | absent LinkedIn given as an empty text | red, as announced: line 84 |
| MO19 | check of the profile removed (`orElse(null)`) | red, as announced: `HomeReadServiceAbsenceTest` lines 61, 74 and 87 |
| MO20 | bubbles read before the check of the profile | red, as announced: `HomeReadServiceAbsenceTest` line 89 (`NoInteractionsWanted`) |
| MO21 | `@Transactional` removed | red, as announced: `HomeReadServiceTransactionTest` line 91; `HomeReadServiceTest` stayed green |
| MO22 | `readOnly = false` | red, as announced: `HomeReadServiceTransactionTest` line 91 |
| MO23 | message of `HomeUnavailableException` changed | red, as announced: `HomeReadServiceAbsenceTest` lines 63 and 76 |
| MO24 | row of the bubble removed from the setup of `refusesRowsWithoutAProfileWithoutReadingThem`, with a blank line (test mutation) | red, as announced: line 71, `[0, 0, 1, 1]` |
| MO25 | the same in `readsNoOtherTableWithoutAProfile` (test mutation) | red, as announced: line 84, `[0, 0, 1, 1]` |
| MO26 | present profile refused (`filter(found -> false)`) | red, as announced: `HomeReadServiceTransactionTest` line 87, `the read failed` |

MO23 to MO26 were added after the crossing of MO1 to MO22, so that every
assertion of the group is seen red: the exact message (lines 63 and 76), the
two preconditions (lines 71 and 84) and the failure of the read in the
transaction test (line 87).

### Limits

- `LIMITE` R2: only LinkedIn has a mutation of its absent case (MO18). The
  availability note, the CV link, the work rhythm, the place and the detail
  are copied as they are, the same way, but were not mutated one by one; MO9,
  MO12 and MO15 turned the two tests red through other fields.
- `LIMITE` R3: MO6 to MO8 read without `ORDER BY`. H2 gives the rows in the
  order of the primary key, as seen for MH280 (steps) and MH339 (hobbies) in
  slice 11b, and the tests save the rows with positions against the order of
  the ids, so the unsorted read is seen. To be played again on PostgreSQL in
  slice 13.

## Group 2

`GET /api/home` is public. `HomeController` returns the response of the read
service as `application/json`; `HomeUnavailableAdvice` turns
`HomeUnavailableException` into a 503 with the body
`{"error":"profile_unavailable"}`, no `Retry-After` and nothing logged.
`SecurityConfig` gains one rule, `permitAll` for `GET /api/home`; every other
method and path stays refused, and the route keeps the CORS policy and the
security headers of `/api/**`.

### Counts

Backend, the 4 test classes added by group 2:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `HomeEndpointTest` | 6 | 1 | 0 | 21 |
| `HomeSecurityConfigTest` | 5 | 2 | 0 | 13 |
| `HomeCorsConfigTest` | 5 | 0 | 0 | 5 |
| `HomeEndpointLeakTest` | 2 | 0 | 0 | 2 |
| Group 2 total | 18 | 3 | 0 | 41 |

Whole backend suite (`./mvnw test`): `Tests run: 1444, Failures: 0, Errors:
0, Skipped: 0` followed by `BUILD SUCCESS`; 139 surefire reports holding 1444
`<testcase>` elements, none with a `<failure>`, an `<error>` or a
`<skipped>`. The group 2 delta is 41 cases over the group 1 total of 1403
cases. No earlier test was changed.

Before the implementation the 41 cases ran against the configuration of
group 1: 28 red, all `403`, and 13 green (the refusals of R14, the `403` of
R16 and the CORS refusals of R15). The hashes of the four test files were the
same before and after the implementation, and after the whole mutation run.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R9 | `GET /api/home` answers 200, `Content-Type` exactly `application/json`, with the whole content (strict comparison) | `HomeEndpointTest#servesTheWholeContent` | MO27 (rule removed: 403); MO36 (path `/api/profile`: 404); MO37 (`produces` with a charset); MO43 (`position` added to a step); MO44 (status as a number); MO45 (label keys instead of labels) | Proven |
| R10 | An absent optional value is written as `null`; an ongoing step has no end | `HomeEndpointTest#keepsEveryAbsentOptionalAsNull`, `#givesAnOngoingStepWithoutAnEnd` | MO42 (`@JsonInclude(NON_NULL)` on the profile); MO43; MO44 | Proven |
| R11 | Every code is written by its name | `HomeEndpointTest#writesEveryCodeByName` (15 cases) | MO44 (the 5 statuses written `0` to `4`); MO27, MO36 (all 15 cases, by their status) | Proven, with the limit R11 |
| R12 | The text is written as it is, never escaped | `HomeEndpointTest#keepsTheTextAsItIs` | MO46 (presentation escaped as HTML) | Proven |
| R13 | Without a profile, 503 exactly, `application/json`, body `{"error":"profile_unavailable"}`, no `Retry-After`, with empty tables or with rows but no profile | `HomeEndpointTest#answersUnavailableOnEmptyTables`, `#answersUnavailableWhenOnlyTheProfileIsMissing` | MO39 (500); MO40 (code `home_unavailable`); MO41 (`Retry-After: 1`); MO56 (`application/problem+json`); MO47 (label in the body, artificial) | Proven |
| R14 | Every other method (POST, PUT, DELETE, PATCH, HEAD, OPTIONS) and every other path under `/api/home` is refused with 403 | `HomeSecurityConfigTest#refusesEveryOtherMethod` (6 cases), `#refusesAnyOtherPath` (2 cases) | MO28 (rule without a method); MO29 (HEAD allowed); MO30 (OPTIONS allowed); MO49 (`/api/home/**`) | Proven |
| R15 | CORS as for `/api/projects`: a listed origin is echoed, without credentials, for GET only; an unlisted origin and a preflight for POST are refused | `HomeCorsConfigTest` (5 tests) | MO31 (empty CORS configuration); MO32 (POST allowed); MO33 (origin pattern `*`); MO54 (credentials allowed); MO55 (origins `*`); MO57 to MO59 (test mutations) | Proven, with the limit R15 |
| R16 | The security headers of slice 8 (CSP, `Referrer-Policy`, `X-Content-Type-Options`, `X-Frame-Options`) are on the 200, the 503 and the 403 | `HomeSecurityConfigTest#okResponseCarriesSecurityHeaders`, `#unavailableResponseCarriesSecurityHeaders`, `#forbiddenResponseCarriesSecurityHeaders` | MO35 (`X-Frame-Options` disabled); MO51 (CSP without `form-action`); MO52 (`same-origin`); MO53 (`nosniff` disabled) | Proven |
| R17 | The 200 and the 503 carry exactly `Cache-Control: no-cache, no-store, max-age=0, must-revalidate` | `HomeSecurityConfigTest#okResponseIsNeverCached`, `#unavailableResponseIsNeverCached` | MO34 (cache control disabled) | Proven |
| R18 | With the production configuration, the content never reaches the output, and the 503 body holds none of it | `HomeEndpointLeakTest#servedContentIsNeverLogged`, `#unavailableAnswerHoldsNoContent` | MO38 (response logged at INFO); MO50 (label logged at WARN, artificial); MO47 (label in the 503 body, artificial); MO48 (check of the profile inverted, artificial) | Proven |

### Mutations

All mutations ran the four classes of the group, except MO48, which ran
`HomeEndpointLeakTest` only. MO57 to MO59 change a test file; the hashes of
the four test files were the same after each restore. MO43, MO47 and MO50
touch several files; each touched file was restored, then `git diff` was
empty.

| # | Mutation | Verdict |
| --- | --- | --- |
| MO27 | rule `GET /api/home` removed | red, as announced: 28 cases, all `403`: `HomeEndpointTest` lines 103, 150, 189, 228 (15 cases), 240, 248, 263; `HomeSecurityConfigTest` lines 100, 111, 137, 145; `HomeCorsConfigTest` line 67; `HomeEndpointLeakTest` lines 93 and 105 |
| MO28 | rule without a method | red, as announced: `HomeSecurityConfigTest` line 81 (6 cases) and line 124 |
| MO29 | HEAD allowed | red, as announced: line 81, HEAD case, `200` |
| MO30 | OPTIONS allowed | red, as announced: line 81, OPTIONS case, `200` |
| MO31 | `/api/home` given an empty CORS configuration | red, as announced: `HomeCorsConfigTest` lines 67 and 78, `403` |
| MO32 | POST added to the allowed CORS methods | red, as announced: lines 80 (`GET,POST`) and 100 (`200`) |
| MO33 | allowed origin pattern `*` | red, as announced: lines 89 and 110, `200` |
| MO34 | cache control headers disabled | red, as announced: `HomeSecurityConfigTest` lines 138 and 146 |
| MO35 | `X-Frame-Options` disabled | red, as announced: lines 104, 115 and 128 |
| MO36 | path of the route `/api/profile` | red, as announced: the 28 cases of MO27, all `404` |
| MO37 | `produces = "application/json;charset=UTF-8"` | red, as announced: `HomeEndpointTest` line 104; the 503 kept `application/json` (lines 249 and 264 green) |
| MO38 | response logged at INFO by the controller | red, as announced: `HomeEndpointLeakTest` line 97 |
| MO39 | 503 replaced by 500 | red, as announced: `HomeEndpointTest` lines 248 and 263; `HomeSecurityConfigTest` lines 111 and 145; `HomeEndpointLeakTest` line 105 |
| MO40 | code `home_unavailable` | red, as announced: `HomeEndpointTest` lines 250 and 265 |
| MO41 | `Retry-After: 1` added to the 503 | red, as announced: lines 251 and 266 |
| MO42 | `@JsonInclude(NON_NULL)` on the profile | red, as announced: line 151 |
| MO43 | component `position` added to a step | red, as announced: lines 105, 151 and 190 |
| MO44 | `@JsonFormat(shape = NUMBER)` on the status | red, as announced: lines 105, 151, 190, and 229 (the 5 status cases) |
| MO45 | bubble labels taken from `labelKey()` | red, as announced: line 105 |
| MO46 | presentation escaped with `HtmlUtils.htmlEscape` | red, as announced: line 241 |
| MO47 | first bubble label added to the code of the 503 (artificial) | red, as announced: `HomeEndpointTest` line 265; `HomeEndpointLeakTest` line 105 |
| MO48 | check of the profile inverted (artificial) | red, as announced: `HomeEndpointLeakTest` lines 93 (`503`) and 105 (`500`) |
| MO49 | rule on `/api/home/**` | red, as announced: `HomeSecurityConfigTest` line 91 (2 cases) |
| MO50 | first bubble label in the message of the exception, logged at WARN by the advice (artificial) | red, as announced: `HomeEndpointLeakTest` line 109 |
| MO51 | `form-action` removed from the CSP | red, as announced: `HomeSecurityConfigTest` lines 101, 112 and 125 |
| MO52 | `Referrer-Policy: same-origin` | red, as announced: lines 102, 113 and 126 |
| MO53 | `X-Content-Type-Options` disabled | red, as announced: lines 103, 114 and 127 |
| MO54 | credentials allowed | red, as announced: `HomeCorsConfigTest` lines 69 and 81 |
| MO55 | allowed origins `*` | red, as announced: lines 68, 79, 89 and 110 |
| MO56 | 503 as `application/problem+json` | red, as announced: `HomeEndpointTest` lines 249 and 264; the status stayed green |
| MO57 | expected `Vary` value changed (test mutation) | red, as announced: `HomeCorsConfigTest` line 70 |
| MO58 | expected body of the CORS refusal changed (test mutation) | red, as announced: lines 91, 101 and 111 |
| MO59 | `doesNotExist` of `Access-Control-Allow-Origin` turned into `exists` (test mutation) | red, as announced: lines 92, 102 and 112 |

Statuses read during the run:

- MO28: POST, PUT, DELETE and PATCH answered `405`, HEAD and OPTIONS `200`;
  line 124 (POST) answered `405`.
- MO36: `404` everywhere, through MockMvc and through the real HTTP call of
  `HomeEndpointLeakTest`, whose bodies held no part of the witness.
- MO49: `/api/home/` and `/api/home/extra` both answered `404`.
- MO48: line 105 answered `500`, after a `NullPointerException` whose trace
  names the variable, not a value.

The planned range was MO27 to MO48. MO49 to MO59 were added before the run
so that every assertion of the group is seen red (lesson 12 of slice 11b):
the other paths (MO49), the logged message of the 503 (MO50), the CSP, the
`Referrer-Policy`, `nosniff`, the credentials and the origins (MO51 to MO55),
the media type of the 503 (MO56), and the three CORS refusal lines (MO57 to
MO59).

MO43 keeps a constructor with the eight former arguments, which delegates
with a position of 0. Without it, `HomeReadServiceTest`, which builds steps
with eight arguments, would no longer compile, and Maven compiles the whole
test tree even when one class is named, so no report would be produced.

The crossing counts each MockMvc `andExpect...` call as an assertion, from
this group on. The final crossing, over 59 runs, gives 80 assertions for
groups 1 and 2 (19 and 61): 80 seen red, 0 seen red by error only, 0 never
red, 0 outside the rule, 0 other error.

The witness of `HomeEndpointLeakTest` (fixed, with a marker and a fragment)
was searched in the report and the log of every run. It was found only under
MO38 (one report, `HomeEndpointLeakTest`, and the log) and MO50 (the same),
where it is the expected red; under MO47 and every other mutation it was
absent. The failure messages of lines 97 and 109 hold no part of it. The
leak witnesses of slice 11b were absent from every run.

### Limits

- `LIMITE` R11: MO44 changes the statuses only. The 10 other cases
  (availabilities, bubble groups, step types) were seen red only through
  their status under MO27 and MO36, not through their value; they are
  written by the same Jackson default.
- `LIMITE` R15: MO57 to MO59 are test mutations. They prove that the `Vary`
  line, the line of the refusal body and the line of the absent
  `Access-Control-Allow-Origin` are evaluated, not that a production defect
  would be seen: that behaviour belongs to the CORS filter of Spring
  Security, which the configuration cannot simply change.
- `LIMITE` R18: MO47, MO48 and MO50 are artificial. The code has no path
  that puts a label in the 503 body or in a log, and no reason to invert the
  check of the profile; they show that the two leak tests would see such a
  defect.
- `HomeEndpointLeakTest` compares a neutral text with `assertEquals`
  (`"200, witness in the body: true"`) rather than a MockMvc matcher, which
  would copy the body, and so the witness, into the report. Under MO38 and
  MO50 the failure messages held no part of the witness.
