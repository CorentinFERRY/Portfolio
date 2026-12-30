# Slice 11d2 requirements traceability, groups 1 to 3

Date: 2026-12-30
Slice: 11d2 (admin writes of the steps and of the main hobbies), group 1 (admin
creation, update, deletion and ordering of the steps), group 2 (the same
writes for the main hobbies) and group 3 (the closing). Group 1 comes first, up
to its "Debt"; group 2 follows under its own title, with the same sections;
group 3 comes last.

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
the slice. Done in group 3.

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
- `limit_reached` and `stale_order` write no line at WARN or ERROR. ADR 0021 only deduced it from the code. It is proven here for the steps: MX81 and MX82 make each handler write one line, and `PK#refusalWritesNoLine` turns red. The bubbles share these two handlers. The ADR will be completed at the closing of the slice. Done in group 3.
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
- The body of the 403 is empty in PS, because MockMvc does not go through `/error`. The real body will be read with curl at the closing of the slice. Read there: `timestamp`, `status`, `error` and `path` only (group 3, "The 403 and the 401").

## Debt

- The pattern of an id is still written twice, in `selection.AdminRepositoryService` and in `controller.HomePathVariables`, as accepted in slice 11d. Group 1 adds no copy.
- The private helpers that build the masked texts, `recordsSince`, `rows` and `masked`, are copied in PF, PK and PX, as in the three matching test classes of the bubbles.

# Slice 11d2 requirements traceability, group 2

Date: 2026-12-30
Slice: 11d2 (admin writes of the steps and of the main hobbies), group 2 (admin
creation, update, deletion and ordering of the main hobbies)

## Rule

The rule of group 1 applies. Requirements are numbered R29 to R52 and mutations
MX90 to MX164, without a gap. Group 2 has eight code and test commits: the
entity (C11), the limit of the list (C12), the creation (C13), the update (C14),
the deletion (C15), the ordering (C16), the strict JSON and leak tests (C17),
the security tests (C18). Each mutation was written down, with the classes run
and the reds expected, before it was played, on a clean tree, then restored, as
in group 1. 75 mutations, 75 runs. What is only read in the code, not observed,
is marked "deduced".

Short names used below: HU is `HomeHobbyUpdateTest`, HT is `HomeHobbiesTest`, HR
is `HomeSeedReaderHobbyLimitTest`, HC is `AdminHobbyCreateEndpointTest`, HP is
`AdminHobbyUpdateEndpointTest`, HD is `AdminHobbyDeleteEndpointTest`, HF is
`AdminHobbyDeleteFailureTest`, HO is `AdminHobbyOrderEndpointTest`, HJ is
`AdminHobbyStrictJsonTest`, HK is `AdminHobbyLeakTest`, HX is
`AdminHobbyDatabaseErrorLeakTest`, HS is `AdminHobbySecurityTest`. The short
names of group 1 keep their meaning.

The routes, all under `/api/admin/home`:

| Route | Body | Accepted |
| --- | --- | --- |
| `POST /hobbies` | `title`, `description`, both required | 201 with the id and the two normalized texts |
| `PUT /hobbies/{id}` | the same 2 texts, both required | 204 |
| `DELETE /hobbies/{id}` | none | 204 |
| `PUT /order/hobbies` | `ids`, all the ids of the main hobbies | 204 |

## Counts

Backend, the 12 test classes added by group 2:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- |
| `home.HomeHobbyUpdateTest` | 3 | 2 | 7 |
| `home.HomeHobbiesTest` | 0 | 1 | 3 |
| `home.HomeSeedReaderHobbyLimitTest` | 2 | 1 | 4 |
| `controller.AdminHobbyCreateEndpointTest` | 8 | 3 | 21 |
| `controller.AdminHobbyUpdateEndpointTest` | 7 | 4 | 19 |
| `controller.AdminHobbyDeleteEndpointTest` | 2 | 4 | 10 |
| `controller.AdminHobbyDeleteFailureTest` | 2 | 0 | 2 |
| `controller.AdminHobbyOrderEndpointTest` | 3 | 3 | 9 |
| `controller.AdminHobbyStrictJsonTest` | 0 | 1 | 6 |
| `controller.AdminHobbyLeakTest` | 2 | 3 | 12 |
| `controller.AdminHobbyDatabaseErrorLeakTest` | 1 | 1 | 3 |
| `controller.AdminHobbySecurityTest` | 1 | 4 | 28 |
| Group 2 total | 31 | 27 | 124 |

Each of the 58 methods holds one assertion.

Test support: `home.SeedHobbies` was added, and `testsupport.AdminHomeRoutes`
declares the three new paths. No existing test class changed.

Whole backend suite (`./mvnw test`): 2165 cases in 203 surefire reports, no
failure, no error, none skipped. The group 2 delta is 124 cases and 12 reports
over the 2041 cases and 191 reports of the end of group 1. Of the 124 cases, 122
were seen red by an assertion failure; the other two are the preconditions of
"Crossing".

## Requirements and observed mutations

The mutation column holds every mutation of group 2 that turned an assertion of
the row red, except for R48, which holds only the seven that read or write the
steps instead of the main hobbies, or as well as them, and for R52, which holds
only the one that breaks the shared copy. The rows of group 1 are left as they
were: the mutations of group 2 that turned AS and AG red are in R49 and R51.

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R29 | Updating a main hobby is all or nothing: both texts are replaced, normalized, the id and the position are kept; a refused text changes nothing | `HU#replacesEveryValue` :30, `HU#refusedValueChangesNothing` :43 (2 cases) | MX90, MX91, MX92 | Proven |
| R30 | Moving a main hobby checks the position only: a refused position changes nothing, and a stored hobby whose title is empty or too long still moves | `HU#movesToThePosition` :51, `HU#refusedPositionChangesNothing` :58, `HU#movesAHobbyThatBreaksAnotherRule` :74 (2 cases) | MX93, MX94, MX95 | Proven |
| R31 | One rule tells whether the list is full: 9 and 10 main hobbies fit, 11 do not | `HT#fitsInTheList` :18 (3 cases) | MX96, MX97, MX100 | Proven |
| R32 | The initial content follows this limit, checked before the main hobbies themselves (`mainHobbies: limit_reached`) | `HR#acceptsTen` :22, `HR#refusesEleven` :27, `HR#limitComesBeforeTheElements` :37 (2 cases) | MX96, MX97, MX98, MX99 | Proven, with a limit (see Limits) |
| R33 | A valid POST answers 201 with the id and both texts, and stores the main hobby after the last position, gaps included, or at 0 in an empty table | `HC#createsAtTheEnd` :126, `HC#appendsAfterAGap` :137, `HC#createsTheFirst` :148 | MX101, MX108, MX109, MX110, MX115, MX116 | Proven |
| R34 | On the POST, the texts are stored and answered normalized | `HC#storesNormalizedTexts` :158 | MX102, MX108, MX109, MX110, MX115, MX116 | Proven |
| R35 | On the POST, a broken rule gives 400 `invalid_content` with the field and the rule, never the value; nothing is stored | `HC#refusesBrokenRule` :166 (7 cases) | MX110, MX112 | Proven |
| R36 | Two identical main hobbies are accepted | `HC#acceptsTheSameHobbyTwice` :174 | MX108, MX109, MX110, MX114, MX115, MX116 | Proven |
| R37 | The tenth main hobby is accepted; with 10 or 11 already there, the POST gives 409 `limit_reached` and stores nothing | `HC#respectsTheLimit` :187 (3 cases) | MX103, MX106, MX108, MX109, MX110, MX112, MX115, MX116 | Proven |
| R38 | Order of the refusals of the POST: unreadable body, absent profile, content, limit | `HC#brokenRuleInAFullTable` :197, `HC#answersUnavailableFirst` :208 (3 cases), `HC#refusesUnreadableBodyFirst` :217 | MX104, MX105, MX107, MX110, MX111, MX112 | Proven |
| R39 | A valid PUT answers 204 without a body and replaces both texts, normalized; the id and the place are kept; neither the limit nor a duplicate rule applies | `HP#replacesBothTexts` :126, `HP#storesNormalizedTexts` :135, `HP#updatesInAFullTable` :150, `HP#acceptsTheTextsOfAnother` :158 | MX117, MX118, MX126, MX127, MX128, MX131 | Proven |
| R40 | On the PUT, a broken rule, an absent text included, gives 400 `invalid_content` with the field and the rule, never the value; nothing changes | `HP#refusesBrokenRule` :166 (4 cases) | MX118, MX119, MX131 | Proven |
| R41 | On the PUT and the DELETE, an unusable id gives 400 `invalid_request`; an id that no main hobby has gives 404 `hobby_not_found`; nothing changes | `HP#refusesInvalidId` :174 (2 cases), `HP#refusesUnknownId` :183 (3 cases), `HD#refusesInvalidId` :134 (2 cases), `HD#refusesUnknownId` :141 (2 cases) | MX120, MX121, MX123, MX128, MX129, MX136, MX137, MX139 | Proven |
| R42 | Order of the refusals of the PUT and of the DELETE: unreadable body or invalid id, absent profile, unknown id, then content for the PUT | `HP#refusesUnknownId` :183 (3 cases), `HP#answersUnavailableFirst` :192 (3 cases), `HP#refusesInvalidIdBeforeTheProfileCheck` :201, `HP#refusesUnreadableBodyFirst` :209, `HD#answersUnavailableFirst` :150 (2 cases), `HD#refusesInvalidIdBeforeTheProfileCheck` :158 | MX120, MX121, MX122, MX123, MX124, MX125, MX128, MX129, MX135, MX137, MX138 | Proven, with a limit (see Limits) |
| R43 | A valid DELETE answers 204 without a body and gives the other main hobbies the positions 0 to n-1, in the same order, gaps included | `HD#deletesAndRenumbers` :127 (2 cases) | MX132, MX133, MX139, MX140 | Proven |
| R44 | The deletion and the renumbering are one transaction: a renumbering refused by the database gives 500, keeps the main hobby and every position, and leaks no text | `HF#failedRenumberingKeepsTheHobby` :121, `HF#failedRenumberingLeaksNothing` :131 | MX132, MX134, MX139, MX140, MX141 | Proven, with a limit (see Limits) |
| R45 | A valid order answers 204 without a body and gives all the main hobbies the positions 0 to n-1 in the order of the ids | `HO#ordersTheHobbies` :128 | MX142, MX145 | Proven |
| R46 | An unusable list gives 400 `invalid_request`, before the absent profile (503), itself before a list that is not exactly the main hobbies (409 `stale_order`); no position changes | `HO#refusesMalformedList` :135 (2 cases), `HO#refusesMalformedBeforeTheProfileCheck` :143, `HO#answersUnavailableBeforeStale` :152 (2 cases), `HO#refusesStaleList` :159 (2 cases) | MX143, MX144, MX146, MX147, MX150 | Proven, with a limit (see Limits) |
| R47 | Right after each write, `GET /api/home` and `GET /api/admin/home` both show the change | `HC#bothReadsShowTheChange` :227, `HP#bothReadsShowTheChange` :221, `HD#bothReadsShowTheChange` :169, `HO#bothReadsShowTheChange` :171 | MX108, MX109, MX110, MX115, MX116, MX117, MX118, MX127, MX131, MX132, MX133, MX139, MX140, MX142, MX145 | Proven |
| R48 | A write of the main hobbies reads and writes one list only: profile, bubbles and steps are the same row by row, even a step that has the id of the main hobby, and the id of a step alone is unknown | The rows of the four tables are part of every assertion of HC, HP, HD and HO; among them `HC#createsAtTheEnd` :126, `HP#replacesBothTexts` :126, `HP#updatesInAFullTable` :150, `HP#refusesUnknownId` :183 (3 cases), `HD#deletesAndRenumbers` :127 (2 cases), `HD#refusesUnknownId` :141 (2 cases), `HO#ordersTheHobbies` :128 | MX109, MX115, MX127, MX128, MX139, MX140, MX145 | Proven |
| R49 | The bodies are read strictly on the real routes: unknown field, repeated key, number for a text give 400 `invalid_request`; nothing changes | `HJ#refuses` :92 (6 cases), `AG#everyBodyIsStrict` :93 | MX149, MX150 | Proven |
| R50 | With the production configuration and real HTTP, what the client sent, in the path or in the body, is in neither the answer nor the output, and a refusal writes no line at WARN or ERROR; an accepted write never logs the content. A main hobby refused by the database itself (`22001`, whose message quotes the title) gives exactly 500 `internal_error`, with one ERROR line, the fixed text with the SQLState: the title is in the exception, in neither the answer nor the output | `HK#refusalLeaksNothing` :133 (4 cases), `HK#refusalWritesNoLine` :147 (4 cases), `HK#acceptedWriteNeverLogsTheContent` :159 (2 cases), `HX#databaseErrorLeaksNothing` :130 (2 cases); control `HK#warningsReachTheCapturedOutputAndTheirLevelIsRead` :123 | MX151, MX152, MX153, MX154, MX162, MX163, MX164; MX155 (control) | Proven |
| R51 | The four routes serve a valid request with the cookie and the token; without the cookie they give one same 401, whatever the body, the id and its existence; without the token, 403; a listed origin and its preflight, 403 without any CORS permission; the tables are unchanged after each refusal; a method that is not planned, 405; a main hobby route without its valid request here fails | `HS#acceptsWithCookieAndCsrf` :137 (4 cases), `HS#refusesWithoutCookie` :144 (11 cases), `HS#refusesWithoutCsrf` :151 (4 cases), `HS#listedOriginIsRefused` :162 (8 cases), `HS#coversEveryHobbyRoute` :174; `AS#refusesWithoutCookie` :135, `AS#refusesWithoutCsrf` :151, `AS#refusesWithoutCookieAndCsrf` :167, `AS#refusesUnmappedMethods` :191; `AG#everyRouteIsOnAMarkedController` :78 | MX112, MX113, MX130, MX148, MX156, MX157, MX158, MX159, MX160, MX161 | Proven, with a limit (see Limits) |
| R52 | The creation answers the stored main hobby through `AdminHomeResponse.Hobby.of`, the copy that the admin read uses too | HC alone, by its accepted creations: `HC#createsAtTheEnd` :126, `HC#appendsAfterAGap` :137, `HC#createsTheFirst` :148, `HC#storesNormalizedTexts` :158, `HC#acceptsTheSameHobbyTwice` :174, `HC#respectsTheLimit` :187 (3 cases), `HC#bothReadsShowTheChange` :227 | MX116 | Proven |

## Mutations

"Artificial" marks a mutation that no plausible mistake would write. "Test
support" and "Test" mark a change of the tests themselves. MX162 to MX164 were
played with the leak tests, before MX156 to MX161.

| # | Mutation | Classes run | Observed red | Verdict |
| --- | --- | --- | --- | --- |
| MX90 | `HomeHobby.update` assigns both texts before the check | HU | HU :43 [1], [2] | As announced, 2 failures |
| MX91 | `HomeHobby.update` sets the position to 0 | HU | HU :30 | As announced, 1 failure |
| MX92 | `HomeHobby.update` does not copy the description | HU | HU :30 | As announced, 1 failure |
| MX93 | `HomeHobby.moveTo` checks the whole hobby again | HU | HU :74 [1] (`hobby.title: blank`), [2] (`hobby.title: too_long`) | As announced, 2 failures |
| MX94 | `HomeHobby.moveTo` assigns without a check | HU | HU :58 | As announced, 1 failure |
| MX95 | `HomeHobby.moveTo` checks and does not assign | HU | HU :51, :74 [1], [2] | As announced, 3 failures |
| MX96 | Limit of 11 | HT, HR | HT :18 [3]; HR :27, :37 [1], [2] | As announced, 4 failures |
| MX97 | Limit of 9 | HT, HR | HT :18 [2]; HR :22 | As announced, 2 failures |
| MX98 | The limit removed from `HomeSeedReader` | HT, HR | HR :27, :37 [1], [2] | As announced, 3 failures |
| MX99 | The reader checks the limit after it has built the main hobbies | HT, HR | HR :37 [1], [2] | As announced, 2 failures |
| MX100 | Only exactly 10 main hobbies fit | HT | HT :18 [1] | As announced, 1 failure |
| MX101 | Position = number of main hobbies, not last position + 1 | HC | HC :137 | As announced, 1 failure |
| MX102 | The answer holds the texts as received | HC | HC :158 | As announced, 1 failure |
| MX103 | The limit removed from the creation | HC | HC :187 [2], [3] (201) | As announced, 2 failures |
| MX104 | The limit checked before the content | HC | HC :197 (409) | As announced, 1 failure |
| MX105 | The profile is not required by the creation | HC | HC :208 [1] to [3] (201, 400, 409) | As announced, 3 failures |
| MX106 | Saved before the limit is checked, with `noRollbackFor` | HC | HC :187 [2], [3] (same 409, one row too many) | As announced, 2 failures |
| MX107 | The hobby built before the profile is required | HC | HC :208 [2] (400) | As announced, 1 failure |
| MX108 | The creation answers 200 | HC | HC :126, :137, :148, :158, :174, :187 [1], :227 | As announced, 7 failures |
| MX109 | The creation also deletes the steps (artificial) | HC | HC :126, :137, :148, :158, :174, :187 [1], :227 | As announced, 7 failures |
| MX110 | Title and description exchanged in the controller, creation | HC | HC :126, :137, :148, :158, :166 [1] to [7], :174, :187 [1], :197, :227 | As announced, 15 failures |
| MX111 | The profile required before the body is read, by a `@ModelAttribute` method (artificial) | HC | HC :217 (503) | As announced, 1 failure |
| MX112 | `@HomeContentWrites` removed from `AdminHomeHobbyController` | HC, AG | AG :78; HC :166 [1] to [7], :187 [2], [3], :197 (500) | As announced, 11 failures |
| MX113 | Test support: `/hobbies` removed from `INTENDED` | HC, AS | AS :191 | As announced, 1 failure |
| MX114 | A hobby with the same title is refused (artificial) | HC | HC :174 (409) | As announced, 1 failure |
| MX115 | The creation reads the steps, not the main hobbies, for the limit and the position | HC | HC :126, :137, :148, :158, :174, :187 [1] to [3], :227 | As announced, 9 failures |
| MX116 | `Hobby.of` gives the title twice | HC | HC :126, :137, :148, :158, :174, :187 [1], :227 | As announced, 7 failures |
| MX117 | `@Transactional` removed from the update | HP | HP :126, :135, :150, :158, :221 (204, nothing written) | As announced, 5 failures |
| MX118 | The hobby moved away before the checks, with `noRollbackFor` | HP | HP :126, :135, :150, :158, :166 [1] to [4], :221 | As announced, 9 failures |
| MX119 | The update keeps the old text when one is absent | HP | HP :166 [1], [3] (204) | As announced, 2 failures |
| MX120 | The content checked before the id is looked for | HP | HP :183 [3] (400) | As announced, 1 failure |
| MX121 | An unknown id is ignored by the update | HP | HP :183 [1] to [3] (204) | As announced, 3 failures |
| MX122 | The profile is not required by the update | HP | HP :192 [1] to [3] (204, 404, 400) | As announced, 3 failures |
| MX123 | The update reads the id with `Long.parseLong` alone | HP | HP :174 [1], [2], :201 (404, or 500) | As announced, 3 failures |
| MX124 | The update requires the profile before it reads the id | HP | HP :201 (503) | As announced, 1 failure |
| MX125 | The profile required before the body is read, by a `@ModelAttribute` method (artificial) | HP | HP :201, :209 (503) | As announced, 2 failures |
| MX126 | The limit applied to the update too | HP | HP :150 (409) | As announced, 1 failure |
| MX127 | The update also deletes the steps (artificial) | HP | HP :126, :135, :150, :158, :221 | As announced, 5 failures |
| MX128 | The update looks for the id among the steps | HP | HP :150 (404), :183 [2] (204) | As announced, 2 failures |
| MX129 | The handler of `HobbyNotFoundException` removed | HP | HP :183 [1] to [3] (500) | As announced, 3 failures |
| MX130 | Test support: `/hobbies/{id}` removed from `INTENDED` | HP, AS | AS :191 | As announced, 1 failure |
| MX131 | Title and description exchanged in the controller, update | HP | HP :126, :135, :150, :158, :166 [1] to [4], :221 | As announced, 9 failures |
| MX132 | The deletion does not renumber | HD, HF | HD :127 [1], [2], :169; HF :121, :131 (204) | As announced, 5 failures |
| MX133 | The hobby is not deleted, the others are renumbered | HD, HF | HD :127 [1], [2], :169 | As announced, 3 failures |
| MX134 | `@Transactional` removed from the deletion, the others saved one by one | HD, HF | HF :121 (same 500, hobby lost) | As announced, 1 failure |
| MX135 | The profile is not required by the deletion | HD, HF | HD :150 [1], [2] (204, 404) | As announced, 2 failures |
| MX136 | An unknown id is ignored by the deletion | HD, HF | HD :141 [1], [2] (204) | As announced, 2 failures |
| MX137 | The deletion reads the id with `Long.parseLong` alone | HD, HF | HD :134 [1], [2], :158 (404, or 500) | As announced, 3 failures |
| MX138 | The deletion requires the profile before it reads the id | HD, HF | HD :158 (503) | As announced, 1 failure |
| MX139 | The deletion works on the steps, from the search to the renumbering | HD, HF | HD :127 [1], [2], :141 [2], :169; HF :121, :131 (204) | As announced, 6 failures |
| MX140 | The deletion renumbers the steps, not the main hobbies | HD, HF | HD :127 [1], [2], :169; HF :121, :131 (204) | As announced, 5 failures |
| MX141 | The deletion writes the title at INFO (artificial) | HD, HF | HF :131 | As announced, 1 failure; witness in the output on purpose |
| MX142 | `@Transactional` removed from the order | HO | HO :128, :171 (204, nothing written) | As announced, 2 failures |
| MX143 | The profile is not required by the order | HO | HO :152 [1], [2] (204, 409) | As announced, 2 failures |
| MX144 | The known hobbies moved before the check, with `noRollbackFor` | HO | HO :159 [1], [2] (same 409, positions written) | As announced, 2 failures |
| MX145 | The order is applied to the steps | HO | HO :128, :171 (204, steps renumbered) | As announced, 2 failures |
| MX146 | The constructor of `AdminOrderRequest` emptied | HO | HO :135 [1] (204), :143 (503) | As announced, 2 failures |
| MX147 | The profile required before the body is read, by a `@ModelAttribute` method (artificial) | HO | HO :143 (503) | As announced, 1 failure |
| MX148 | Test support: `/order/hobbies` removed from `INTENDED` | AS | AS :191 | As announced, 1 failure |
| MX149 | `@StrictJsonBody` removed from `AdminHobbyRequest` | HJ, AG | HJ :92 [1] to [4] (201, 204); AG :93 | As announced, 5 failures |
| MX150 | `@StrictJsonBody` removed from `AdminOrderRequest` | HJ, HO | HJ :92 [5], [6]; HO :135 [2] (204) | As announced, 3 failures |
| MX151 | The controller writes the body at INFO (artificial) | HK | HK :133 [1], [2], [4], :159 [1], [2] | As announced, 5 failures; witness in the output on purpose |
| MX152 | The controller writes the id of the path at INFO (artificial) | HK | HK :133 [3] | As announced, 1 failure; witness in the output on purpose |
| MX153 | The controller writes a fixed line at WARN in its four methods (artificial) | HK | HK :147 [1] to [4] | As announced, 4 failures |
| MX154 | The handler of `HobbyNotFoundException` writes a fixed line at WARN | HK | HK :147 [2] | As announced, 1 failure |
| MX155 | The logger of the controllers set to ERROR in `application.yml` | HK | HK :123 | As announced, 1 failure |
| MX156 | `permitAll` for the main hobby routes, before the protected paths | HS, AS | HS :144 [1] to [11]; AS :135 | As announced, 12 failures |
| MX157 | The CSRF check ignores the main hobby routes | HS, AS | HS :151 [1] to [4]; AS :151, :167 | As announced, 6 failures |
| MX158 | The creation also answers PUT | HS, AS | HS :174; AS :191 (400 instead of 405) | As announced, 2 failures |
| MX159 | `denyAll` for the main hobby routes, before the protected paths | HS, AS | HS :137 [1] to [4]; AS :191 (403) | As announced, 5 failures |
| MX160 | The main hobby routes registered with the listed origins and their methods, before `/api/admin/**` | HS, AS | HS :162 [1] to [8] | As announced, 8 failures |
| MX161 | The order also served on `/order/hobbies/again` | HS, AS | HS :174; AS :191 (400 instead of 405) | As announced, 2 failures |
| MX162 | The body of the 500 holds the message of the root cause | HX | HX :130 [1], [2] | As announced, 2 failures; witness in the answer on purpose, masked by the test |
| MX163 | The ERROR line holds the message of the root cause | HX | HX :130 [1], [2] | As announced, 2 failures; witness in the output on purpose |
| MX164 | Test: the title column is not shortened | HX | HX :130 [1], [2] (201, 204) | As announced, 2 failures |

In all, 244 failures and no error over the 75 runs, all announced. With group 1,
571 failures over 160 runs.

MX156, MX157, MX159 and MX160 name both prefixes, `/hobbies/**` and
`/order/hobbies`, as in group 1. MX158 adds a method under the first one, MX161
a path under the second one, so `HS#coversEveryHobbyRoute` is proven under each.

## The limit R98 of slice 11b is closed

Slice 11b had proven only the output: the exception of a main hobby refused by
the database keeps the start of the value, and no endpoint wrote a hobby yet. It
asked for the proof on the HTTP answer, given here by
`HX#databaseErrorLeaksNothing` (R50), in the way R82 was closed for the steps.

The title column is shortened for the time of a test, so that the refusal is
real (`22001`), by the INSERT of the POST and by the UPDATE of the PUT. The
witness is a title that the content rules accept. Both routes answer exactly 500
`internal_error`, with one ERROR line that holds the type and the SQLState, and
no row changes. A direct call of the service with the same values shows that the
witness is in the chain of the exception.

- MX162 puts the message of the root cause in the answer: both cases turn red, with the witness found in the answer.
- MX163 puts it in the ERROR line: both cases turn red, with the witness found in the output.
- MX164 leaves the column as it is: the writes are accepted (201 and 204), the witness is in no exception, and both cases turn red. So the test cannot be green without a real refusal.

R98 is no longer a limit.

## Decisions

Order of the refusals, by route. The 403 and the 401 of the security filters
come before all of them:

| Route | Order |
| --- | --- |
| `POST /hobbies` | Unusable body (400 `invalid_request`), absent profile (503 `profile_unavailable`), content (400 `invalid_content`), limit (409 `limit_reached`) |
| `PUT /hobbies/{id}` | Unusable body or id (400 `invalid_request`), absent profile (503), unknown id (404 `hobby_not_found`), content (400 `invalid_content`) |
| `DELETE /hobbies/{id}` | Invalid id (400 `invalid_request`), absent profile (503), unknown id (404 `hobby_not_found`) |
| `PUT /order/hobbies` | Unusable body or list (400 `invalid_request`), absent profile (503), outdated list (409 `stale_order`) |

- `HomeHobby.moveTo` checks the position only, like `HomeStep.moveTo`. The schema accepts an empty title, or one of up to 160 characters, that the constructor refuses. Checked again, that one hobby would block every deletion and every order of the list (MX93).
- The limit of 10 is one constant of `HomeHobbies`, used by the initial content and by the creation. It does not apply to an update, which adds no hobby (MX126). On the POST the content comes before the limit (MX104); in the initial content the limit comes first (MX99).
- Both texts are required on the PUT. A main hobby has no optional value, so an absent text is neither cleared, as an optional value of a step is, nor kept: it is refused with the rule `missing` (MX119).
- No duplicate rule, on the POST as on the PUT: two main hobbies may hold the same texts (MX114). The schema has no unique constraint on them either.
- In the tests, a step and a main hobby have the same id, and another step has an id that no main hobby has. A copy of the code of the steps that kept their repository would otherwise answer 404 or change nothing visible. In HO, the four steps have exactly the ids of the four main hobbies: an order applied to the steps answers 204, and only the rows show it (MX145). The same data turns MX128, MX139 and MX140 red.
- The order is served on `/order/hobbies`, for the reason given in group 1 for the steps. MX68 shows it there; for the main hobbies it is deduced, since the routes have the same form.
- The shared code did not change: `DisplayOrder`, `ContentLimitException`, `StaleOrderException` and `AdminOrderRequest` are the ones of group 1. `AdminHomeResponse.Hobby.of` is new and shared by the admin read and the creation (R52).
- C17 and C18 add tests only. They were green when written, so the mutations alone prove them.

## Crossing

Final crossing of the two groups, every assertion added by the slice with the
reds of the 160 runs: 128 assertions, 124 seen red by an assertion failure, 0
seen red by an error only, 4 never red, 0 red outside an assertion. For group 2
alone: 58 assertions, 56 seen red, 2 never red. 53 reds fell in tests that the
slice did not change: the 42 of group 1, and 11 of group 2, 2 of MX157 and 1 for
each of MX112, MX113, MX130, MX148, MX149, MX156, MX158, MX159 and MX161. A
witness was found in the output only where a mutation prints it on purpose
(MX141, MX151, MX152 and MX163), never in a failure message.

The 2 assertions of group 2 never red, by file and line; the 2 others are those
of group 1:

| Assertion | Test | Why it is never red |
| --- | --- | --- |
| `AdminHobbyLeakTest.java:113` | `usesItsOwnInMemoryDatabase` | Precondition: the rows of the class live in its own in-memory database. Only a change of the test or of its start could turn it red, and a mutation of the address could reach the local database file |
| `AdminHobbyDatabaseErrorLeakTest.java:118` | `usesItsOwnInMemoryDatabase` | Precondition, for the same reason: the `ALTER` must never reach the local database file |

## Cases not played again

These cases go through code that the main hobbies share with the steps or the
bubbles, or that two of their own routes share. They were not written again for
the main hobbies. The proof named here is the existing one; that it holds for
the main hobbies too is deduced from the shared code.

| Case | Shared code | Existing proof | Mutation observed red |
| --- | --- | --- | --- |
| A startup refused because a list is over its limit: nothing saved, no title written | `HomeSeeder` | SL :49, :64 | MX14, MX16, MX18 |
| The ids `0`, `-1`, `+1`, `1.5`, one above the largest long and one of 20 digits | `HomePathVariables.id` | PU :210 [1], [3], [4], [6] to [8]; PD :161 [1], [3], [4], [6] to [8] | MX43, MX55 |
| The largest long, as an id that no row has | `HomePathVariables.id` | PD :168 [2] | MX54 |
| The deletion of the last element and of the only one | `DisplayOrder.closeRanksWithout` | PD :129 [3], :138 | MX51, MX57, MX58 |
| The order already stored, and an empty list for an empty table | `DisplayOrder.apply` | PO :132 [1], [2], :140 | MX60, MX65 |
| A list absent, `null`, or with a `null`, a decimal, a zero or a negative id | `AdminOrderRequest` | PO :158 [1] to [3], [5] to [7] | MX64, MX83 |
| A list with one unknown id too many | `DisplayOrder.apply` | PO :151 [2] | MX63 |
| An empty list for a full table, and a list for an empty table | `DisplayOrder.apply` | PO :151 [5], [6] | None for these two cases (see the limits of group 1) |
| The 409 `limit_reached` and `stale_order` come from their handlers | `HomeContentWriteAdvice` | BC :193 [2], [3]; BO :147 [1] to [7] | MX3, MX5, MX6, MX62 |
| `limit_reached` leaks nothing and writes no line | `HomeContentWriteAdvice` | PK :145 [6], :160 [6] | MX70, MX81 |
| The handler of `stale_order` itself writes no line | `HomeContentWriteAdvice` | PK :160 [7] | MX70, MX82 |
| An invalid id sent to a PUT leaks nothing | `HomePathVariables.id` | PK :145 [4], :160 [4] | MX70, MX71 |
| An unusable JSON that quotes the witness leaks nothing | `StrictJsonBody`, `InvalidRequestAdvice` | PK :145 [1], :160 [1] | MX69 for the refusal; MW151 of slice 11d for the absence of a leak |
| A repeated key and a number for a text, on the PUT | `AdminHobbyRequest`, the body of the POST too | HJ :92 [2], [3] | MX149 |
| A blank title, a title on two lines and a blank description, on the PUT | The constructor of `HomeHobby`, used by the POST too | HC :166 [2], [4], [6] | MX110, MX112 |

## Limits

Two requests at the same time, without a lock. As for the steps, these cases are
deduced from the code, not tested:

- Two DELETE of the same main hobby can give a 500 for one of them, instead of a 404.
- Two POST can exceed 10 main hobbies, and give two of them the same position: each reads the list before the other is committed.
- An order can write back the old texts of a main hobby updated in the meantime: Hibernate updates every column of a changed row.

What the tests cannot see:

- The unreadable JSON has no mutation of its own on the route of the order, as in group 1. HO sends none; HS :144 [7] sends one without the cookie, and was red by MX156 only, which opens the route (400 instead of 401). That it is answered 400 with the cookie is deduced: the handler is the one of the bubbles, proven in slice 11d (MW253).
- MX146 empties the constructor of `AdminOrderRequest`, so it removes all the checks of the list at once. HO sends one list that they refuse, the same id twice; each check is proven apart in slice 11d, on the route of the bubbles, with the same record.
- A startup refused with 11 main hobbies was not played: HR proves the refusal of the reader, and SL the stop of the startup with 21 steps. That 11 main hobbies stop the startup too is deduced.
- "Unreadable body" and "invalid id" are not ordered by a test (R42): both give the same 400 `invalid_request`.
- H2 quotes no value when it refuses a CHECK. So HF :131 proves only that our code does not write a text it has read (MX141), not that a message of the database stays inside. That is proven by HX, where H2 quotes the witness.
- The body of the 403 is empty in HS, because MockMvc does not go through `/error`. The real body will be read with curl at the closing of the slice. Read there: `timestamp`, `status`, `error` and `path` only (group 3, "The 403 and the 401").

## Debt

- The private helpers that build the masked texts, `recordsSince`, `rows` and `masked`, are copied in three more classes, HF, HK and HX.

# Slice 11d2 requirements traceability, group 3

Date: 2026-12-30
Slice: 11d2 (admin writes of the steps and of the main hobbies), group 3
(closing: full build, requests sent to the packaged jar, final crossing,
documentation)

## Rule

The rule of group 1 applies. Group 3 adds no requirement and no mutation, and
changes neither the code nor the tests. The decisions of the slice are recorded
in the slice 11d2 amendment of `docs/decisions/0021-admin-home-writes.md`.

## Counts

Whole backend suite, by `./mvnw -o clean verify` (Maven offline): `Tests run:
2165, Failures: 0, Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`; 203
surefire reports. These are the counts of the end of group 2.

## Crossing

The crossing of every assertion added by the slice with the reds of the 160
runs was made again, on the tests as they are at the end of group 2, and gave
the same result: 128 assertions, 124 seen red by an assertion failure, 0 seen
red by an error only, 4 never red, 0 red outside an assertion, 53 reds in tests
that the slice did not change, 571 failures in all and no error.

## Requests to the packaged jar

`OBSERVE` on 2026-12-30. The jar of the full build was started on a new
database, with dummy values only, and requested with curl 8.18.0 over plain
HTTP on `localhost`. At the startup, `GET /api/home` answered 503 once, then
200.

Curl read its cookie file and wrote it again at each request, so a cookie
cleared by an answer was gone from the next request. The CSRF header held the
token found in that file; without the cookie, no header was sent.

"T" marks a request sent right after its own `GET /api/auth/csrf`, which
answered 204 each time. The paths are under `/api/admin/home`, except those
that start with `/api`. The bodies hold a fixed marker in every text. An unknown
id is one that no row has.

| # | Request | Answer |
| --- | --- | --- |
| 1 | `GET /api/auth/csrf` | 204, CSRF cookie |
| 2 | `POST /api/auth/login` | 204, session cookie, CSRF cookie cleared |
| 3 | `GET` | 200, the 7 steps and the 2 main hobbies of the initial content, with their ids |
| 4 | T, `POST /steps`, 8 values, spaces around the title | 201, `id` and the 8 values, title without these spaces |
| 5 | T, `PUT /steps/{id}`, `type`, `title` and `startYear` only | 204, empty |
| 6 | T, `PUT /order/steps`, the new step first | 204, empty |
| 7 | `GET /api/home`, without a cookie | 200, 8 steps, the new one first, its values left out in 5 at `null`, no id |
| 8 | T, `POST /steps`, end year before the start year | 400 `invalid_content`, `step.endYear`, `end_before_start` |
| 9 | T, `PUT /steps/{id}`, same year, end month before the start month | 400 `invalid_content`, `step.endMonth`, `end_before_start` |
| 10 | T, `PUT /steps/{id}`, unknown id | 404 `step_not_found` |
| 11 | T, `PUT /order/steps`, one id missing | 409 `stale_order` |
| 12 | T, `DELETE /steps/{id}` | 204, empty |
| 13 | T, the same `DELETE` | 404 `step_not_found` |
| 14 | T, `POST /hobbies` | 201, `id` and the 2 texts |
| 15 | T, `PUT /hobbies/{id}` | 204, empty |
| 16 | T, `PUT /order/hobbies`, the new main hobby first | 204, empty |
| 17 | `GET /api/home`, without a cookie | 200, 3 main hobbies, the new one first with the texts of 15, the 7 initial steps in their order, no id |
| 18 | T, `DELETE /hobbies/{id}`, unknown id | 404 `hobby_not_found` |
| 19 | T, `PUT /order/hobbies`, one id missing | 409 `stale_order` |
| 20 to 26 | T, `POST /hobbies`, seven times | 201 each, `id` and the 2 texts, up to 10 main hobbies |
| 27 | T, `POST /hobbies` | 409 `limit_reached` |
| 28 | T, `DELETE /hobbies/{id}` | 204, empty |
| 29 | T, `POST /steps`, both cookies, without the CSRF header | 403, no cookie set |
| 30 | T, `PUT /order/hobbies`, both cookies, without the CSRF header | 403, no cookie set |
| 31 | T, `POST /steps`, valid CSRF token, without a session | 401 `unauthorized` |
| 32 | T, `POST /hobbies`, valid CSRF token, without a session | 401 `unauthorized` |
| 33 | `GET /api/auth/csrf` | 204, a token is in the file |
| 34 | `GET` | 200, CSRF cookie cleared |
| 35 | `POST /hobbies`, so without the CSRF cookie nor its header | 403, new CSRF cookie |
| 36 | `GET /api/auth/csrf` | 204, no cookie set: the token of 35 is kept |
| 37 | The same `POST` as 35 | 201, `id` and the 2 texts |
| 38 | `GET` | 200, the 7 initial steps, 10 main hobbies, nothing of the refused requests |
| 39 | `GET /api/home`, without a cookie | 200, the same content, no id |

The output held 50 lines, none at WARN or ERROR and no stack. None held a text
that was sent, the unknown id, the e-mail of the profile, the login, the
password, its hash, the JWT secret, the GitHub token, nor a session or CSRF
token. The same search found the marker and the tokens in the raw answers, so
it does see them when they are there.

### The 403 and the 401

The body of the 403 of request 29, with an example timestamp. Those of 30 and
35 differ by their `path` only:

```json
{"timestamp":"2026-01-01T00:00:00.000Z","status":403,"error":"Forbidden","path":"/api/admin/home/steps"}
```

It holds neither message, nor stack, nor a value that was sent. The body of the
401 of requests 31 and 32 is `{"error":"unauthorized"}`. The five answers carry
the CSP, `Referrer-Policy: no-referrer`, `X-Content-Type-Options: nosniff`,
`X-Frame-Options: DENY` and `Cache-Control: no-cache, no-store, max-age=0,
must-revalidate`.

### The CSRF token

Requests 33 to 37 show what ADR 0021 had deduced: a token is asked for, another
authenticated request clears the cookie, and the write that follows gets a 403.
With a token asked for just before it, the same write is accepted.

ADR 0016 had deduced two facts from the bytecode of Spring Security. Both were
observed here:

- **A 403 sets a new CSRF cookie only when the request carried none.** 29 and 30 carried one, and their 403 sets nothing; 35 carried none, and its 403 sets one.
- **`GET /api/auth/csrf` keeps a token that is already there, and sets no cookie.** 36 keeps the token of 35. The `GET` before 30, the one before 32 and 33 set nothing either.

## Limits

- Curl imitates the clearing of the cookie; it is not a browser. The sequence remains to be checked in a real one, in slice 11e.
- The search of the output proves nothing for the presentation of the profile: that text holds accents, which the log may write in another form (deduced). R54 of slice 11d covers it, with a witness without accents.
- The years and the months sent were not searched for in the output, where they could not be told from the dates of the lines.
- Two requests at the same time are still not tested, for the steps as for the main hobbies: see the limits of groups 1 and 2.
