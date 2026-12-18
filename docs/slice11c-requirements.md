# Slice 11c requirements traceability

Date: 2026-12-18
Slice: 11c (public read of the home page content), group 1 (the read service
and its response, R1 to R8 below)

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
