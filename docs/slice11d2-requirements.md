# Slice 11d2 requirements traceability, group 1

Date: 2026-12-30
Slice: 11d2 (admin writes of the steps and of the main hobbies), group 1 (admin
creation, update, deletion and ordering of the steps)

## Rule

Every row names at least one executable test, as `Class#method`. Test method
counts come from grep of the `@Test` and `@ParameterizedTest` annotations.
Executed case counts come from the `<testcase>` elements of the Maven surefire
reports. No tracked document refers to an untracked file. No commit hash is
recorded here. The Mutation column lists only mutations that were observed red.

Requirements are numbered R1 to R28 and mutations MX1 to MX83, MX88 and MX89;
MX84 to MX87 were never used. Group 1 has nine code and test commits: the
ordering code shared with the bubbles (C1), the entity (C2), the limit of the
timeline (C3), the creation (C4), the update (C5), the deletion (C6), the
ordering (C7), the strict JSON and leak tests (C8), the security tests (C9).
Each mutation was written down, with the classes run and the reds expected,
before it was played. Each one was made on a clean tree, run on the named test
classes only, then restored with `git restore --worktree`, and `git diff` was
empty again. 85 mutations, 85 runs. ADR 0021 will be completed at the end of
the slice.

Short names used below: SU is `HomeStepUpdateTest`, ST is `HomeStepsTest`, RL is
`HomeSeedReaderStepLimitTest`, SL is `HomeSeederStepLimitTest`, PC is
`AdminStepCreateEndpointTest`, PU is `AdminStepUpdateEndpointTest`, PD is
`AdminStepDeleteEndpointTest`, PF is `AdminStepDeleteFailureTest`, PO is
`AdminStepOrderEndpointTest`, PJ is `AdminStepStrictJsonTest`, PK is
`AdminStepLeakTest`, PX is `AdminStepDatabaseErrorLeakTest`, PS is
`AdminStepSecurityTest`. Older classes: BC is `AdminBubbleCreateEndpointTest`,
BD is `AdminBubbleDeleteEndpointTest`, BF is `AdminBubbleDeleteFailureTest`, BO
is `AdminBubbleOrderEndpointTest`, AS is `AdminHomeSecurityTest`, AG is
`AdminHomeRoutesGuardTest`. A number in brackets is the index of a case of a
parameterized test, a number after a colon a line of the test file.

The routes, all under `/api/admin/home`:

| Route | Body | Accepted |
| --- | --- | --- |
| `POST /steps` | `type`, `title`, `place`, `detail`, `startYear`, `startMonth`, `endYear`, `endMonth` | 201 with the id and the normalized values |
| `PUT /steps/{id}` | the same 8 values | 204 |
| `DELETE /steps/{id}` | none | 204 |
| `PUT /order/steps` | `ids`, all the ids of the timeline | 204 |

## Counts

Backend, the 13 test classes added by group 1:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- |
| `home.HomeStepUpdateTest` | 5 | 1 | 7 |
| `home.HomeStepsTest` | 0 | 1 | 3 |
| `home.HomeSeedReaderStepLimitTest` | 2 | 1 | 4 |
| `home.HomeSeederStepLimitTest` | 2 | 0 | 2 |
| `controller.AdminStepCreateEndpointTest` | 9 | 4 | 31 |
| `controller.AdminStepUpdateEndpointTest` | 8 | 5 | 29 |
| `controller.AdminStepDeleteEndpointTest` | 4 | 4 | 19 |
| `controller.AdminStepDeleteFailureTest` | 2 | 0 | 2 |
| `controller.AdminStepOrderEndpointTest` | 2 | 6 | 26 |
| `controller.AdminStepStrictJsonTest` | 0 | 1 | 11 |
| `controller.AdminStepLeakTest` | 2 | 3 | 22 |
| `controller.AdminStepDatabaseErrorLeakTest` | 1 | 2 | 5 |
| `controller.AdminStepSecurityTest` | 1 | 4 | 28 |
| Group 1 total | 38 | 32 | 189 |

Each of the 70 methods holds one assertion.

Test support: `home.SeedSteps` was added, and `testsupport.AdminHomeRoutes`
declares the three new paths. `AdminBubbleLeakTest` is the only existing test
class changed: it names the renamed request record, `AdminOrderRequest`, and no
assertion changed.

Whole backend suite (`./mvnw test`): `Tests run: 2041, Failures: 0, Errors: 0,
Skipped: 0` followed by `BUILD SUCCESS`; 191 surefire reports. The group 1 delta
is 189 cases and 13 reports over the 1852 cases and 178 reports of the end of
slice 11d. Of the 189 cases, 182 were seen red by an assertion failure; the
other seven are in "Limits".

## Requirements and observed mutations

The mutation column holds every mutation that turned an assertion of the row
red, except for R24, which holds only the four that touch another table.

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R1 | Sharing the ordering code changes neither the answers nor the rows of the bubbles | The existing classes, unchanged: `BC#appendsAfterAGap` :130, `BC#respectsTheLimit` :193, `BD#deletesAndRenumbers` :127, `BD#renumbersAGroupWithGaps` :142, `BD#bothReadsShowTheChange` :181, `BO#ordersTheGroup` :127, `BO#keepsTheSameOrder` :134, `BO#refusesStaleList` :147, `BO#bothReadsShowTheChange` :195 | MX1, MX2, MX3, MX4, MX5, MX6, MX62 | Proven |
| R2 | Updating a step is all or nothing: every value is replaced, normalized, an absent optional one is cleared, the id and the position are kept; a refused value changes nothing | `SU#replacesEveryValue` :31, `SU#clearsAbsentOptionals` :40, `SU#refusedValueChangesNothing` :54 (2 cases) | MX7, MX8, MX9, MX10 | Proven |
| R3 | Moving a step checks the position only: a refused position changes nothing, and a stored step that breaks another rule still moves | `SU#movesToThePosition` :63, `SU#refusedPositionChangesNothing` :71, `SU#movesAStepThatBreaksAnotherRule` :85 | MX11, MX12, MX13 | Proven |
| R4 | One rule tells whether the timeline is full: 19 and 20 steps fit, 21 do not | `ST#fitsInTheTimeline` :18 (3 cases) | MX14, MX15, MX19 | Proven |
| R5 | The initial content follows this limit, checked before the steps themselves | `RL#acceptsTwenty` :22, `RL#refusesTwentyOne` :27, `RL#limitComesBeforeTheElements` :37 (2 cases) | MX14, MX15, MX16, MX17 | Proven |
| R6 | An initial content with 21 steps stops the startup and saves nothing; no refused title is in the exception nor in the output | `SL#refusesToStart` :49, `SL#refusalLeaksNothing` :64 | MX14, MX16, MX18 | Proven |
| R7 | A valid POST answers 201 with the id and every value, and stores the step after the last position, gaps included, or at 0 in an empty table | `PC#createsAtTheEnd` :124, `PC#appendsAfterAGap` :135, `PC#createsTheFirst` :145 | MX20, MX28, MX29, MX30 | Proven |
| R8 | On the POST, the texts are stored and answered normalized, and an absent optional value is `null` | `PC#storesNormalizedTexts` :155, `PC#keepsAbsentOptionals` :166 | MX21, MX28, MX29, MX30 | Proven |
| R9 | On the POST, a broken rule gives 400 `invalid_content` with the field and the rule, never the value; nothing is stored | `PC#refusesBrokenRule` :175 (14 cases) | MX30, MX32, MX33 | Proven |
| R10 | On the POST, a step that ends before it starts gives 400 `invalid_content`, `end_before_start`, on `step.endYear`, or on `step.endMonth` when the years are equal; nothing is stored | `PC#refusesEndBeforeStart` :189 (2 cases) | MX22, MX33 | Proven |
| R11 | Two identical steps are accepted | `PC#acceptsTheSameStepTwice` :198 | MX28, MX29, MX30, MX35 | Proven |
| R12 | The twentieth step is accepted; with 20 or 21 already there, the POST gives 409 `limit_reached` and stores nothing | `PC#respectsTheLimit` :213 (3 cases) | MX23, MX26, MX28, MX29, MX30, MX33 | Proven |
| R13 | Order of the refusals of the POST: unreadable body, absent profile, content, limit | `PC#brokenRuleInAFullTable` :223, `PC#answersUnavailableFirst` :234 (3 cases), `PC#refusesUnreadableBodyFirst` :243 | MX24, MX25, MX27, MX31, MX33 | Proven |
| R14 | A valid PUT answers 204 without a body and replaces every value, normalized; an absent optional one is cleared, the id and the place are kept; neither the limit nor a duplicate rule applies | `PU#replacesEveryValue` :131, `PU#clearsAbsentOptionals` :140, `PU#storesNormalizedTexts` :151, `PU#updatesInAFullTable` :168, `PU#acceptsTheValuesOfAnother` :176 | MX36, MX38, MX39, MX46, MX47 | Proven |
| R15 | On the PUT, a broken rule gives 400 `invalid_content` with the field and the rule, never the value; nothing changes | `PU#refusesBrokenRule` :185 (5 cases) | MX38 | Proven, with a limit (see Limits) |
| R16 | On the PUT, a step that ends before it starts gives the same 400 as on the POST; nothing changes | `PU#refusesEndBeforeStart` :202 (2 cases) | MX37, MX38 | Proven |
| R17 | On the PUT and the DELETE, only the exact writing of a positive long is an id, otherwise 400 `invalid_request`; an id that no step has gives 404 `step_not_found`; nothing changes | `PU#refusesInvalidId` :210 (8 cases), `PU#refusesUnknownId` :218 (3 cases), `PD#refusesInvalidId` :161 (8 cases), `PD#refusesUnknownId` :168 (2 cases) | MX40, MX41, MX43, MX48, MX54, MX55 | Proven |
| R18 | Order of the refusals of the PUT and of the DELETE: unreadable body or invalid id, absent profile, unknown id, then content for the PUT | `PU#refusesUnknownId` :218, `PU#answersUnavailableFirst` :228 (3 cases), `PU#refusesInvalidIdBeforeTheProfileCheck` :237, `PU#refusesUnreadableBodyFirst` :245, `PD#answersUnavailableFirst` :177 (2 cases), `PD#refusesInvalidIdBeforeTheProfileCheck` :185 | MX40, MX41, MX42, MX43, MX44, MX45, MX48, MX53, MX55, MX56 | Proven, with a limit (see Limits) |
| R19 | A valid DELETE answers 204 without a body and gives the other steps the positions 0 to n-1, in the same order, gaps included, education and experience mixed | `PD#deletesAndRenumbers` :129 (3 cases), `PD#deletesTheOnlyOne` :138, `PD#renumbersWithGaps` :150 | MX50, MX51, MX57, MX58 | Proven |
| R20 | The deletion and the renumbering are one transaction: a renumbering refused by the database gives 500, keeps the step and every position, and leaks no text | `PF#failedRenumberingKeepsTheStep` :119, `PF#failedRenumberingLeaksNothing` :129 | MX50, MX52, MX58, MX59 | Proven, with a limit (see Limits) |
| R21 | A valid order answers 204 without a body and gives the whole timeline the positions 0 to n-1 in the order of the ids; the order already stored is accepted and closes the gaps; an empty list is accepted for an empty table | `PO#ordersTheSteps` :122 (2 cases), `PO#keepsTheSameOrder` :132 (2 cases), `PO#acceptsAnEmptyListForAnEmptyTable` :140 | MX60, MX65 | Proven |
| R22 | An unusable list gives 400 `invalid_request`, before the absent profile (503), itself before a list that is not exactly the timeline (409 `stale_order`); no position changes | `PO#refusesStaleList` :151 (6 cases), `PO#refusesMalformedList` :158 (9 cases), `PO#refusesMalformedBeforeTheProfileCheck` :167 (3 cases), `PO#answersUnavailableBeforeStale` :176 (2 cases) | MX61, MX62, MX63, MX64, MX66, MX83 | Proven, with a limit (see Limits) |
| R23 | Right after each write, `GET /api/home` and `GET /api/admin/home` both show the change | `PC#bothReadsShowTheChange` :254, `PU#bothReadsShowTheChange` :257, `PD#bothReadsShowTheChange` :196, `PO#bothReadsShowTheChange` :188 | MX28, MX29, MX30, MX36, MX38, MX47, MX50, MX51, MX57, MX58, MX60, MX65 | Proven |
| R24 | A write of the steps touches one table: profile, bubbles and main hobbies are the same row by row | The rows of the four tables are part of every assertion of PC, PU, PD and PO; among them `PC#createsAtTheEnd` :124, `PU#replacesEveryValue` :131, `PD#deletesAndRenumbers` :129, `PO#ordersTheSteps` :122 | MX29, MX47, MX57, MX65 | Proven |
| R25 | The bodies are read strictly on the real routes: unknown field, repeated key, number for an enum or for a text, text or decimal for a number give 400 `invalid_request`; nothing changes | `PJ#refuses` :91 (11 cases), `AG#everyBodyIsStrict` :93 | MX64, MX69, MX88 | Proven |
| R26 | With the production configuration and real HTTP, what the client sent, in the path or in the body, is in neither the answer nor the output, and a refusal writes no line at WARN or ERROR, `limit_reached` and `stale_order` included; an accepted write never logs the content | `PK#refusalLeaksNothing` :145 (9 cases), `PK#refusalWritesNoLine` :160 (9 cases), `PK#acceptedWriteNeverLogsTheContent` :172 (2 cases); control `PK#warningsReachTheCapturedOutputAndTheirLevelIsRead` :133 | MX69, MX70, MX71, MX81, MX82; MX74 (control) | Proven, with a limit (see Limits) |
| R27 | A creation and an update refused by the database itself (`22001`, whose message quotes the title) answer exactly 500 `internal_error`, with one ERROR line, the fixed text with the SQLState; the title is in the exception, in neither the answer nor the output | `PX#databaseErrorLeaksNothing` :128 (2 cases), `PX#databaseErrorWritesOneErrorLine` :143 (2 cases) | MX72, MX73, MX75 | Proven |
| R28 | The four routes serve a valid request with the cookie and the token; without the cookie they give one same 401, whatever the body, the id and its existence; without the token, 403; a listed origin and its preflight, 403 without any CORS permission; the tables are unchanged after each refusal; a method that is not planned, 405; a step route without its valid request here fails | `PS#acceptsWithCookieAndCsrf` :136 (4 cases), `PS#refusesWithoutCookie` :143 (11 cases), `PS#refusesWithoutCsrf` :150 (4 cases), `PS#listedOriginIsRefused` :161 (8 cases), `PS#coversEveryStepRoute` :173; `AS#refusesWithoutCookie` :135, `AS#refusesWithoutCsrf` :151, `AS#refusesWithoutCookieAndCsrf` :167, `AS#refusesUnmappedMethods` :191; `AG#everyRouteIsOnAMarkedController` :78 | MX33, MX34, MX49, MX67, MX68, MX76, MX77, MX78, MX79, MX80, MX89 | Proven, with a limit (see Limits) |

## Mutations

MX84 to MX87 were proposed with the tests of C7 and replaced by MX83 alone before any run.
MX88 and MX89 were added to the plan, each before it was played: MX88 for two
cases of PJ that nothing turned red, MX89 for the second prefix of
`PS#coversEveryStepRoute`. "Artificial" marks a mutation that no plausible
mistake would write.

| # | Mutation | Classes run | Observed red | Verdict |
| --- | --- | --- | --- | --- |
| MX1 | `DisplayOrder.afterLast` returns the number of elements | BC | BC :130 | As announced, 1 failure |
| MX2 | `DisplayOrder` numbers from 1 | BD, BF, BO | BD :127 [1] to [3], :142, :181; BO :127 [1] to [3], :134 [1], [2], :195 | As announced, 11 failures |
| MX3 | `DisplayOrder.apply` compares the sizes only | BO | BO :147 [1], [4] (500) | As announced, 2 failures |
| MX4 | `DisplayOrder.closeRanksWithout` keeps the deleted element in the list | BD, BF | BD :127 [1], [2], :142, :181 | As announced, 4 failures |
| MX5 | The handler of `ContentLimitException` removed | BC | BC :193 [2], [3] (500) | As announced, 2 failures |
| MX6 | The handler of `StaleOrderException` removed | BO | BO :147 [1] to [7] (500) | As announced, 7 failures |
| MX7 | `HomeStep.update` assigns the type and the title before the check | SU | SU :54 [1], [2] | As announced, 2 failures |
| MX8 | `HomeStep.update` keeps the old place when it is absent | SU | SU :40 | As announced, 1 failure |
| MX9 | `HomeStep.update` sets the position to 0 | SU | SU :31, :40 | As announced, 2 failures |
| MX10 | `HomeStep.update` does not copy the end month | SU | SU :31, :40 | As announced, 2 failures |
| MX11 | `HomeStep.moveTo` checks the whole step again | SU | SU :85 (`step.endYear: end_before_start`) | As announced, 1 failure |
| MX12 | `HomeStep.moveTo` assigns without a check | SU | SU :71 | As announced, 1 failure |
| MX13 | `HomeStep.moveTo` checks and does not assign | SU | SU :63, :85 | As announced, 2 failures |
| MX14 | Limit of 21 | ST, RL, SL | ST :18 [3]; RL :27, :37 [1], [2]; SL :49, :64 | As announced, 6 failures |
| MX15 | Limit of 19 | ST, RL, SL | ST :18 [2]; RL :22 | As announced, 2 failures |
| MX16 | The limit removed from `HomeSeedReader` | ST, RL, SL | RL :27, :37 [1], [2]; SL :49, :64 | As announced, 5 failures |
| MX17 | The reader checks the limit after it has built the steps | ST, RL, SL | RL :37 [1], [2] | As announced, 2 failures |
| MX18 | The reader prints the refused steps (artificial) | ST, RL, SL | SL :64 | As announced, 1 failure; witness in the output on purpose |
| MX19 | Only exactly 20 steps fit | ST | ST :18 [1] | As announced, 1 failure |
| MX20 | Position = number of steps, not last position + 1 | PC | PC :135 | As announced, 1 failure |
| MX21 | The answer holds the texts as received | PC | PC :155 | As announced, 1 failure |
| MX22 | `HomeStep` no longer compares the end with the start | PC | PC :189 [1], [2] (201, step stored) | As announced, 2 failures |
| MX23 | The limit removed from the creation | PC | PC :213 [2], [3] (201) | As announced, 2 failures |
| MX24 | The limit checked before the content | PC | PC :223 (409) | As announced, 1 failure |
| MX25 | The profile is not required by the creation | PC | PC :234 [1] to [3] (201, 400, 409) | As announced, 3 failures |
| MX26 | Saved before the limit is checked, with `noRollbackFor` | PC | PC :213 [2], [3] (same 409, one row too many) | As announced, 2 failures |
| MX27 | The step built before the profile is required | PC | PC :234 [2] (400) | As announced, 1 failure |
| MX28 | The creation answers 200 | PC | PC :124, :135, :145, :155, :166, :198, :213 [1], :254 | As announced, 8 failures |
| MX29 | The creation also deletes the profile (artificial) | PC | PC :124, :135, :145, :155, :166, :198, :213 [1], :254 | As announced, 8 failures |
| MX30 | Place and detail exchanged in the controller | PC | PC :124, :135, :145, :155, :175 [7], [8], :198, :213 [1], :254 | As announced, 9 failures |
| MX31 | The profile required before the body is read, by a `@ModelAttribute` method (artificial) | PC | PC :243 (503) | As announced, 1 failure |
| MX32 | An absent type replaced by a default one | PC | PC :175 [1], [2] (201) | As announced, 2 failures |
| MX33 | `@HomeContentWrites` removed from `AdminHomeStepController` | PC, AG | AG :78; PC :175 [1] to [14], :189 [1], [2], :213 [2], [3], :223 (500) | As announced, 20 failures |
| MX34 | Test support: `/steps` removed from `INTENDED` | PC, AS | AS :191 | As announced, 1 failure |
| MX35 | A step with the same title is refused (artificial) | PC | PC :198 (409) | As announced, 1 failure |
| MX36 | `@Transactional` removed from the update | PU | PU :131, :140, :151, :168, :176, :257 (204, nothing written) | As announced, 6 failures |
| MX37 | `HomeStep` no longer compares the end with the start | PU | PU :202 [1], [2] (204, step changed) | As announced, 2 failures |
| MX38 | The step moved away before the checks, with `noRollbackFor` | PU | PU :131, :140, :151, :168, :176, :185 [1] to [5], :202 [1], [2], :257 | As announced, 13 failures |
| MX39 | The update keeps the old place when it is absent | PU | PU :140 | As announced, 1 failure |
| MX40 | The content checked before the id is looked for | PU | PU :218 [3] (400) | As announced, 1 failure |
| MX41 | An unknown id is ignored by the update | PU | PU :218 [1] to [3] (204) | As announced, 3 failures |
| MX42 | The profile is not required by the update | PU | PU :228 [1] to [3] (204, 404, 400) | As announced, 3 failures |
| MX43 | The update reads the id with `Long.parseLong` alone | PU | PU :210 [1] to [8], :237 (404, or 500) | As announced, 9 failures |
| MX44 | The update requires the profile before it reads the id | PU | PU :237 (503) | As announced, 1 failure |
| MX45 | The profile required before the body is read, by a `@ModelAttribute` method (artificial) | PU | PU :237, :245 (503) | As announced, 2 failures |
| MX46 | The limit applied to the update too | PU | PU :168 (409) | As announced, 1 failure |
| MX47 | The update also deletes the bubbles (artificial) | PU | PU :131, :140, :151, :168, :176, :257 | As announced, 6 failures |
| MX48 | The handler of `StepNotFoundException` removed | PU | PU :218 [1] to [3] (500) | As announced, 3 failures |
| MX49 | Test support: `/steps/{id}` removed from `INTENDED` | PU, AS | AS :191 | As announced, 1 failure |
| MX50 | The deletion does not renumber | PD, PF | PD :129 [1], [2], :150, :196; PF :119, :129 (204) | As announced, 6 failures |
| MX51 | The step is not deleted, the others are renumbered | PD, PF | PD :129 [1] to [3], :138, :150, :196 | As announced, 6 failures |
| MX52 | `@Transactional` removed from the deletion, the others saved one by one | PD, PF | PF :119 (same 500, step lost) | As announced, 1 failure |
| MX53 | The profile is not required by the deletion | PD, PF | PD :177 [1], [2] (204, 404) | As announced, 2 failures |
| MX54 | An unknown id is ignored by the deletion | PD, PF | PD :168 [1], [2] (204) | As announced, 2 failures |
| MX55 | The deletion reads the id with `Long.parseLong` alone | PD, PF | PD :161 [1] to [8], :185 (404, or 500) | As announced, 9 failures |
| MX56 | The deletion requires the profile before it reads the id | PD, PF | PD :185 (503) | As announced, 1 failure |
| MX57 | The deletion also deletes the main hobbies (artificial) | PD, PF | PD :129 [1] to [3], :138, :150, :196 | As announced, 6 failures |
| MX58 | Only the steps of the same type are renumbered | PD, PF | PD :129 [1] to [3], :150, :196; PF :119, :129 (204) | As announced, 7 failures |
| MX59 | The deletion writes the title at INFO (artificial) | PD, PF | PF :129 | As announced, 1 failure; witness in the output on purpose |
| MX60 | `@Transactional` removed from the order | PO | PO :122 [1], [2], :132 [2], :188 (204, nothing written) | As announced, 4 failures |
| MX61 | The profile is not required by the order | PO | PO :176 [1], [2] (204, 409) | As announced, 2 failures |
| MX62 | `DisplayOrder.apply` compares the sizes only | PO, BO | PO :151 [1], [4]; BO :147 [1], [4] (500) | As announced, 4 failures |
| MX63 | The known steps moved before the check, with `noRollbackFor` | PO | PO :151 [1] to [4] (409, positions written) | As announced, 4 failures |
| MX64 | `@StrictJsonBody` removed from `AdminOrderRequest` | PO, AG | PO :158 [4], [5] (204, new order written); AG :93 | As announced, 3 failures |
| MX65 | The order also deletes the bubbles (artificial) | PO | PO :122 [1], [2], :132 [1], [2], :140, :188 | As announced, 6 failures |
| MX66 | The profile required before the body is read, by a `@ModelAttribute` method (artificial) | PO | PO :167 [1] to [3] (503) | As announced, 3 failures |
| MX67 | Test support: `/order/steps` removed from `INTENDED` | AS | AS :191 | As announced, 1 failure |
| MX68 | The order served on `/steps/order` | AS | AS :191 (`DELETE /steps/order`: 400 instead of 405) | As announced, 1 failure |
| MX69 | `@StrictJsonBody` removed from `AdminStepRequest` | PJ, AG, PK | PJ :91 [1] to [9] (201, 204); AG :93; PK :145 [1], :160 [1] (201) | As announced, 12 failures |
| MX70 | The controller writes the body at WARN (artificial) | PK | PK :145 [2], [3], [5] to [7], :160 [2] to [7], :172 [1], [2] | As announced, 13 failures; witness in the output on purpose |
| MX71 | The controller writes the id of the path at WARN (artificial) | PK | PK :145 [4], [8], :160 [4], [5], [8] | As announced, 5 failures; witness in the output on purpose |
| MX72 | The ERROR line holds the message of the root cause | PX | PX :128 [1], [2], :143 [1], [2] | As announced, 4 failures; witness in the output on purpose |
| MX73 | The body of the 500 holds the message of the root cause | PX | PX :128 [1], [2] | As announced, 2 failures; witness in the answer on purpose |
| MX74 | The logger of the controllers set to ERROR in `application.yml` | PK | PK :133 | As announced, 1 failure |
| MX75 | Test: the title column is not shortened | PX | PX :128 [1], [2], :143 [1], [2] (201, 204) | As announced, 4 failures |
| MX76 | `permitAll` for the step routes, before the protected paths | PS, AS | PS :143 [1] to [11]; AS :135 | As announced, 12 failures |
| MX77 | The CSRF check ignores the step routes | PS, AS | PS :150 [1] to [4]; AS :151, :167 | As announced, 6 failures |
| MX78 | The creation also answers PUT | PS, AS | PS :173; AS :191 (400 instead of 405) | As announced, 2 failures |
| MX79 | `denyAll` for the step routes, before the protected paths | PS, AS | PS :136 [1] to [4]; AS :191 (403) | As announced, 5 failures |
| MX80 | The step routes registered with the listed origins and their methods, before `/api/admin/**` | PS, AS | PS :161 [1] to [8] | As announced, 8 failures |
| MX81 | The handler of `ContentLimitException` writes a fixed line at WARN | PK | PK :160 [6] | As announced, 1 failure |
| MX82 | The handler of `StaleOrderException` writes a fixed line at WARN | PK | PK :160 [7] | As announced, 1 failure |
| MX83 | The constructor of `AdminOrderRequest` emptied | PO | PO :158 [1] to [3] (500), [6], [7] (409), [8] (204), :167 [1], [2] (503) | As announced, 8 failures |
| MX88 | `@StrictJsonBody` removed from `AdminOrderRequest` | PJ | PJ :91 [10], [11] (204) | As announced, 2 failures |
| MX89 | The order also served on `/order/steps/again` | PS, AS | PS :173; AS :191 (400 instead of 405) | As announced, 2 failures |

In all, 327 failures and no error over the 85 runs, all announced.

MX76, MX77, MX79 and MX80 name both prefixes, `/steps/**` and `/order/steps`:
with the first one alone, the route of the order would have stayed green. Under
MX76 and MX77, the messages of the four valid requests show the wrong status and
the changed rows together, so the comparison of the tables in PS does not only
repeat the status.

## The two proofs

ADR 0021 left two proofs to this slice, both on the HTTP answer.

**A step that ends before it starts.** The POST and the PUT both answer 400
`invalid_content` with the rule `end_before_start`, on `step.endYear`, or on
`step.endMonth` when the years are equal, and no row changes (R10, R16). The
schema does not compare the end with the start, so the constructor of `HomeStep`
is the only defence. MX22 and MX37 show it: without its check, the same requests
answer 201 and 204, and the wrong step is stored.

**The limit R82 of slice 11b is closed.** When the database itself refuses a
step (`22001`), the exception keeps the start of the value; slice 11b had proven
the output only. Here the title column is shortened for the time of a test, so
that the refusal is real, by the INSERT of the POST and by the UPDATE of the
PUT. Both answer exactly 500 `internal_error`, with one ERROR line that holds the
type and the SQLState (R27). MX73 puts the message of the root cause in the
answer, and the title is then in it; MX72 does the same with the ERROR line. So
there was something to leak, and the test sees it on both sides. MX75 leaves the
column as it is: the writes are then accepted and the test turns red, so it
cannot be green without a real refusal.

## Decisions

Order of the refusals, by route. The 403 and the 401 of the security filters
come before all of them:

| Route | Order |
| --- | --- |
| `POST /steps` | Unusable body (400 `invalid_request`), absent profile (503 `profile_unavailable`), content (400 `invalid_content`), limit (409 `limit_reached`) |
| `PUT /steps/{id}` | Unusable body or id (400 `invalid_request`), absent profile (503), unknown id (404 `step_not_found`), content (400 `invalid_content`) |
| `DELETE /steps/{id}` | Invalid id (400 `invalid_request`), absent profile (503), unknown id (404 `step_not_found`) |
| `PUT /order/steps` | Unusable body or list (400 `invalid_request`), absent profile (503), outdated list (409 `stale_order`) |

- The order is served on `/order/steps`, not on `/steps/order`. There, a DELETE would reach the route of one step, with `order` as its id, and be answered 400 instead of 405. MX68 shows it.
- `HomeStep.moveTo` checks the position only, unlike `HomeBubble.moveTo`, which checks the whole bubble again. The schema does not compare the end with the start, so a stored step may break that rule. Checked again, that one step would block every deletion and every order of the timeline (MX11).
- The ordering code is shared with the bubbles: `DisplayOrder` holds the position of an addition, the renumbering after a deletion and the check of a list of ids, over `OrderedElement`. `ContentLimitException`, `StaleOrderException` and `AdminOrderRequest` took general names. It was one refactor commit, before any step route, and the answers of the bubbles did not change (R1).
- No duplicate rule. Two identical steps are possible in a real career, such as the same job twice, and a step has no key that would tell them apart. The schema has no unique constraint on them either.
- The content comes before the limit on the POST, as for the bubbles: a broken rule is answered first, even in a full timeline (MX24). In the initial content the limit comes first, so that 21 steps are refused before any of them is built (MX17).
- The limit of 20 is one constant of `HomeSteps`, used by the initial content and by the creation. It does not apply to an update, which adds no step (MX46).
- One sequence of positions for the whole timeline, education and experience mixed (MX58). No request holds a position.
- A new step goes after the last position, not at the number of steps, since there may be gaps (MX20). A deletion and an order close them.
- The update replaces every value: an optional value left out is cleared (MX8, MX39).
- `limit_reached` and `stale_order` write no line at WARN or ERROR. ADR 0021 only deduced it from the code. It is proven here for the steps: MX81 and MX82 make each handler write one line, and `PK#refusalWritesNoLine` turns red. The bubbles share these two handlers. The ADR will be completed at the closing of the slice.
- C8 and C9 add tests only. They were green when written, so the mutations alone prove them.

## Crossing

Crossing of every assertion added by group 1 with the reds of the 85 runs: 70
assertions, 68 seen red by an assertion failure, 0 seen red by an error only, 2
never red, 0 red outside an assertion. 42 reds fell in tests that the slice did
not change: the 27 of MX1 to MX6, 2 of MX62, 2 of MX77, and 1 for each of MX33,
MX34, MX49, MX64, MX67, MX68, MX69, MX76, MX78, MX79 and MX89. A witness was
found in the output only where a mutation prints it on purpose (MX18, MX59, MX70,
MX71 and MX72), never in a failure message.

The 2 assertions never red, by file and line:

| Assertion | Test | Why it is never red |
| --- | --- | --- |
| `AdminStepLeakTest.java:123` | `usesItsOwnInMemoryDatabase` | Precondition: the rows of the class live in its own in-memory database. Only a change of the test or of its start could turn it red, and a mutation of the address could reach the local database file |
| `AdminStepDatabaseErrorLeakTest.java:116` | `usesItsOwnInMemoryDatabase` | Precondition, for the same reason: the `ALTER` must never reach the local database file |

## Limits

Two requests at the same time, without a lock. These cases are deduced from the
code, not tested:

- Two DELETE of the same step can give a 500 for one of them, instead of a 404.
- Two POST can exceed 20 steps, and give two steps the same position: each reads the timeline before the other is committed.
- An order can write back the old values of a step updated in the meantime: Hibernate updates every column of a changed row.

What the tests cannot see:

- The unreadable JSON has no mutation of its own on the route of the order. PO :158 [9] was never red, and PO :167 [3] was red only by MX66, which moves the check of the profile. MX83 empties the constructor of `AdminOrderRequest`, so it does not touch a body that is not read at all. The handler is the one of the bubbles, proven in slice 11d (MW253).
- MX83 removes all the checks of the list at once. Each of them is proven apart in slice 11d, on the route of the bubbles, with the same record.
- Seven cases were never red: the two preconditions above, PO :158 [9], PO :151 [5] and [6] (an empty list for a full table, and a list for an empty table), and PK :145 [9] and :160 [9] (a text in the list of ids). The assertions of the last five were seen red by other cases.
- R15 has one mutation, MX38, which leaves the 400 right and changes the row. So "nothing changes" is isolated on the update, but the status and the body of this 400 are not. The same exception and the same handler are proven on the creation (MX33).
- "Unreadable body" and "invalid id" are not ordered by a test (R18): both give the same 400 `invalid_request`.
- H2 quotes no value when it refuses a CHECK. So PF :129 proves only that our code does not write a text it has read (MX59), not that a message of the database stays inside. That is proven by PX, where H2 quotes the witness.
- PK :145 [1], the unreadable JSON: MX69 proves the refusal, not the absence of a leak. The absence is proven in slice 11d on the profile, with the same handler (MW151).
- The body of the 403 is empty in PS, because MockMvc does not go through `/error`. The real body will be read with curl at the closing of the slice.

## Debt

- The pattern of an id is still written twice, in `selection.AdminRepositoryService` and in `controller.HomePathVariables`, as accepted in slice 11d. Group 1 adds no copy.
- The private helpers that build the masked texts, `recordsSince`, `rows` and `masked`, are copied in PF, PK and PX, as in the three matching test classes of the bubbles.
