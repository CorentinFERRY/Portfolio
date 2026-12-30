# Slice 11b requirements traceability

Date: 2026-12-14, groups 2 to 4 on 2026-12-16, group 5 on 2026-12-17
Slice: 11b (persistence of the home page content), group 0 (validation rules
of the text, `ContentRules`, R1 to R11 below), group 1 (the home profile,
its table and its log guard, R12 to R28 in "Group 1" below), group 2 (the
home bubbles, their table and the database refusals kept out of the logs, R29
to R52 in "Group 2" below), group 3 (the steps of the timeline and their
table, R53 to R82 in "Group 3" below), group 4 (the main hobbies and their
table, R83 to R98 in "Group 4" below) and group 5 (the initial content and the
first filling of an empty database, R99 to R117 in "Group 5" below)

## Rule

Every row names at least one executable test, as `Classe#methode`. Test
method counts come from grep of the `@Test`, `@ParameterizedTest` and
`@RepeatedTest` annotations. Executed case counts come from the `<testcase>`
elements of the Maven surefire reports, per class. No commit hash is recorded
here, and no tracked document refers to an untracked file. The Mutation
column lists only mutations that were observed red. Mutations of slice 11b
are numbered MH1 onwards, without a gap over the whole slice; MH24b, MH80b
and MH83b are additions or replays. Each one was made on a clean tree with
`target/surefire-reports` emptied (`./mvnw -o clean test
-DtrimStackTrace=false -Dtest=ContentRulesTest,ContentRulesLeakTest`), only
those two test classes were run, the cause was read in the report, then the
file was restored with `git restore --worktree` and `git diff` was empty
again.

Each red was attributed to an assertion by the last stack frame under
`src/test`, which is the test method at the line that calls the assertion or
its helper. A case outside that rule was reported, never guessed. A
`ContentRuleViolation` raised inside an acceptance assertion is counted
apart, as seen red by error: an acceptance test can only turn red that way
when a rule refuses too much. The final crossing, over 84 runs, gives 48
assertions added by the group: 41 seen red, 7 seen red by error only (the
acceptance assertions at `ContentRulesTest` lines 136, 143, 160, 342, 356,
409 and 466), 0 never red, 0 outside the rule, 0 other error.

The leak witness is fixed, starts with the marker `rq11bprobe`, and is
searched whole, by marker and by a fragment of its suffix, ignoring case, in
the message, `toString`, stack trace of the violation and in the captured
output. Case names never quote it, and failure messages mask it.

## Counts

Backend, the 2 test classes added by group 0:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `ContentRulesTest` | 15 | 25 | 0 | 171 |
| `ContentRulesLeakTest` | 0 | 1 | 0 | 14 |
| Group 0 total | 15 | 26 | 0 | 185 |

Whole backend suite (`./mvnw -o test`): `Tests run: 849, Failures: 0,
Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`; 93 surefire reports
holding 849 `<testcase>` elements, none with a `<failure>` or an `<error>`.
The group 0 delta is 185 cases over the slice 11 baseline of 664 cases. No
existing test was changed.

## Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R1 | A value is normalized: CRLF becomes LF, the value is composed to NFC, and `Character.isWhitespace` characters and Zs separators (U+00A0, U+2007, U+202F, U+3000) are stripped at the edges only; a no-break space inside the value is kept | `ContentRulesTest#stripsSurroundingWhitespace`, `#stripsSurroundingWhitespaceAndLineFeedsOfText`, `#stripsSpaceSeparatorsAtTheEdges` (4 cases), `#keepsNoBreakSpaceInsideTheValue`, `#composesToNfc`, `#convertsCrlfToLf` | MH7 (Zs no longer stripped: U+00A0, U+2007, U+202F red, U+3000 green since `isWhitespace` strips it); MH8 (only Zs stripped); MH9 (unstripped value returned); MH11 (NFC removed); MH12 (NFKC instead of NFC: `Saint Malo` with a plain space); MH13 (CRLF replaced by a space) | Proven |
| R2 | A required value that is `null` is refused (`missing`); a value empty after normalization is refused (`blank`); an optional value that is `null` is returned as `null` | `ContentRulesTest#rejectsMissingRequiredValue` (3), `#rejectsBlankValue` (9), `#returnsNullForAbsentOptionalValue` (4) | MH1 (`NullPointerException` instead of `missing`); MH2 (blank check removed: 6 accepted, e-mail `email`, LinkedIn and CV `not_https`, since `new URI("")` is accepted); MH3 to MH6 (`""` returned for each optional kind); MH7, MH8 (one blank case each) | Proven |
| R3 | The length is counted in code points, after normalization and stripping, with the maximum included (`too_long` above it) | `ContentRulesTest#acceptsExactlyMaxCodePointsOnALine`, `#acceptsExactlyMaxCodePointsInAText`, `#rejectsOneCodePointOverMax` (2), `#countsLengthAfterNfc`, `#countsLengthAfterStripping` | MH14 (length check removed: 6 accepted); MH15 (`>=`: 7 acceptances refused, line and text both); MH16 (length in `char`: line and text both); MH9; MH10 (length of the unstripped value); MH11 (length before NFC) | Proven |
| R4 | A one-line value refuses LF (`line_break`); a text value keeps LF, required or optional; a CR left after the CRLF conversion is refused everywhere (`carriage_return`) | `ContentRulesTest#rejectsLineBreakInSingleLine` (4), `#keepsLineBreakInText` (2), `#rejectsLoneCarriageReturn` (4) | MH21 (LF check removed); MH22, MH23 (one-line methods made multiline); MH24 (required text made one-line); MH24b (optional text made one-line); MH25 (LF replaced by a space); MH26 (CR check removed: `control_character` instead); MH27 (CR accepted); MH13 | Proven |
| R5 | Every code point is checked before the edges are stripped: Cc (`control_character`), Cf (`format_character`), Cs (`lone_surrogate`), Zl and Zp (`line_separator`) are refused, also at the edges | `ContentRulesTest#rejectsControlCharacters` (10), `#rejectsControlCharacterAtTheEdges` (2), `#rejectsFormatCharacters` (12), `#rejectsEmojiJoinedByZwj`, `#rejectsLoneSurrogates` (8), `#rejectsLineAndParagraphSeparators` (8) | MH28 (Cc), MH30 (Cf), MH31 (Cs; `Normalizer` keeps the lone half), MH32 (Zl and Zp), MH33 (Zp only) removed; MH29 (check moved after the stripping: the 9 edge cases accepted) | Proven, with the limit R5 |
| R6 | A link that is not on the relative CV path is an https URL: unparsable or without a host is refused (`not_a_url`), another scheme is refused (`not_https`), a user info part is refused (`user_info`); scheme and host are compared ignoring case | `ContentRulesTest#rejectsUnparsableUrl` (7), `#rejectsNonHttpsUrl` (6), `#rejectsUserInfo` (3), `#acceptsUpperCaseSchemeAndHost` (2) | MH34 (`not_https` for an unparsable link); MH35 (null host accepted: `NullPointerException` for LinkedIn, CV accepted); MH36 (scheme check removed); MH37 (scheme compared with case); MH38 (user info accepted); MH51 | Proven |
| R7 | A LinkedIn link has the host `linkedin.com` or `www.linkedin.com`, no explicit port (`linkedin_host`), a path `/in/` followed by a handle (`linkedin_path`), and at most 255 code points | `ContentRulesTest#acceptsLinkedInProfiles` (4), `#rejectsLinkedInOver255CodePoints`, `#rejectsOtherLinkedInHosts` (6), `#rejectsOtherLinkedInPaths` (6) | MH17, MH18 (maximum 254 and 256); MH39, MH40 (one host removed); MH41 (`endsWith("linkedin.com")`); MH42 (port accepted); MH43 (host compared with case); MH44 (`/in/` prefix removed); MH45 (empty handle accepted) | Proven, with the survivor MH46 |
| R8 | A CV link is either a root-relative path made of ASCII letters, digits and `._~/-`, without `//` or `..` (`relative_path`), or an https URL under R6; at most 255 code points | `ContentRulesTest#acceptsCvLinks` (5), `#rejectsCvLinkOver255CodePoints`, `#rejectsUnsafeRelativePaths` (12), `#rejectsCvLinkWithoutSlashOrHttps` (3) | MH17, MH18; MH47 (`//` accepted); MH48 (`..` accepted); MH49 (character list removed); MH50 (relative branch removed); MH51 (https branch refused); MH52 (`~` removed); MH53 (digits removed); MH35 (CV without a host or opaque accepted) | Proven |
| R9 | An e-mail has exactly one `@`, a local part of 1 to 64 characters among ASCII letters, digits and `._+-`, without a dot at its edges or two dots, a domain of ASCII letters, digits, dots and hyphens with at least one dot, no empty label and no hyphen at a label edge, and at most 254 code points (`email`, `too_long`) | `ContentRulesTest#acceptsSimpleEmails` (5), `#rejectsEmailOver254CodePoints`, `#rejectsMalformedEmails` (25) | MH19, MH20 (maximum 253 and 255); MH54 (no `@`: `StringIndexOutOfBoundsException`); MH56 (domain characters); MH57 (MH55 and MH56 together: two `@` accepted); MH58 to MH63 (local part rules); MH64 to MH68 (domain rules); MH69 to MH71 (allowed characters); MH72, MH73 (local part maximum 63 and 65) | Proven, with the survivor MH55 |
| R10 | A violation carries the field and the rule; its message is `<field>: <code>`; the codes are a fixed contract, in this order: `missing`, `blank`, `too_long`, `line_break`, `carriage_return`, `control_character`, `format_character`, `lone_surrogate`, `line_separator`, `not_a_url`, `not_https`, `user_info`, `linkedin_host`, `linkedin_path`, `relative_path`, `email`, then `out_of_range` and `duplicate`, added by group 2, then `end_before_start`, added by group 3 (19 codes) | `ContentRulesTest#violationNamesFieldAndRule`, `#ruleCodesAreTheContract`; the field and rule checks of every refusal case | MH74 (message separator); MH75 (wrong field: 135 red); MH76 (wrong rule: 146 red); MH77 (one code renamed, artificial); MH78 (two rules swapped); MH155 (`email` and `out_of_range` swapped); MH190 (`out_of_range` and `duplicate` swapped); MH309 (`duplicate` and `end_before_start` swapped) | Proven |
| R11 | A refused value never leaves the rules: not in the message, `toString`, stack trace, cause or suppressed exceptions of the violation, nor in the output; no failure message shows it unmasked | `ContentRulesLeakTest#violationLeaksNothing` (14 cases, one per refusing rule) | MH79 (value in the message: masked `<witness>`, witness found in no report); MH80b (parser exception chained as the cause: masked message, witness 0); MH81 (parser exception added as suppressed); MH82 (value printed: masked failure message, the witness only in the `<system-out>` of the report and in the Maven log, by the mutation's own print); MH83b (the places to search emptied, artificial) | Proven |

## Mutations

| # | Mutation | Verdict |
| --- | --- | --- |
| MH1 | `required` accepts `null` | red, as announced |
| MH2 | blank check removed | red, as announced |
| MH3 to MH6 | `""` instead of `null` for each optional kind | red, as announced |
| MH7, MH8 | edge spaces reduced to `isWhitespace`, then to Zs | red, as announced |
| MH9 | unstripped value returned | red, as announced |
| MH10 | length of the unstripped value | red by error, as announced |
| MH11, MH12 | NFC removed, NFKC instead | red, as announced |
| MH13 | CRLF replaced by a space | red, as announced |
| MH14 to MH16 | length check removed, `>=`, length in `char` | red, as announced |
| MH17 to MH20 | link and e-mail maximums moved by one | red, as announced |
| MH21 to MH27, MH24b | line break and CR rules | red, as announced |
| MH28 to MH33 | refused character categories, check order | red, as announced |
| MH34 to MH38 | https URL rules | red, as announced |
| MH39 to MH45 | LinkedIn host, port and path | red, as announced |
| MH46 | `path == null` removed from the LinkedIn path check | survivor, equivalent |
| MH47 to MH53 | CV link rules | red, as announced |
| MH54 | `at < 0` removed | red, as announced |
| MH55 | single `@` check removed | survivor, double defence |
| MH56 to MH73 | e-mail rules, MH57 being MH55 and MH56 together | red, as announced |
| MH74 to MH79 | violation, codes, value in the message | red, as announced |
| MH80 | cause chained, played before the cause check was masked | defect of the test observed, excluded from the crossing |
| MH80b | MH80 replayed on the corrected test | red, as announced, witness 0 |
| MH81, MH82 | suppressed exception, value printed | red, as announced |
| MH83 | places to search removed (artificial) | red, excluded from the crossing |
| MH83b | MH83 with blank lines | red, as announced |

## Survivors

- MH46 is equivalent. Only an opaque URI has a null raw path, and an opaque
  URI also has a null host, so `httpsUri` refuses it before the path check
  (`not_a_url`). The check is kept as a guard of the path read.
- MH55 is a double defence. A second `@` is already refused by the character
  list of the domain. MH57, which removes both checks, is red on the two
  cases with two `@` and on the e-mail leak case.

## Limits

- `LIMITE` R5: an emoji built with a zero width joiner, such as U+1F469
  U+200D U+1F4BB, is refused, since U+200D is a format character
  (`ContentRulesTest#rejectsEmojiJoinedByZwj`).
- `LIMITE` R5: the refused characters are LF on one line, a CR left after
  the CRLF conversion, the Cc controls (tested: U+0000, tab, U+001B, U+007F,
  U+0085, U+001F), the Cf format characters (tested: U+00AD, U+200B, U+200D,
  U+202E, U+2066, U+FEFF), the lone surrogates, U+2028 and U+2029.
- `LIMITE` (no caller): `ContentRules` has no caller in production code
  before group 1, which applies it to the profile.
- MH80 was played on the leak test before its cause check was rewritten: the
  old `assertNull` printed the cause, whose message quoted the witness
  unmasked in the report and the log. The check now masks its message, and
  MH80b proves it. MH80 is excluded from the crossing, since its line no
  longer holds an assertion.
- MH83 removed four lines of the leak test, which moved its assertion from
  line 59 to line 55 and put its reds outside the crossing rule. MH83b
  replaces the four lines with blank lines and is red at line 59. MH83 is
  excluded from the crossing.
- Tests green when written, against the skeleton (25 of the first 181
  cases), each with the mutations that turned it red:
  - `ContentRulesTest#keepsNoBreakSpaceInsideTheValue` (1): MH12.
  - `#returnsNullForAbsentOptionalValue` (4): MH3 (optional line), MH4
    (optional text), MH5 (LinkedIn), MH6 (CV link).
  - `#acceptsExactlyMaxCodePoints` (1): replaced by the line and text tests
    below, which MH15 and MH16 prove.
  - `#keepsLineBreakInText` (1, required text): MH24 (by error), MH25.
  - `#acceptsUpperCaseSchemeAndHost` (2, by error): LinkedIn by MH37, MH40
    and MH43; CV link by MH37 and MH51.
  - `#acceptsLinkedInProfiles` (4, by error): www host by MH40, bare host by
    MH39, trailing slash by MH40, 255 code points by MH15, MH17 and MH40.
  - `#acceptsCvLinks` (5, by error): file at the root by MH50, file in a
    folder by MH50 and MH53, tilde by MH50 and MH52, 255 code points by
    MH15, MH17 and MH50, https URL by MH51.
  - `#acceptsSimpleEmails` (5, by error): dotted local part by MH70, plus tag
    by MH69, upper case by MH71, 64 code points local part by MH72, 254 code
    points by MH15, MH19 and MH72.
  - `#violationNamesFieldAndRule` (1): MH74 (message), MH75 (field), MH76
    (rule).
  - `#ruleCodesAreTheContract` (1): MH77, MH78.
- Tests added after the implementation, green when written:
  - `ContentRulesTest#acceptsExactlyMaxCodePointsOnALine` and
    `#acceptsExactlyMaxCodePointsInAText`, which replace
    `acceptsExactlyMaxCodePoints`: MH15 and MH16 (by error), each test red
    on its own.
  - `#keepsLineBreakInText`, case `optional text`: MH24b (by error), MH25.
  - `#rejectsUnparsableUrl`, cases `cv link, no host` and `cv link, opaque`:
    MH35 (accepted), MH51 (`relative_path` instead of `not_a_url`).
  - `ContentRulesLeakTest#violationLeaksNothing`, the rewritten cause check:
    MH80b (masked message, witness 0).

## Group 1

The rule above applies, with these differences. Each mutation ran only the
test classes named for it, with `-Dtest`; MH129 and MH130 also ran once on
the whole suite, without `-Dtest`, reported as `MH129-full` and
`MH130-full`, and once on `HomeProfileCheckSessionTest` alone, reported as
`MH129-session` and `MH130-session`. MH124 and MH132 change two files, both
restored. The group 1 leak witness starts with the marker `rq11bprofile` and
is searched the same way; it was found in no report and no log line, except
for MH107, whose own print put it in the `<system-out>` of the report and in
the Maven log.

Before the final crossing, the attribution of a red to its test method was
corrected: braces inside a source annotation, such as `@ValueSource(strings
= { ... })` or `@CsvSource({ ... })`, had hidden the `@ParameterizedTest`
annotation, so 49 reds of group 1 were reported outside the rule. With the
correction they are attributed, and the group 0 result is unchanged (48
assertions, the same 7 seen red by error only).

The final crossing, over 136 runs (84 of group 0, 52 of group 1), gives 36
assertions added by group 1: 35 seen red, 1 seen red by error only
(`HomeProfileTest` line 83, `keepsLineBreakInPresentation`), 0 never red, 0
outside the rule. The 10 errors not counted are the reds by error of the two
whole suite runs, `MH129-full` and `MH130-full`: the 4 cases of
`HomeProfileRepositoryTest` and `HomeProfileSchemaTest#rejectsSecondRowWithIdOne`,
whose first insert is refused by the broken `CHECK`.

### Counts

Backend, the 7 test classes added by group 1:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `ProfileCodesTest` | 2 | 0 | 0 | 2 |
| `HomeProfileTest` | 2 | 8 | 0 | 41 |
| `HomeProfileLeakTest` | 0 | 1 | 0 | 11 |
| `HomeProfileSchemaTest` | 2 | 9 | 0 | 47 |
| `HomeProfileRepositoryTest` | 4 | 0 | 0 | 4 |
| `HomeProfileCheckSessionTest` | 0 | 2 | 0 | 8 |
| `HibernateValueLoggingLevelGuardTest` | 0 | 1 | 0 | 2 |
| Group 1 total | 10 | 21 | 0 | 115 |

Whole backend suite (`./mvnw -o clean test`): `Tests run: 964, Failures: 0,
Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`; 100 surefire reports
holding 964 `<testcase>` elements, none with a `<failure>` or an `<error>`.
The group 1 delta is 115 cases over the group 0 total of 849 cases. No
existing test was changed.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R12 | The codes are a fixed contract, in this order: status `SEEKING_APPRENTICESHIP`, `SEEKING_JOB`, `IN_APPRENTICESHIP`, `EMPLOYED`, `IN_TRAINING`; availability `AVAILABLE_NOW`, `AVAILABLE_LATER`, `UNAVAILABLE` | `ProfileCodesTest#statusCodesAreTheContract`, `#availabilityCodesAreTheContract` | MH84 (`RETIRED` added, artificial; also refused by the `CHECK`); MH85 (two codes swapped) | Proven |
| R13 | Each text field accepts its maximum in code points and refuses one more with `too_long` under its own name: location 80, title 120, presentation 2000, availabilityNote 80, workRhythm 200 | `HomeProfileTest#acceptsMaxCodePoints` (5), `#rejectsOneCodePointOverMax` (5) | MH94 to MH98 (each maximum +1); MH99 (title maximum 119); MH86 (location rule removed); MH87 | Proven |
| R14 | Each field has its kind of rule: the one-line fields refuse LF, presentation keeps it, the e-mail is refused as `email`, LinkedIn as `linkedin_host`, the CV link as `relative_path` | `HomeProfileTest#rejectsLineBreak` (4), `#keepsLineBreakInPresentation`, `#rejectsByTheFieldRule` (3) | MH86; MH89 (presentation made one-line: red by error); MH90 (note made a text); MH91 (e-mail as a line); MH92 (LinkedIn with the CV rule); MH93 (CV link with the LinkedIn rule) | Proven |
| R15 | The normalized value is kept, each in its own field | `HomeProfileTest#storesNormalizedValue` (8) | MH86; MH103 (title and location assignments swapped); MH126 (`title()` returns the location) | Proven |
| R16 | A required value that is `null` is refused as `missing`: 4 texts and the 2 codes | `HomeProfileTest#rejectsMissingRequiredValue` (6) | MH86; MH88 (location made optional); MH100, MH101 (null checks of the codes removed); MH102 (status refused under the availability name) | Proven |
| R17 | An optional value that is `null` stays `null`; `""` is refused as `blank` | `HomeProfileTest#keepsAbsentOptionalValue` (4), `#rejectsEmptyOptionalValue` (4) | MH104 (note made required: red by error); MH105 (`null` LinkedIn stored as `""`) | Proven, with the limit R17 |
| R18 | A refused profile value never leaves the entity: not in the message, `toString`, stack trace, cause or suppressed exceptions of the violation, nor in the output; no failure message shows it unmasked | `HomeProfileLeakTest#profileViolationLeaksNothing` (11) | MH131 (location rule removed: no violation); MH87 (field and rule); MH107 (value printed); MH108 (cause chained, masked); MH109 (suppressed exception); MH110 (places to search emptied, artificial) | Proven |
| R19 | The id is set to 1 by the constructor; the table refuses another id (`23513`) and a second row (`23505`); the valid row is accepted | `HomeProfileTest#newProfileHasIdOne`, `HomeProfileSchemaTest#acceptsValidRow`, `#rejectsIdOtherThanOne` (2), `#rejectsSecondRowWithIdOne` | MH106 (id 2); MH111 (`ck_home_profile_id` removed); MH112 (`pk_home_profile` removed, `ddl-auto=validate` still starts); MH129-full, MH130-full | Proven |
| R20 | A JPA round trip gives back every field, the absent optionals as `null` | `HomeProfileRepositoryTest#roundTripKeepsEveryField`, `#roundTripKeepsAbsentOptionals` | MH126 | Proven |
| R21 | Each field is stored in its own column, and the codes by their name | `HomeProfileRepositoryTest#storesEachFieldInItsColumn`, `#storesEnumsByName` | MH125 (LinkedIn and CV columns swapped); MH132 (`ORDINAL` in a `TINYINT` column: `4` instead of `IN_TRAINING`) | Proven, with the survivors MH123 and MH124 |
| R22 | The status `CHECK` accepts every Java constant and refuses an unknown, lower case or empty code (`23513`) | `HomeProfileSchemaTest#acceptsEveryStatusCode` (5), `#rejectsUnknownStatusCode` (3) | MH113 (`EMPLOYED` branch removed); MH115 (`CHECK` removed); MH84; MH129-full | Proven |
| R23 | The same for the availability | `HomeProfileSchemaTest#acceptsEveryAvailabilityCode` (3), `#rejectsUnknownAvailabilityCode` (3) | MH114 (`UNAVAILABLE` branch removed); MH116 (`CHECK` removed); MH129-full, MH130-full | Proven |
| R24 | `NULL` is refused in the 7 required columns (`23502`) and accepted in the 4 optional ones | `HomeProfileSchemaTest#rejectsNullRequiredColumn` (7), `#acceptsNullOptionalColumn` (4) | MH120 (`NOT NULL` of title removed); MH121 (note made `NOT NULL`) | Proven |
| R25 | Each text column is `VARCHAR` of twice the Java limit, written as a literal (160, 160, 240, 4000, 508, 510, 510, 400), and the code columns are `VARCHAR(32)` | `HomeProfileSchemaTest#columnLengthsAreTwiceTheJavaLimits` (10) | MH117 (161); MH118 (4001); MH119 (80) | Proven |
| R26 | Each text column accepts its limit in astral code points (2n UTF-16 units) by JDBC | `HomeProfileSchemaTest#acceptsLimitInAstralCodePoints` (8) | MH119 (location `VARCHAR(80)`) | Proven |
| R27 | `org.hibernate.orm.jdbc.bind` and `org.hibernate.orm.jdbc.extract`, which write every bound and read value at TRACE, run strictly above TRACE in production | `HibernateValueLoggingLevelGuardTest#productionKeepsValueLoggersAboveTrace` (2) | MH127 (`bind` at TRACE); MH128 (`extract` at TRACE); replaced by MH354 and MH355 in group 5, since the line of the assertion changed: the reports of MH127 and MH128 are excluded from the crossing | Proven |
| R28 | The `CHECK` constraints of `home_profile` stay valid once the session that created the table is closed | `HomeProfileCheckSessionTest#statusCheckOutlivesTheCreatingSession` (5), `#availabilityCheckOutlivesTheCreatingSession` (3) | MH129-session, MH130-session (`CHECK` written with `IN`: the 8 cases refused, `23514`) | Proven |

### Mutations

| # | Mutation | Verdict |
| --- | --- | --- |
| MH84 | `RETIRED` added to `ProfileStatus` (artificial) | red, as announced |
| MH85 | two availability codes swapped | red, as announced |
| MH86 | location rule removed, raw value kept | red, as announced |
| MH87 | location and title field names swapped | red, as announced |
| MH88 | location made optional | red, as announced |
| MH89 | presentation made one-line | red, as announced (27 reds for 30 predicted: 3 cases set a presentation without LF) |
| MH90 to MH93 | rule of the note, e-mail, LinkedIn and CV link changed | red, as announced |
| MH94 to MH99 | text maximums moved by one | red, as announced |
| MH100 to MH102 | null checks of the codes removed, wrong field name | red, as announced |
| MH103 | title and location assignments swapped | red, as announced |
| MH104, MH105 | note made required, `null` LinkedIn stored as `""` | red, as announced |
| MH106 | id 2 | red, as announced |
| MH107 to MH109 | value printed, chained as the cause, added as suppressed | red, as announced, failure messages masked |
| MH110 | places to search emptied (artificial) | red, as announced |
| MH111, MH112 | id `CHECK` and primary key removed | red, as announced |
| MH113, MH114 | one `WHEN` branch removed from each code `CHECK` | red, as announced |
| MH115, MH116 | each code `CHECK` removed | red, as announced |
| MH117 to MH119 | column lengths changed | red, as announced |
| MH120, MH121 | `NOT NULL` removed, added | red, as announced |
| MH122 | status as `ORDINAL` | context refused at startup by `ddl-auto=validate`, excluded from the crossing |
| MH123 | status as `ORDINAL` with `@JdbcTypeCode(SqlTypes.VARCHAR)` | survivor, equivalent |
| MH124 | MH123 with the status `CHECK` removed | survivor, equivalent |
| MH125, MH126 | LinkedIn and CV columns swapped, `title()` returns the location | red, as announced |
| MH127, MH128 | each value logger at TRACE | red, as announced |
| MH129, MH130 | each code `CHECK` written with `IN` | green on `HomeProfileSchemaTest` alone; red on the whole suite and on `HomeProfileCheckSessionTest` alone |
| MH131 | MH86 replayed on `HomeProfileLeakTest` | red, as announced |
| MH132 | status as `ORDINAL` in a `TINYINT` column, status `CHECK` removed | red, as announced |

### Survivors

- MH123 is equivalent. With `@JdbcTypeCode(SqlTypes.VARCHAR)`, Hibernate
  binds an `ORDINAL` enum as its name: `storesEnumsByName`, which reads the
  column by JDBC, finds `IN_TRAINING`. MH124 confirms it without the status
  `CHECK`. MH132, with a `TINYINT` column, is red on the same assertion.
- MH129 and MH130 are green on `HomeProfileSchemaTest` alone: the connection
  that ran `schema.sql` stays open in the pool of the only Spring context,
  so the defect of H2 2.4.240 does not show. They are red on the whole suite,
  where other contexts close first, and on `HomeProfileCheckSessionTest`
  alone, which closes the creating session by plain JDBC. R28 makes that
  proof independent of the order of the tests.

### Limits

- `LIMITE` R17: `HomeProfileTest#rejectsEmptyOptionalValue` was seen red
  only by MH89 and MH93, through another field of the same profile; no
  mutation of the group targets the `blank` refusal of an optional profile
  value, which is the group 0 rule proven by MH2.
- `LIMITE` R28: the defect is the one of H2 2.4.240, seen with `IN` and with
  `OR`, rewritten to `IN`; the `CHECK` constraints are written with `CASE`.
  The decision is recorded at group 5.
- MH122 is excluded from the crossing: the context stops before any test
  method (`found [character varying], but expecting [tinyint]`), so its 4
  errors have no frame in a test method.
- Tests green when written, each with the mutations that turned it red:
  `HomeProfileCheckSessionTest` (8 cases), MH129-session and MH130-session.

## Group 2

The rule above applies, with these differences. Each mutation ran only the
test class that targets it, with `-Dtest`; MH133 and MH134 ran the two
classes of R29 and R30, MH164 ran `HomeBubbleSchemaTest` and
`HomeBubbleRefusalLoggingTest`, and MH186 ran `HomeBubblesTest` and
`HomeBubblesLeakTest`. MH179 changes two files, both restored. MH192 and
MH193 were added after a first crossing, which had left 5 assertions never
red; they were played before MH186 to MH191 and MH194 to MH205.

Group 2 has two leak witnesses, searched the same way as the others. The
profile refused by the database starts with the marker `rq11brefusal`, the
bubble tests share the marker `rq11bbubble`. They were found in no report and
no log line, except for the mutations that write them on the output
themselves: MH133, MH134 and MH185 (Hibernate logs the database message),
MH181 and MH194 (the value printed). The failure messages mask them.

The final crossing, over 208 runs (84 of group 0, 52 of group 1, 72 of group
2), gives 70 assertions added by group 2: 70 seen red, 0 seen red by error
only, 0 never red, 0 outside the rule. Over the whole slice, 154 assertions:
146 seen red, the same 8 seen red by error only, 0 never red. The 10 errors
not counted are still those of `MH129-full` and `MH130-full`.

### Counts

Backend, the 11 test classes added by group 2:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `HibernateErrorLoggingLevelGuardTest` | 1 | 0 | 0 | 1 |
| `HomeProfileRefusalLoggingTest` | 2 | 0 | 0 | 2 |
| `BubbleGroupTest` | 1 | 0 | 0 | 1 |
| `HomeBubbleTest` | 14 | 1 | 0 | 16 |
| `HomeBubbleLeakTest` | 0 | 4 | 0 | 16 |
| `HomeBubbleRefusalLoggingTest` | 1 | 0 | 0 | 1 |
| `HomeBubbleSchemaTest` | 8 | 5 | 0 | 26 |
| `HomeBubbleCheckSessionTest` | 1 | 1 | 0 | 6 |
| `HomeBubbleRepositoryTest` | 6 | 0 | 0 | 6 |
| `HomeBubblesTest` | 9 | 0 | 0 | 9 |
| `HomeBubblesLeakTest` | 4 | 0 | 0 | 4 |
| Group 2 total | 47 | 11 | 0 | 88 |

Whole backend suite (`./mvnw -o clean test`): `Tests run: 1052, Failures: 0,
Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`; 111 surefire reports
holding 1052 `<testcase>` elements, none with a `<failure>` or an `<error>`.
The group 2 delta is 88 cases over the group 1 total of 964 cases. One
existing test was changed, `ContentRulesTest#ruleCodesAreTheContract`, which
gained the codes `out_of_range` and `duplicate`; its class still runs 171
cases.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R29 | `org.hibernate.orm.jdbc.error`, which writes the database message of every refusal at WARN, runs strictly above WARN in production | `HibernateErrorLoggingLevelGuardTest#productionKeepsTheSqlErrorLoggerAboveWarn` | MH133 (`WARN`); MH134 (setting removed: `INFO` inherited) | Proven |
| R30 | A second profile refused by the database (`23505`, whose message quotes the stored row, e-mail included) puts nothing of it in the output of the production configuration | `HomeProfileRefusalLoggingTest#refusedSecondProfileIsNotLogged`, `#productionWarningsReachTheCapturedOutput` (control: a WARN line does reach the captured output) | MH133, MH134 (witness in the output, masked); MH135 (`pk_home_profile` removed: no refusal); MH136 (root logger at `ERROR`: control red) | Proven, with the limit R30 |
| R31 | The group codes are a fixed contract, in this order: `QUALITY`, `LANGUAGE`, `FRAMEWORK`, `TOOL`, `OTHER_HOBBY` | `BubbleGroupTest#groupCodesAreTheContract` | MH153 (`MUSIC` added); MH154 (two codes swapped) | Proven |
| R32 | A bubble without a group is refused (`missing`) | `HomeBubbleTest#rejectsMissingGroup` | MH137; MH150 | Proven |
| R33 | The label is required, on one line: `missing`, `blank`, `line_break` | `HomeBubbleTest#rejectsMissingLabel`, `#rejectsBlankLabel`, `#rejectsLineBreakInLabel` | MH141 (label made optional: `NullPointerException`); MH143; MH140 (label made a text); MH151 | Proven |
| R34 | The label holds at most 40 code points (`too_long` above) | `HomeBubbleTest#acceptsLabelOf40CodePoints`, `#acceptsLabelOf40Emojis`, `#rejectsLabelOf41CodePoints` | MH139 (maximum 39); MH138 (maximum 41); MH151 | Proven |
| R35 | The stored label is stripped and composed to NFC | `HomeBubbleTest#stripsLabel`, `#composesLabelToNfc` | MH143 (stripping removed); MH142 (NFC removed) | Proven |
| R36 | The label key is the normalized label in lower case, whatever the default locale, composed to NFC again | `HomeBubbleTest#labelKeyIsLowerCase`, `#labelKeyComesFromTheNormalizedLabel`, `#labelKeyIgnoresTheDefaultLocale`, `#labelKeyIsComposedAfterLowerCasing` (2) | MH145 (key equal to the label); MH177 (`labelKey()` returns the label); MH146 (key of the raw label); MH144 (`toLowerCase()` with the default locale); MH147 (NFC removed from the key) | Proven |
| R37 | The position is zero or more (`out_of_range`) | `HomeBubbleTest#acceptsPositionZero`, `#rejectsNegativePosition` | MH149 (`<= 0`); MH148 (check removed); MH152 | Proven |
| R38 | Each refusal names its own field: `bubble.group`, `bubble.label`, `bubble.position` | `HomeBubbleTest#rejectsMissingGroup`, `#rejectsMissingLabel`, `#rejectsBlankLabel`, `#rejectsLineBreakInLabel`, `#rejectsLabelOf41CodePoints`, `#rejectsNegativePosition` | MH150, MH151, MH152 (each field name changed) | Proven |
| R39 | A refused bubble never leaks its label: not in the message, `toString`, stack trace, cause or suppressed exceptions of the violation, nor in the output; no failure message shows it unmasked | `HomeBubbleLeakTest#violationTextHoldsNothing` (4), `#violationHasNoCause` (4), `#violationSuppressesNothing` (4), `#outputHoldsNothing` (4) | MH180 (value in the message, masked); MH184 (places to search emptied, artificial); MH182 (cause added); MH183 (suppressed exception added); MH181 (value printed); MH192 (no violation: the 4 tests) | Proven |
| R40 | A duplicate label refused by the database (`23505`, whose message quotes the group and the key) puts nothing of it in the output of the production configuration | `HomeBubbleRefusalLoggingTest#duplicateRefusedByTheDatabaseIsNotLogged` | MH185 (`WARN`: witness in the output, masked); MH164 (no refusal) | Proven, with the limit R30 |
| R41 | `NULL` is refused in every column (`23502`) | `HomeBubbleSchemaTest#rejectsNullColumn` (5) | MH167 to MH170 (`NOT NULL` of the group, label, key and position removed); MH172 (id) | Proven |
| R42 | The group `CHECK` accepts every Java constant and refuses an unknown, lower case or empty code (`23513`) | `HomeBubbleSchemaTest#acceptsEveryGroupCode` (5), `#rejectsUnknownGroupCode` (3) | MH156 (`OTHER_HOBBY` branch removed); MH158 (`ELSE FALSE` removed); MH159 (`CHECK` removed) | Proven |
| R43 | The position `CHECK` accepts 0 and refuses a negative position (`23513`) | `HomeBubbleSchemaTest#acceptsPositionZero`, `#rejectsNegativePosition` | MH161 (`> 0`); MH160 (`CHECK` removed) | Proven |
| R44 | The label and its key are `VARCHAR(80)`, twice the Java limit, and the group `VARCHAR(32)`; both text columns accept 40 astral code points, and the key accepts the lower case of 40 U+0130 | `HomeBubbleSchemaTest#columnLengths` (3), `#acceptsFortyEmojis` (2), `#acceptsKeyOfFortyDottedCapitalI` | MH162 (label `VARCHAR(40)`); MH163 (key `VARCHAR(40)`) | Proven, with the limit R44 |
| R45 | The same key is refused twice in one group and accepted in two groups, whatever the case of the label; the same id is refused twice (`23505`) | `HomeBubbleSchemaTest#rejectsSameKeyInOneGroup`, `#rejectsCaseVariantInOneGroup`, `#acceptsSameLabelInTwoGroups`, `#acceptsCaseVariantInAnotherGroup`, `#rejectsDuplicateId` | MH164 (`UNIQUE` removed); MH165 (`UNIQUE (label_key)`); MH166 (`UNIQUE (bubble_group, label)`); MH171 (`pk_home_bubble` removed); MH172 | Proven |
| R46 | The group `CHECK` stays valid once the session that created the table is closed | `HomeBubbleCheckSessionTest#groupCheckOutlivesTheCreatingSession` (5), `#unknownGroupIsStillRefused` | MH157 (`CHECK` written with `IN`: the 6 cases refused, `23514`) | Proven |
| R47 | A JPA round trip gives back every field; each field is stored in its own column, and the group by its name | `HomeBubbleRepositoryTest#roundTripKeepsEveryField`, `#storesEachFieldInItsColumn`, `#storesGroupByName` | MH193 (`position()` returns 0); MH176 (label and key columns swapped); MH179 (`ORDINAL` in a `TINYINT` column: `3` instead of `TOOL`) | Proven |
| R48 | The bubbles are read sorted by group code, position, then id | `HomeBubbleRepositoryTest#keepsGroupsTogether`, `#sortsByPosition`, `#breaksTiesById` | MH175 (group), MH174 (position), MH173 (id) removed from the sort | Proven |
| R49 | Two bubbles of a list with the same group and the same label key are refused, wherever they stand, as `bubble.label`, `duplicate` | `HomeBubblesTest#rejectsSameLabelInOneGroup`, `#rejectsCaseVariantInOneGroup`, `#rejectsDuplicateSeparatedByAnotherBubble` | MH186 (refusal removed); MH188 (labels compared instead of keys); MH189 (field name changed); MH199 (only the previous bubble compared) | Proven, with the limit R49 |
| R50 | Any other list is accepted: the same label in two groups, distinct labels in one group, one bubble, no bubble | `HomeBubblesTest#acceptsSameLabelInTwoGroups`, `#acceptsDistinctLabelsInOneGroup`, `#acceptsSingleBubble`, `#acceptsNoBubble` | MH187 (group not compared); MH198 (group alone compared); MH200 (condition inverted); MH201 (empty list refused) | Proven |
| R51 | A null list or a null bubble is a programming error: `NullPointerException` from an explicit check, whose message is only the name `bubbles` or `bubble` | `HomeBubblesTest#failsOnNullList`, `#failsOnNullBubble` | MH202 (null list accepted); MH203 (null bubble skipped); MH204, MH205 (explicit check removed: the message of the JVM instead) | Proven |
| R52 | A refused duplicate never leaks its label: same places as R39 | `HomeBubblesLeakTest#violationTextHoldsNothing`, `#violationHasNoCause`, `#violationSuppressesNothing`, `#outputHoldsNothing` | MH191 (value in the message, masked); MH197 (places to search emptied, artificial); MH195 (cause added); MH196 (suppressed exception added); MH194 (value printed); MH186 (no violation: the 4 tests) | Proven |

### Mutations

"Extra red" names a test turned red for the same cause as the targeted one,
announced and accepted before the mutation was played.

| # | Mutation | Verdict |
| --- | --- | --- |
| MH133, MH134 | SQL error logger at `WARN`, then its setting removed | red, as announced, failure messages masked |
| MH135 | `pk_home_profile` removed | red, as announced |
| MH136 | root logger at `ERROR` | red, as announced |
| MH137 | group no longer required | red, as announced |
| MH138, MH139 | label maximum 41, then 39 | red, as announced |
| MH140, MH141 | label made a text, then optional | red, as announced |
| MH142 | NFC removed from `ContentRules` | red, as announced |
| MH143 | stripping removed from `ContentRules` | red, as announced; extra red `labelKeyComesFromTheNormalizedLabel` |
| MH144 | `toLowerCase()` without `Locale.ROOT` | red, as announced |
| MH145 | key equal to the label | red, as announced; extra red: the 3 other tests of the key |
| MH146, MH147 | key of the raw label, then without NFC | red, as announced |
| MH148, MH149 | Java position check removed, then `<= 0` | red, as announced |
| MH150 to MH152 | field name of the group, label and position changed | red, as announced |
| MH153, MH154 | group code added, two codes swapped | red, as announced |
| MH155 | `email` and `out_of_range` swapped | red, as announced |
| MH156 | one `WHEN` branch removed from the group `CHECK` | red, as announced |
| MH157 | group `CHECK` written with `IN` | red on `HomeBubbleCheckSessionTest` alone, as announced |
| MH158, MH159 | `ELSE FALSE`, then the whole group `CHECK` removed | red, as announced |
| MH160, MH161 | position `CHECK` removed, then `> 0` | red, as announced |
| MH162, MH163 | label, then key as `VARCHAR(40)` | red, as announced |
| MH164 | `UNIQUE` removed | red, as announced, on both classes |
| MH165, MH166 | `UNIQUE (label_key)`, then `UNIQUE (bubble_group, label)` | red, as announced |
| MH167 to MH170 | `NOT NULL` of the group, label, key and position removed | red, as announced (group: `23513` from its `CHECK` instead of `23502`) |
| MH171 | `pk_home_bubble` removed | red, as announced |
| MH172 | `pk_home_bubble` and `IDENTITY` removed | red, as announced; extra red `rejectsDuplicateId` |
| MH173 to MH175 | id, position, then group removed from the sort, through an added `@Query` | red, as announced |
| MH176 | label and key columns swapped | red, as announced |
| MH177 | `labelKey()` returns the label | red, as announced; extra red: the 3 other tests of the key |
| MH178 | group as `ORDINAL` | context refused at startup by `ddl-auto=validate`, excluded from the crossing |
| MH179 | group as `ORDINAL` in a `TINYINT` column, group `CHECK` removed | red, as announced; extra red `storesEachFieldInItsColumn` |
| MH180, MH181 | value in the message, value printed | red, as announced, failure messages masked |
| MH182, MH183 | cause, then suppressed exception added, without the value | red, as announced |
| MH184 | places to search emptied, with blank lines (artificial) | red, as announced |
| MH185 | SQL error logger at `WARN`, on the bubble duplicate | red, as announced, failure message masked |
| MH186 | duplicate refusal removed | red, as announced, on both classes |
| MH187, MH188 | group not compared, label compared instead of the key | red, as announced |
| MH189 | field name of the duplicate changed | red, as announced |
| MH190 | `out_of_range` and `duplicate` swapped | red, as announced |
| MH191 | value in the message of the duplicate | red, as announced, failure message masked |
| MH192 | MH148 replayed on `HomeBubbleLeakTest` | red, as announced |
| MH193 | `position()` returns 0 | red, as announced |
| MH194 | value of the duplicate printed | red, as announced, failure message masked |
| MH195, MH196 | cause, then suppressed exception added to the duplicate, without the value | red, as announced |
| MH197 | places to search emptied, with blank lines (artificial) | red, as announced |
| MH198, MH199 | group alone compared, only the previous bubble compared | red, as announced |
| MH200 | duplicate condition inverted | red, as announced |
| MH201 | empty list refused | red, as announced |
| MH202, MH203 | null list accepted, null bubble skipped | red, as announced |
| MH204, MH205 | `Objects.requireNonNull` removed for the list, then for the bubble | red, as announced |

No mutation of group 2 survived.

### Limits

- `LIMITE` R30: only the logs are covered. The exception of a refusal
  (`DataIntegrityViolationException` and its cause) keeps the database
  message, so the value: whoever handles it must neither log it nor return
  it. No endpoint writes the home content in slice 11b; slice 11d must prove
  it on the real output and the HTTP response. Settled in slice 11d (R8, R11,
  R53 and R54 for the profile, R88 for the bubbles).
- `LIMITE` R44: the schema is a net, not the exact limit. It accepts a label
  of 41 to 80 code points of one UTF-16 unit each, which Java refuses.
- `LIMITE` R49: `HomeBubbles.requireDistinct` has no caller in production
  code before the initial data of group 5, and its violation does not say
  which bubble is the duplicate. The `UNIQUE` constraint stays the last
  guard.
- MH178 is excluded from the crossing, like MH122: the context stops before
  any test method (`Schema validation: wrong column type encountered in
  column [bubble_group] in table [home_bubble]`), so its 6 errors have no
  frame in a test method.
- MH182, MH183, MH195 and MH196 add an exception that does not quote the
  value, so that only the targeted test turns red: the stack trace, searched
  by another test, prints the causes and the suppressed exceptions.
- Tests green when written, against the skeletons, each with the mutations
  that turned it red:
  - `HomeProfileRefusalLoggingTest#productionWarningsReachTheCapturedOutput`
    (1): MH136.
  - `HomeBubbleTest#acceptsLabelOf40CodePoints` and
    `#acceptsLabelOf40Emojis` (2): MH139.
  - `HomeBubbleTest#acceptsPositionZero` (1): MH149.
  - `HomeBubblesTest#acceptsSameLabelInTwoGroups` (1): MH187, MH200.
  - `HomeBubblesTest#acceptsDistinctLabelsInOneGroup` (1): MH198, MH200.
  - `HomeBubblesTest#acceptsSingleBubble` (1): MH200.
  - `HomeBubblesTest#acceptsNoBubble` (1): MH201.

## Group 3

The rule above applies, with these differences. Each mutation ran only the
test class that targets it, with `-Dtest`; MH298 ran `HomeStepTest` and
`HomeStepLeakTest`. MH286 changes two files, both restored. MH206 to MH297
and MH311 were played on the code of `feat(home): add the home step entity
and its schema`, MH298 to MH310 and MH312 on that of `feat(home): refuse a
home step that ends before it starts`.

The step tests share two leak witnesses, searched the same way as the others:
a text that starts with the marker `rq11bstep`, and the number 918273645 for
a refused year, month or position. They were found in no report and no log
line, except for the two mutations that write them on the output themselves:
MH291 (the number printed) and MH296 (Hibernate logs the database message).
The failure messages mask them.

The final crossing, over 315 runs (84 of group 0, 52 of group 1, 72 of group
2, 107 of group 3), gives 61 assertions added by group 3: 61 seen red, 0 seen
red by error only, 0 never red, 0 outside the rule. Over the whole slice, 215
assertions: 207 seen red, the same 8 seen red by error only, 0 never red. The
14 errors not counted are the 10 of `MH129-full` and `MH130-full`, and 4 of
MH284.

### Counts

Backend, the 7 test classes added by group 3:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `StepTypeTest` | 1 | 0 | 0 | 1 |
| `HomeStepTest` | 14 | 10 | 0 | 50 |
| `HomeStepLeakTest` | 0 | 4 | 0 | 36 |
| `HomeStepSchemaTest` | 5 | 10 | 0 | 42 |
| `HomeStepCheckSessionTest` | 1 | 3 | 0 | 15 |
| `HomeStepRepositoryTest` | 6 | 0 | 0 | 6 |
| `HomeStepRefusalLoggingTest` | 1 | 0 | 0 | 1 |
| Group 3 total | 28 | 27 | 0 | 151 |

Whole backend suite (`./mvnw -o clean test`): `Tests run: 1203, Failures: 0,
Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`; 118 surefire reports
holding 1203 `<testcase>` elements, none with a `<failure>` or an `<error>`.
The group 3 delta is 151 cases over the group 2 total of 1052 cases. One test
of the previous groups was changed, `ContentRulesTest#ruleCodesAreTheContract`,
which gained the code `end_before_start`; its class still runs 171 cases.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R53 | The type codes are a fixed contract, in this order: `EDUCATION`, `EXPERIENCE` | `StepTypeTest#typeCodesAreTheContract` | MH248 (two codes swapped) | Proven |
| R54 | A step without a type is refused (`missing`) | `HomeStepTest#rejectsMissingType` | MH206; MH239 | Proven |
| R55 | The title is required, on one line: `missing`, `blank`, `line_break` | `HomeStepTest#rejectsMissingTitle`, `#rejectsBlankTitle`, `#rejectsLineBreakInTitle` | MH207 (title made optional); MH208 (title made a text); MH219 (rule removed); MH240 | Proven |
| R56 | The place is optional, on one line: `null` is kept, an empty place is `blank`, a line feed is `line_break` | `HomeStepTest#keepsAbsentPlace`, `#rejectsBlankPlace`, `#rejectsLineBreakInPlace` | MH210 (place made required); MH209 (place made a text); MH220 (rule removed); MH241 | Proven |
| R57 | The detail is optional and may hold line feeds: `null` is kept, an empty detail is `blank`, CRLF becomes LF | `HomeStepTest#keepsAbsentDetail`, `#rejectsBlankDetail`, `#keepsLineBreaksInDetail` | MH211 (detail made required); MH212 (detail made a line); MH221 (rule removed); MH242 | Proven |
| R58 | The title and the place hold at most 120 code points, the detail 1000 (`too_long` above) | `HomeStepTest#acceptsMaxCodePoints` (3, in emojis), `#rejectsOneCodePointOverMax` (3) | MH216 to MH218 (each maximum minus 1); MH213 to MH215 (each maximum plus 1); MH219 to MH221 | Proven |
| R59 | The stored texts are stripped and composed to NFC | `HomeStepTest#storesNormalizedText` (3) | MH219 to MH221 (each rule removed) | Proven |
| R60 | The start year is required (`missing`); both years go from 1950 to 2100, bounds included (`out_of_range`); the bounds are checked before the end is compared with the start | `HomeStepTest#rejectsMissingStartYear`, `#acceptsYearBounds` (2), `#rejectsYearOutOfRange` (4) | MH222 (start year not required); MH223 to MH226 (each bound moved both ways); MH227, MH228 (range check removed for the start, then the end); MH310 (end compared before the bounds); MH299 | Proven |
| R61 | A month goes from 1 to 12, bounds included (`out_of_range`) | `HomeStepTest#acceptsMonthBounds` (4), `#rejectsMonthOutOfRange` (4) | MH229 to MH232 (each bound moved both ways); MH233, MH234 (range check removed for the start, then the end); MH249 (months swapped); MH301 | Proven |
| R62 | The start month, the end month or the whole end may be absent, which is kept as `null`; a step without an end year is ongoing | `HomeStepTest#keepsAbsentDates` (3) | MH235 (`null` refused by the range check); MH249 | Proven |
| R63 | An end month without an end year is refused, as `step.endYear`, `missing` | `HomeStepTest#rejectsEndMonthWithoutYear` | MH236 (check removed); MH235; MH245 | Proven |
| R64 | An end before the start is refused (`end_before_start`): the years are compared first, then the months when the years are equal and both months are present; the field is `step.endYear` or `step.endMonth`, the one that decides; the range checks come first | `HomeStepTest#rejectsEndBeforeStart` (5), `#rejectsYearOutOfRange` (order of the checks) | MH298 (comparison removed); MH304 (years not compared when a month is absent); MH305 (months not compared); MH306, MH307 (each field name changed); MH308 (`out_of_range` instead); MH312 (`==` instead of `equals` between the years); MH299 (wrong field); MH310 (end compared before the bounds) | Proven, with the limit R64 |
| R65 | An end equal to the start, in the same year with one month absent, or in a later year with a smaller month is accepted | `HomeStepTest#acceptsEndNotBeforeStart` (5) | MH299 (years compared with `<=`); MH300 (months compared with `<=`); MH301 (months compared whatever the years); MH302 (absent end month read as January); MH303 (absent start month read as December) | Proven |
| R66 | A date in the future is accepted, and no rule reads the clock | `HomeStepTest#acceptsYearBounds` (2100) | MH250 (future end year refused, artificial); MH226 | Proven |
| R67 | The position is zero or more (`out_of_range`) | `HomeStepTest#acceptsPositionZero`, `#rejectsNegativePosition` | MH238 (minimum 1); MH237 (check removed); MH247 | Proven |
| R68 | Each refusal names its own field: `step.type`, `step.title`, `step.place`, `step.detail`, `step.startYear`, `step.startMonth`, `step.endYear`, `step.endMonth`, `step.position` | every refusal case of `HomeStepTest` | MH239 to MH247 (each field name changed); MH306, MH307 | Proven |
| R69 | The contract of R10 ends with the 19th code, `end_before_start` | `ContentRulesTest#ruleCodesAreTheContract` | MH309 (swapped with `duplicate`) | Proven |
| R70 | A refused step never leaks a value: not in the message, `toString`, stack trace, cause or suppressed exceptions of the violation, nor in the output; no failure message shows it unmasked | `HomeStepLeakTest#violationTextHoldsNothing` (9), `#violationHasNoCause` (9), `#violationSuppressesNothing` (9), `#outputHoldsNothing` (9) | MH289 (title in the message, masked); MH290 (refused year in the message, masked); MH294 (places to search emptied, artificial); MH292 (cause added); MH293 (suppressed exception added); MH291 (refused number printed); MH295, MH298 (no violation: the 4 tests) | Proven, with the limit R70 |
| R71 | `NULL` is refused in the id, the type, the title, the start year and the position (`23502`), and accepted in the place, the detail, the start month and the end | `HomeStepSchemaTest#rejectsNullRequiredColumn` (5), `#acceptsNullOptionalColumn` (4), `#acceptsOngoingStep` | MH269 to MH272 (`NOT NULL` of the type, title, start year and position removed); MH279 (id); MH273 to MH277 (`NOT NULL` added to the place, detail, start month, end month and end year) | Proven |
| R72 | The type `CHECK` accepts every Java constant and refuses any other code (`23513`) | `HomeStepSchemaTest#acceptsEveryTypeCode` (2), `#rejectsUnknownTypeCode` (3) | MH251 (`EXPERIENCE` branch removed); MH253 (`CHECK` removed) | Proven |
| R73 | The `CHECK` of each year accepts 1950 and 2100, and refuses 1949 and 2101 (`23513`) | `HomeStepSchemaTest#acceptsYearBounds` (4), `#rejectsYearOutOfRange` (4) | MH256, MH257 (1951 to 2099 for the start, then the end); MH254, MH255 (`CHECK` removed for the start, then the end) | Proven |
| R74 | The `CHECK` of each month accepts 1 and 12, and refuses 0 and 13 (`23513`) | `HomeStepSchemaTest#acceptsMonthBounds` (4), `#rejectsMonthOutOfRange` (4) | MH260, MH261 (2 to 11 for the start, then the end); MH258, MH259 (`CHECK` removed for the start, then the end) | Proven |
| R75 | The schema refuses an end month without an end year (`23513`) and accepts an ongoing step | `HomeStepSchemaTest#rejectsEndMonthWithoutYear`, `#acceptsOngoingStep` | MH262 (`CHECK` removed); MH277 (`23502` instead); MH263 (`CHECK` reduced to `end_year IS NOT NULL`); MH276 | Proven |
| R76 | The position `CHECK` accepts 0 and refuses a negative position (`23513`) | `HomeStepSchemaTest#acceptsPositionZero`, `#rejectsNegativePosition` | MH265 (`> 0`); MH264 (`CHECK` removed) | Proven |
| R77 | The title and the place are `VARCHAR(240)` and the detail `VARCHAR(2000)`, twice the Java limits, and the type `VARCHAR(32)`; each text column accepts its Java limit in emojis | `HomeStepSchemaTest#columnLengths` (4), `#acceptsLimitInEmojis` (3) | MH266 to MH268 (each text column at the Java limit) | Proven, with the limit R77 |
| R78 | The same id is refused twice (`23505`) | `HomeStepSchemaTest#rejectsDuplicateId` | MH278 (`pk_home_step` removed); MH279 | Proven |
| R79 | Every `CHECK` of the table stays valid once the session that created it is closed: a valid value is accepted, an invalid one is refused (`23513`) | `HomeStepCheckSessionTest#typeCheckOutlivesTheCreatingSession` (2), `#unknownTypeIsStillRefused`, `#checkStillAcceptsAValidValue` (6), `#checkStillRefusesAnInvalidValue` (6) | MH252 (type `CHECK` written with `IN`: the 15 cases refused, `23514`, root cause `The database has been closed`); MH311 (start month `CHECK` written with `IN`: its 2 cases, `23514`, same cause) | Proven, with the limit R79 |
| R80 | A JPA round trip gives back every field, absent ones included; each field is stored in its own column, and the type by its name | `HomeStepRepositoryTest#roundTripKeepsEveryField`, `#roundTripKeepsAbsentOptionals`, `#storesEachFieldInItsColumn`, `#storesTypeByName` | MH287 (`place()` returns `null`); MH288 (`place()` returns an empty text when absent); MH284 (title and place columns swapped); MH285 (month columns swapped); MH286 (`ORDINAL` in a `TINYINT` column: `1` instead of `EXPERIENCE`) | Proven |
| R81 | The steps are read in one list sorted by position, then id, education and experience mixed | `HomeStepRepositoryTest#sortsByPositionWhateverTheType`, `#breaksTiesById` | MH282 (position removed from the sort); MH283 (type first in the sort); MH281 (id in descending order) | Proven, with the survivor MH280 |
| R82 | A step refused by the database (`22001`, whose message quotes the start of the value) puts nothing of it in the output of the production configuration | `HomeStepRefusalLoggingTest#refusedStepIsNotLogged` | MH296 (`WARN`: witness in the output, masked); MH297 (title `VARCHAR(4000)`: no refusal) | Proven, with the limit R82 |

### Mutations

"Extra red" has the same meaning as in group 2.

| # | Mutation | Verdict |
| --- | --- | --- |
| MH206, MH207 | type, then title no longer required | red, as announced |
| MH208, MH209 | title, then place made a text | red, as announced |
| MH210, MH211 | place, then detail made required | red, as announced |
| MH212 | detail made a line | red, as announced; extra red: the 26 other cases whose step has a line feed in its detail |
| MH213 to MH215 | maximum plus 1 for the title, place and detail | red, as announced |
| MH216 to MH218 | maximum minus 1 for the title, place and detail | red, as announced |
| MH219 to MH221 | rule of the title, place and detail removed | red, as announced |
| MH222 | start year no longer required | red, as announced |
| MH223, MH224 | first year 1949, then 1951 | red, as announced |
| MH225, MH226 | last year 2101, then 2099 | red, as announced |
| MH227, MH228 | range check of the start year, then of the end year removed | red, as announced |
| MH229, MH230 | first month 0, then 2 | red, as announced |
| MH231, MH232 | last month 13, then 11 | red, as announced |
| MH233, MH234 | range check of the start month, then of the end month removed | red, as announced |
| MH235 | `null` refused by the range check | red, as announced; extra red `acceptsYearBounds` and `rejectsEndMonthWithoutYear` |
| MH236 | end month accepted without an end year | red, as announced |
| MH237, MH238 | Java position check removed, then minimum 1 | red, as announced |
| MH239 to MH247 | field name changed, in the order of the constructor: type, title, place, detail, start year, start month, end year, end month, position | red, as announced |
| MH248 | two type codes swapped | red, as announced |
| MH249 | start and end months swapped | red, as announced |
| MH250 | future end year refused (artificial) | red, as announced |
| MH251 | one `WHEN` branch removed from the type `CHECK` | red, as announced |
| MH252 | type `CHECK` written with `IN` | red, as announced: the 15 cases of `HomeStepCheckSessionTest` |
| MH253 | type `CHECK` removed | red, as announced |
| MH254, MH255 | `CHECK` of the start year, then of the end year removed | red, as announced |
| MH256, MH257 | start year, then end year limited to 1951 to 2099 | red, as announced |
| MH258, MH259 | `CHECK` of the start month, then of the end month removed | red, as announced |
| MH260, MH261 | start month, then end month limited to 2 to 11 | red, as announced |
| MH262, MH263 | `CHECK` of the end month without a year removed, then reduced to `end_year IS NOT NULL` | red, as announced |
| MH264, MH265 | position `CHECK` removed, then `> 0` | red, as announced |
| MH266 to MH268 | title, place and detail at the Java limit instead of twice it | red, as announced |
| MH269 to MH272 | `NOT NULL` of the type, title, start year and position removed | red, as announced (type: `23513` from its `CHECK` instead of `23502`) |
| MH273 to MH275 | `NOT NULL` added to the place, detail and start month | red, as announced |
| MH276, MH277 | `NOT NULL` added to the end month, then to the end year | red, as announced; extra red `acceptsOngoingStep` (MH276), `rejectsEndMonthWithoutYear` (MH277) |
| MH278 | `pk_home_step` removed | red, as announced |
| MH279 | `pk_home_step` and `IDENTITY` removed | red, as announced; extra red `rejectsDuplicateId` |
| MH280 | id removed from the sort, through an added `@Query` | **survived**, as announced |
| MH281, MH282 | id in descending order, then position removed from the sort, through an added `@Query` | red, as announced |
| MH283 | type first in the sort, through an added `@Query` | red, as announced; extra red `breaksTiesById` |
| MH284 | title and place columns swapped | red, as announced; 4 tests in error, as announced |
| MH285 | start month and end month columns swapped | red, as announced |
| MH286 | type as `ORDINAL` in a `TINYINT` column, type `CHECK` removed | red, as announced; extra red `storesEachFieldInItsColumn` |
| MH287, MH288 | `place()` returns `null`, then an empty text when absent | red, as announced |
| MH289, MH290 | title, then refused start year in the message | red, as announced, failure messages masked |
| MH291 | refused number printed | red, as announced, failure messages masked |
| MH292, MH293 | cause, then suppressed exception added, without the value | red, as announced |
| MH294 | places to search emptied, with blank lines (artificial) | red, as announced |
| MH295 | MH237 replayed on `HomeStepLeakTest` | red, as announced |
| MH296 | SQL error logger at `WARN` | red, as announced, failure message masked |
| MH297 | title as `VARCHAR(4000)` | red, as announced |
| MH298 | comparison of the end with the start removed | red, as announced, on both classes |
| MH299 | years compared with `<=` | red, as announced; extra red `acceptsYearBounds` and the last case of `rejectsEndBeforeStart` |
| MH300 | months compared with `<=` | red, as announced |
| MH301 | months compared whatever the years | red, as announced; extra red `acceptsMonthBounds` (2 cases) |
| MH302, MH303 | absent end month read as 1, then absent start month read as 12 | red, as announced |
| MH304, MH305 | years not compared when a month is absent, then months not compared | red, as announced |
| MH306, MH307 | field name of the refusal by the years, then by the months changed | red, as announced |
| MH308 | `out_of_range` instead of `end_before_start` | red, as announced |
| MH309 | `duplicate` and `end_before_start` swapped | red, as announced |
| MH310 | end compared with the start before the range checks | red, as announced |
| MH311 | start month `CHECK` written with `IN` | red, as announced |
| MH312 | years compared with `==` instead of `equals` | red, as announced: 2018 is outside the cache of `Integer`, so the two years are distinct objects |

### Survivors

- MH280 is equivalent under H2, which reads the rows in the order of the
  primary key: without the id in the sort, equal positions still come out by
  id. MH281 proves that the test sees the order of the ids. The id stays in
  the sort, since SQL promises no order between equal positions; the mutation
  is to be played again on PostgreSQL in slice 13.

### Limits

- `LIMITE` R64: an end before the start is refused in Java only. The schema
  checks each year, each month and the end month without a year, but never
  compares the end with the start, so a direct SQL insertion can store such a
  step.
- `LIMITE` R70: a year refused because the end comes before the start would
  not be detected if it were printed on the output. A valid year is too
  common to be a witness, so only the texts hold one in that case. A year
  added to the field name is seen by `HomeStepTest#rejectsEndBeforeStart`,
  which compares the exact field.
- `LIMITE` R77: the schema is a net, not the exact limit, as for R44: it
  accepts texts of one UTF-16 unit per code point up to twice the Java limit.
  The 32 characters of `step_type` are checked by `columnLengths`, but no
  mutation targeted that case; the three other columns turned it red.
- `LIMITE` R79: MH252 turns the 15 cases red because the type `CHECK` is
  evaluated first. MH311 shows that the cases of another `CHECK`, the start
  month, turn red for it alone; the other ones were not mutated one by one.
  The reason for the defect of H2 belongs to ADR 0019, written by group 5.
- `LIMITE` R82: as for R30, only the logs are covered. The exception of a
  refusal keeps the database message, so the start of the value. No endpoint
  writes a step in slice 11b; slice 11d must prove it on the HTTP response.
  Settled in slice 11d2 (R27).
- The 4 errors of MH284 are not counted by the crossing: those tests store a
  step without a place, which the swap sends to the title column, so the
  `NOT NULL` refuses the insertion before any assertion. Their assertions are
  seen red by MH281, MH282, MH286 and MH288.
- MH292 and MH293 add an exception that does not quote the value, as MH182
  and MH183 do, so that only the targeted test turns red.
- Tests green when written, against the skeleton or the code of the previous
  commit, each with the mutations that turned it red:
  - `HomeStepTest#keepsAbsentPlace` (1): MH210.
  - `HomeStepTest#keepsAbsentDetail` (1): MH211.
  - `HomeStepTest#acceptsMaxCodePoints` (3): MH216 to MH218.
  - `HomeStepTest#acceptsYearBounds` (2): MH224, MH226, MH299.
  - `HomeStepTest#acceptsMonthBounds` (4): MH230, MH232, MH249, MH301.
  - `HomeStepTest#keepsAbsentDates` (3): MH235, MH249.
  - `HomeStepTest#acceptsPositionZero` (1): MH238.
  - `HomeStepTest#acceptsEndNotBeforeStart` (5): MH299 to MH303.

## Group 4

The rule above applies, with these differences. Each mutation ran only the
test class that targets it, with `-Dtest`. MH349 changes a test file; the
hashes of the 146 test files were the same after its restore. MH313 to MH353
were played on the code of `feat(home): add the home hobby entity and its
schema`: 41 played, 40 killed, 1 survivor (MH339). MH353 was added after a
first crossing, to see the leak test red through the description too.

The hobby tests share two leak witnesses, searched the same way as the
others: a text that starts with the marker `rq11bhobby`, and the number
827364519 for a refused position. They were found in no report and no log
line, except for the two mutations that write them on the output themselves:
MH346 (the position printed) and MH351 (Hibernate logs the database message).
The failure messages mask them.

The final crossing, over 356 runs (84 of group 0, 52 of group 1, 72 of group
2, 107 of group 3, 41 of group 4), gives 34 assertions added by group 4: 34
seen red, 0 seen red by error only, 0 never red, 0 outside the rule. Over the
whole slice, 249 assertions: 241 seen red, the same 8 seen red by error only,
0 never red. The 14 errors not counted are still those of `MH129-full`,
`MH130-full` and MH284.

### Counts

Backend, the 6 test classes added by group 4:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `HomeHobbyTest` | 8 | 3 | 0 | 14 |
| `HomeHobbyLeakTest` | 0 | 4 | 0 | 16 |
| `HomeHobbySchemaTest` | 4 | 3 | 0 | 12 |
| `HomeHobbyCheckSessionTest` | 0 | 1 | 0 | 2 |
| `HomeHobbyRepositoryTest` | 4 | 0 | 0 | 4 |
| `HomeHobbyRefusalLoggingTest` | 1 | 0 | 0 | 1 |
| Group 4 total | 17 | 11 | 0 | 49 |

Whole backend suite (`./mvnw -o clean test -DtrimStackTrace=false`): `Tests
run: 1252, Failures: 0, Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`;
124 surefire reports holding 1252 `<testcase>` elements, none with a
`<failure>` or an `<error>`.
The group 4 delta is 49 cases over the group 3 total of 1203 cases. No test of
the previous groups was changed, and no rule code was added: R10 still holds
19 codes.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R83 | The title is required, on one line: `missing`, `blank`, `line_break` | `HomeHobbyTest#rejectsMissingTitle`, `#rejectsBlankTitle`, `#rejectsLineBreakInTitle` | MH313 (title made optional); MH314 (title made a text); MH317 (rule removed); MH325 | Proven |
| R84 | The description is required and may hold line feeds: `missing`, `blank`, CRLF becomes LF | `HomeHobbyTest#rejectsMissingDescription`, `#rejectsBlankDescription`, `#keepsLineBreaksInDescription` | MH318 (description made optional); MH319 (description made a line); MH322 (rule removed); MH326 | Proven |
| R85 | The title holds at most 80 code points, the description 1000 (`too_long` above) | `HomeHobbyTest#acceptsMaxCodePoints` (2, in emojis), `#rejectsOneCodePointOverMax` (2) | MH316, MH321 (each maximum minus 1); MH315, MH320 (each maximum plus 1); MH317, MH322 | Proven |
| R86 | The stored texts are stripped and composed to NFC | `HomeHobbyTest#storesNormalizedText` (2) | MH317, MH322 (each rule removed) | Proven |
| R87 | The position is zero or more (`out_of_range`) | `HomeHobbyTest#acceptsPositionZero`, `#rejectsNegativePosition` | MH324 (minimum 1); MH323 (check removed); MH327 | Proven |
| R88 | Each refusal names its own field: `hobby.title`, `hobby.description`, `hobby.position` | every refusal case of `HomeHobbyTest` | MH325 to MH327 (each field name changed) | Proven |
| R89 | A refused hobby never leaks a value: not in the message, `toString`, stack trace, cause or suppressed exceptions of the violation, nor in the output; no failure message shows it unmasked | `HomeHobbyLeakTest#violationTextHoldsNothing` (4), `#violationHasNoCause` (4), `#violationSuppressesNothing` (4), `#outputHoldsNothing` (4) | MH344 (title in the message, masked); MH353 (description in the message, masked); MH345 (refused position in the message, masked); MH349 (places to search emptied, artificial); MH347 (cause added); MH348 (suppressed exception added); MH346 (refused position printed); MH350 (no violation: the 4 tests) | Proven |
| R90 | `NULL` is refused in the id, the title, the description and the position (`23502`) | `HomeHobbySchemaTest#rejectsNullRequiredColumn` (4) | MH332 to MH334 (`NOT NULL` of the title, description and position removed); MH337 (id) | Proven |
| R91 | The position `CHECK` accepts 0 and refuses a negative position (`23513`) | `HomeHobbySchemaTest#acceptsPositionZero`, `#rejectsNegativePosition` | MH329 (`> 0`); MH328 (`CHECK` removed) | Proven |
| R92 | The title is `VARCHAR(160)` and the description `VARCHAR(2000)`, twice the Java limits; each column accepts its Java limit in emojis | `HomeHobbySchemaTest#columnLengths` (2), `#acceptsLimitInEmojis` (2) | MH330, MH331 (each column at the Java limit: `22001`) | Proven, with the limit R92 |
| R93 | Two hobbies may have the same title: there is no uniqueness on it | `HomeHobbySchemaTest#acceptsSameTitleTwice` | MH335 (`UNIQUE (title)` added: the second row refused, `23505`) | Proven |
| R94 | The same id is refused twice (`23505`) | `HomeHobbySchemaTest#rejectsDuplicateId` | MH336 (`pk_home_hobby` removed); MH337 | Proven |
| R95 | The only `CHECK` of the table stays valid once the session that created it is closed: position 0 is accepted, a negative one is refused (`23513`) | `HomeHobbyCheckSessionTest#positionCheckOutlivesTheCreatingSession` (2) | MH338 (`CHECK` written with `IN`: the 2 cases, `23514`, root cause `The database has been closed`) | Proven |
| R96 | A JPA round trip gives back every field, and each field is stored in its own column | `HomeHobbyRepositoryTest#roundTripKeepsEveryField`, `#storesEachFieldInItsColumn` | MH343 (`description()` returns `null`); MH342 (title and description columns swapped) | Proven |
| R97 | The hobbies are read in one list sorted by position, then id | `HomeHobbyRepositoryTest#sortsByPosition`, `#breaksTiesById` | MH341 (position removed from the sort); MH340 (id in descending order) | Proven, with the survivor MH339 |
| R98 | A hobby refused by the database (`22001`, whose message quotes the start of the value) puts nothing of it in the output of the production configuration | `HomeHobbyRefusalLoggingTest#refusedHobbyIsNotLogged` | MH351 (`WARN`: witness in the output, masked); MH352 (title `VARCHAR(4000)`: no refusal) | Proven, with the limit R98 |

### Mutations

"Extra red" has the same meaning as in group 2.

| # | Mutation | Verdict |
| --- | --- | --- |
| MH313, MH314 | title no longer required, then made a text | red, as announced |
| MH315, MH316 | maximum of the title 81, then 79 | red, as announced |
| MH317 | rule of the title removed | red, as announced: 5 cases of the title |
| MH318, MH319 | description no longer required, then made a line | red, as announced |
| MH320, MH321 | maximum of the description 1001, then 999 | red, as announced |
| MH322 | rule of the description removed | red, as announced: 5 cases of the description |
| MH323, MH324 | Java position check removed, then minimum 1 | red, as announced |
| MH325 to MH327 | field name changed: title, description, position | red, as announced (4, 3 and 1 cases) |
| MH328, MH329 | position `CHECK` removed, then `> 0` | red, as announced |
| MH330, MH331 | title, then description at the Java limit instead of twice it | red, as announced |
| MH332 to MH334 | `NOT NULL` of the title, description and position removed | red, as announced |
| MH335 | `UNIQUE (title)` added | red, as announced: `23505` on the second row, from the added constraint |
| MH336 | `pk_home_hobby` removed | red, as announced |
| MH337 | `pk_home_hobby` and `IDENTITY` removed | red, as announced; extra red `rejectsDuplicateId` |
| MH338 | position `CHECK` written with `IN` | red, as announced: the 2 cases of `HomeHobbyCheckSessionTest` |
| MH339 | id removed from the sort, through an added `@Query` | **survived**, as announced |
| MH340, MH341 | id in descending order, then position removed from the sort, through an added `@Query` | red, as announced |
| MH342 | title and description columns swapped | red, as announced |
| MH343 | `description()` returns `null` | red, as announced |
| MH344, MH345 | title, then refused position in the message | red, as announced, failure messages masked |
| MH346 | refused position printed | red, as announced, failure message masked |
| MH347, MH348 | cause, then suppressed exception added, without the value | red, as announced |
| MH349 | places to search emptied, with blank lines (artificial) | red, as announced |
| MH350 | MH323 replayed on `HomeHobbyLeakTest` | red, as announced: the 4 tests |
| MH351 | SQL error logger at `WARN` | red, as announced, failure message masked |
| MH352 | title as `VARCHAR(4000)` | red, as announced |
| MH353 | description in the message | red, as announced: the case of the description, failure message masked |

### Survivors

- MH339 is equivalent under H2, for the reason given for MH280: the rows are
  read in the order of the primary key, so equal positions still come out by
  id. MH340 proves that the test sees the order of the ids. The id stays in
  the sort; both mutations are to be played again on PostgreSQL in slice 13.

### Limits

- `LIMITE` R83, R84: the text rules are in Java only. The schema checks the
  presence and the length, so a direct SQL insertion can store a blank title,
  a text that is not in NFC or a forbidden character.
- `LIMITE` R85: an emoji built with a zero width joiner is refused, as for
  R5.
- `LIMITE` R92: the schema is a net, not the exact limit, as for R44: it
  accepts texts of one UTF-16 unit per code point up to twice the Java limit.
- `LIMITE` R98: as for R30, only the logs are covered. The exception of a
  refusal keeps the database message, so the start of the value. No endpoint
  writes a hobby in slice 11b; slice 11d must prove it on the HTTP response.
  Settled in slice 11d2 (R50).
- Debt: the Java check of the position is written three times, in
  `HomeBubble`, `HomeStep` and `HomeHobby`. It was not factored out here, to
  leave the classes already mutated untouched; it is to be considered in
  slice 11d, with the renumbering of the positions. Settled in slice 11d (R1).
- MH347 and MH348 add an exception that does not quote the value, as MH182
  and MH183 do, so that only the targeted test turns red.
- Before the implementation, the tests of R89, R93, R96, R97 and R98 were red
  for lack of a rule, a table or a repository, not for the defect they
  target. The mutations are their proof.
- Tests green when written, against the skeleton, each with the mutations
  that turned it red:
  - `HomeHobbyTest#acceptsMaxCodePoints` (2): MH316, MH321.
  - `HomeHobbyTest#acceptsPositionZero` (1): MH324.

## Group 5

The rule above applies, with these differences. Each mutation ran only the
test classes that target it, with `-Dtest`: MH354 to MH357 the guard of R27,
MH358 to MH416 `HomeSeedReaderTest` and `HomeSeedReaderLeakTest`, MH417 to
MH424 `HomeInitialContentFileTest`, MH425 to MH461 the five classes of the
filling, except MH431, which ran `HomeProfileRefusalLoggingTest`. MH413,
MH414, MH427 and MH431 change a file under `src/test`, restored like the
others. 108 mutations were played: 105 red, 3 survivors (MH357, MH428 and
MH446). Two of the 105, MH430 and MH431, are red by an error only.

The group 5 tests share two leak witnesses, searched the same way as the
others: a text that starts with the marker `rq11bseed`, and the number
736451928 where the file must hold a text. They were found in no report and no
log line, except for the seven mutations that let a value out themselves:
MH412, MH450, MH452 and MH455 to MH458. The failure messages mask them.

The guard of R27 was corrected first: it read a missing level, not an
inherited one, so its failure message said `null` for a logger that inherits
`TRACE` from its parent. It now reads the effective level. Its assertion
moved from line 66 to line 56, so the three runs on the old line are excluded
from the crossing and were played again: MH127 as MH354, MH128 as MH355 and
MH356-old as MH356. These are the current proof of R27.

Before the crossing, the attribution of a red was corrected: a failure message
that quotes a stack trace was read as the trace itself. 14 reds of MH409 and
MH411 moved from line 54 to line 62 of `HomeSeedReaderLeakTest`; no other
attribution changed.

The final crossing, over 462 runs, gives 85 assertions added by group 5: 85
seen red, 0 seen red by error only, 0 never red, 0 outside the rule. Over the
whole slice, 334 assertions: 326 seen red, the same 8 seen red by error only,
0 never red.

| Group | Runs | Assertions | Seen red | By error only | Never red | Errors not counted |
| --- | --- | --- | --- | --- | --- | --- |
| 0 | 84 | 48 | 41 | 7 | 0 | 0 |
| 1 | 50 | 36 | 35 | 1 | 0 | 10 |
| 2 | 72 | 70 | 70 | 0 | 0 | 0 |
| 3 | 107 | 61 | 61 | 0 | 0 | 4 |
| 4 | 41 | 34 | 34 | 0 | 0 | 0 |
| 5 | 108 | 85 | 85 | 0 | 0 | 2 |
| Total | 462 | 334 | 326 | 8 | 0 | 16 |

Group 1 has 50 runs instead of 52, without MH127 and MH128. The assertion of
R27 still counts in group 1, and its current reds come from group 5. The 16
errors not counted are the 14 of the previous groups, MH430 and MH431.

### Counts

Backend, the 8 test classes added by group 5:

| Class | `@Test` methods (grep) | `@ParameterizedTest` methods (grep) | `@RepeatedTest` methods (grep) | Executed cases (Maven) |
| --- | --- | --- | --- | --- |
| `HomeSeedReaderTest` | 19 | 11 | 0 | 63 |
| `HomeSeedReaderLeakTest` | 1 | 4 | 0 | 41 |
| `HomeInitialContentFileTest` | 3 | 1 | 0 | 8 |
| `HomeSeederFillingTest` | 4 | 0 | 0 | 4 |
| `HomeSeedProductionDefaultTest` | 1 | 0 | 0 | 1 |
| `HomeSeederTest` | 9 | 1 | 0 | 12 |
| `HomeSeederCommitRefusalTest` | 4 | 0 | 0 | 4 |
| `HomeSeederOutputTest` | 5 | 0 | 0 | 5 |
| Group 5 total | 46 | 17 | 0 | 138 |

Whole backend suite (`./mvnw -o clean test -DtrimStackTrace=false`): `Tests
run: 1390, Failures: 0, Errors: 0, Skipped: 0` followed by `BUILD SUCCESS`;
132 surefire reports holding 1390 `<testcase>` elements, none with a
`<failure>` or an `<error>`.
The group 5 delta is 138 cases over the group 4 total of 1252 cases. One test
of the previous groups was changed,
`HibernateValueLoggingLevelGuardTest#productionKeepsValueLoggersAboveTrace`,
as said above; its class still runs 2 cases. The shared startup
`ProductionContext` now disables the filling, since the tests that use it
insert their own rows. No rule code was added: R10 still holds 19 codes.

### Requirements and observed mutations

| # | Requirement | Test | Mutation observed red | State |
| --- | --- | --- | --- | --- |
| R99 | Every field of the file reaches its own place, the type of each step included | `HomeSeedReaderTest#readsEveryProfileField`, `#readsEveryStepField`, `#readsStepTypes`, `#readsEveryHobbyField` | MH395, MH396 (two profile fields swapped); MH397, MH398 (two step fields swapped); MH399 (hobby fields swapped); MH415 (type always `EDUCATION`) | Proven |
| R100 | The positions follow the order of the file, and start again at 0 in each bubble group | `HomeSeedReaderTest#numbersBubblesWithinTheirGroup`, `#numbersStepsInOrder`, `#numbersHobbiesInOrder` | MH400 (position plus 1: the 3 tests); MH401 (bubble positions not reset) | Proven |
| R101 | An optional field, absent or `null`, stays absent; an empty list is accepted | `HomeSeedReaderTest#keepsAbsentProfileOptionals`, `#keepsAbsentStepOptionals`, `#readsNullOptionalAsAbsent` (3), `#acceptsEmptyList` (3) | MH402 to MH404 (absent value replaced); MH405 (an empty group stops the reading); MH406 (empty list refused) | Proven |
| R102 | A section, a bubble group or a list element that is absent or `null` is refused, and named | `HomeSeedReaderTest#rejectsMissingSection` (4), `#rejectsNullSection`, `#rejectsMissingGroup` (5), `#rejectsNullElement` (3) | MH380 to MH383 (check of each section removed); MH384 (absent group read as empty); MH385 to MH387 (check of each kind of element removed) | Proven |
| R103 | An unknown field or bubble group is refused, and a group key is never converted: neither `tool` nor the index `0` | `HomeSeedReaderTest#rejectsUnknownField` (4), `#rejectsUnknownGroup`, `#rejectsGroupKeyConversion` (2) | MH359 (unknown fields accepted); MH369 (unknown codes read as `null`); MH370 (key `tool`: case ignored); MH371 (key `0`: index accepted) | Proven |
| R104 | A key written twice is refused: section, profile field, bubble group | `HomeSeedReaderTest#rejectsDuplicateKey` (3) | MH358 (detection removed) | Proven |
| R105 | A value of another type or shape is refused, never converted | `HomeSeedReaderTest#rejectsConversion` (8), `#rejectsWrongShape` (4) | MH360 to MH368 (each conversion allowed); MH369, MH370 (unknown code, then lower case code); MH372, MH373 (text for a list, then list for a text) | Proven |
| R106 | A malformed file is refused, with the line and column of the error: truncated, followed by text, empty, or not in UTF-8; a `null` document and a file that cannot be read too | `HomeSeedReaderTest#rejectsTruncatedDocument`, `#rejectsTrailingText`, `#rejectsEmptyFile`, `#rejectsWrongEncoding`, `#rejectsNullDocument`, `#rejectsMissingFile` | MH374 to MH379 (one for each case); MH388 (line plus 1: the 26 refusals of the JSON); MH389 (negative column: 25 of them) | Proven, with the limits R106 |
| R107 | A value that breaks a content rule is refused, with its place, its field and its rule; an empty text in an optional field is a broken rule, not an absent value | `HomeSeedReaderTest#rejectsBrokenRule` (5), `#rejectsEmptyTextInOptionalField` | MH390 (violation rethrown without its place); MH391 to MH393 (place changed) | Proven |
| R108 | Two bubbles with the same label key in a group are refused before the database | `HomeSeedReaderTest#rejectsDuplicateBubble` | MH394 (check removed) | Proven |
| R109 | A refusal of the reader never leaks a value: not in the message, `toString`, stack trace, cause or suppressed exceptions, nor in the output; a refusal has no cause at all, not even for a file that is not found | `HomeSeedReaderLeakTest#exceptionTextHoldsNothing` (10), `#exceptionHasNoCause` (10), `#exceptionSuppressesNothing` (10), `#outputHoldsNothing` (10), `#missingFileHasNoCause` | MH408 (message of Jackson added, masked); MH409, MH410 (cause kept: Jackson, then the rule); MH411 (suppressed exception added); MH412 (message printed); MH413 (places to search emptied, artificial); MH416 (cause kept for the missing file) | Proven |
| R110 | The initial content shipped with the application is accepted by the reader, and none of its lists is empty | `HomeInitialContentFileTest#isAccepted`, `#holdsBubblesInEveryGroup` (5), `#holdsSteps`, `#holdsMainHobbies` | MH424 (invalid e-mail: the 8 cases); MH417 to MH421 (each group emptied); MH422 (steps); MH423 (main hobbies) | Proven |
| R111 | A startup on an empty database saves the whole content, each value in its column; in production it does so by default, with the shipped file | `HomeSeederFillingTest#savesTheProfile`, `#savesTheBubbles`, `#savesTheSteps`, `#savesTheMainHobbies`, `HomeSeedProductionDefaultTest#productionFillsAnEmptyDatabase` | MH442 to MH445 (each save removed); MH429 (setting removed from `application.yml`); MH430 (missing file, by error) | Proven, with the limit R111 |
| R112 | When the profile is there, nothing is added, completed nor overwritten, and the file is not read | `HomeSeederTest#keepsTheContentOfALaterStartup`, `#fillsNothingNextToAProfile`, `#doesNotReadTheFileNextToAProfile` | MH432 (guard removed); MH433 (guard on the profile and the bubbles); MH434 (file read before the guard); MH435 (profile written again); MH436 (empty list completed) | Proven |
| R113 | Nothing is filled when the setting is `false`, under the test profile, or without the setting | `HomeSeederTest#fillsNothingWhenDisabled`, `#fillsNothingUnderTheTestProfile`, `#fillsNothingWithoutTheSetting` | MH425 (condition removed: the 3 tests); MH427 (setting removed from the test profile); MH426 (filled when the setting is absent) | Proven, with the limit R113 |
| R114 | Rows without a profile stop the startup, and stay as they are | `HomeSeederTest#refusesRowsWithoutAProfile` (3) | MH437 (guard removed); MH438 to MH440 (bubbles, steps, hobbies not counted); MH441 (taken for a content already present) | Proven |
| R115 | A refusal of the database leaves nothing saved and stops the startup, with the SQLState only, or `unknown` without one; a refusal at the commit of the transaction too | `HomeSeederTest#leavesNothingWhenTheDatabaseRefusesARow`, `HomeSeederCommitRefusalTest#keepsOnlyTheSqlState`, `#saysUnknownWithoutAnSqlException` | MH447 (no transaction); MH448 (refusal ignored); MH450 (exception of the database rethrown); MH451 (first exception only); MH452 (message instead of the SQLState); MH453 (`unknown` removed); MH454 (refusal at commit not caught) | Proven |
| R116 | A file that is missing or invalid stops the startup, and nothing is saved | `HomeSeederTest#refusesToStartWithoutTheFile`, `#refusesToStartOnABrokenRule` | MH449 (refusal ignored) | Proven |
| R117 | The output of a real startup says what was done, and how many rows were saved, only once they are committed; it never holds a value, whether saved, refused by the database or refused by the parser, and the refusal has no cause | `HomeSeederOutputTest#logsTheNumberOfSavedRows`, `#logsThatTheContentIsAlreadyPresent`, `#savedValuesAreNotLogged`, `#valueRefusedByTheDatabaseIsNotLogged`, `#valueRefusedByTheParserIsNotLogged`, `HomeSeederCommitRefusalTest#chainsNoCause`, `#logsTheInsertionOnlyOnceCommitted` | MH459 (log line removed); MH460 (two numbers swapped); MH461 (logged before the commit); MH457 (e-mail logged); MH455, MH456 (cause kept: database, then Jackson); MH458 (SQL error logger at `WARN`) | Proven, with the limit R117 |

### Mutations

"Extra red" has the same meaning as in group 2.

| # | Mutation | Verdict |
| --- | --- | --- |
| MH354, MH355 | `bind`, then `extract` at `TRACE`, on the corrected guard | red, as announced: one case each |
| MH356 | both settings removed and their parent logger at `TRACE` | red, as announced: the 2 cases, level `TRACE` named |
| MH357 | both settings removed | **survived**, wanted |
| MH358 | detection of duplicate keys removed | red, as announced: 7 cases |
| MH359 | unknown fields accepted | red, as announced: 8 cases |
| MH360, MH361 | number accepted for a code, then decimal for an integer | red, as announced |
| MH362 | texts converted to integers, digits and empty text | red, as announced: 2 cases |
| MH363, MH364 | digits in a text only, then empty text only | red, as announced |
| MH365 | any text accepted for an integer (artificial) | red, as announced: 6 cases |
| MH366 to MH368 | integer, decimal, then boolean accepted for a text | red, as announced (5, 1 and 1 cases) |
| MH369 | unknown codes read as `null` | red, as announced: 9 cases |
| MH370, MH371 | case of the codes ignored, then index accepted as a group key | red, as announced (2 and 1 cases) |
| MH372, MH373 | single value accepted as a list, then list of one element as a text | red, as announced |
| MH374 | text accepted after the document | red, as announced: 5 cases |
| MH375 | end of the file too early ignored (artificial) | red, as announced |
| MH376, MH377 | empty file read as `null`, then check of the `null` document removed | red, as announced |
| MH378 | another exception for an unreadable file | red, as announced: 2 cases |
| MH379 | bytes decoded in a lenient UTF-8 | red, as announced |
| MH380 to MH383 | check of the profile, bubbles, steps and main hobbies removed | red, as announced (2, 1, 1 and 1 cases) |
| MH384 | absent group read as empty | red, as announced: 5 cases |
| MH385 to MH387 | `null` step, hobby, then bubble not refused as missing | red, as announced |
| MH388, MH389 | line plus 1, then negative column | red, as announced: 26, then 25 cases |
| MH390 | rule violation rethrown as it is | red, as announced: 16 cases |
| MH391 to MH393 | place changed: `profile`, index plus 1, group name removed | red, as announced (1, 8 and 7 cases) |
| MH394 | check of the duplicate bubbles removed | red, as announced: 5 cases |
| MH395, MH396 | title and location, then availability note and work rhythm swapped | red, as announced |
| MH397, MH398 | place and detail, then start and end months swapped | red, as announced (3 and 2 cases) |
| MH399 | title and description of the hobby swapped | red, as announced: 3 cases |
| MH400, MH401 | position plus 1, then bubble positions not reset | red, as announced (3 and 1 cases) |
| MH402 to MH404 | absent `cvLink`, step place, then start month replaced | red, as announced: 2 cases each |
| MH405, MH406 | empty group stops the reading, then empty list refused | red, as announced (1 and 3 cases) |
| MH407 | start and end years swapped | red, as announced: 18 cases, most of them by a refusal of the swapped dates |
| MH408 | message of Jackson added to the refusal | red, as announced, failure messages masked: 33 cases |
| MH409, MH410 | cause kept: Jackson, then the rule violation | red, as announced, failure messages masked (15 and 2 cases) |
| MH411 | exception of Jackson added as suppressed | red, as announced, failure messages masked: 15 cases |
| MH412 | message of Jackson printed | red, as announced, failure messages masked: 7 cases |
| MH413 | places to search emptied, with blank lines (artificial) | red, as announced: 10 cases |
| MH414 | a value renamed in the fake content of the tests | red, as announced: 15 cases, so an edit that finds nothing never passes |
| MH415 | step type always `EDUCATION` | red, as announced |
| MH416 | cause kept for the missing file | red, as announced |
| MH417 to MH421 | each bubble group emptied in the shipped file | red, as announced: one case each |
| MH422, MH423 | steps, then main hobbies emptied in the shipped file | red, as announced |
| MH424 | invalid e-mail in the shipped file | red, as announced: the 8 cases |
| MH425 | condition on the setting removed | red, as announced: 3 cases |
| MH426 | filled when the setting is absent | red, as announced |
| MH427 | setting removed from the test profile | red, as announced |
| MH428 | `havingValue` removed from the condition | **survived**, as announced |
| MH429 | setting removed from `application.yml` | red, as announced |
| MH430 | missing file named in `application.yml` | red by error, as announced: the startup is refused |
| MH431 | filling no longer disabled in `ProductionContext` | red by error, as announced: the profile of `refusedSecondProfileIsNotLogged` meets the one of the shipped file |
| MH432, MH433 | profile guard removed, then also asking for bubbles | red, as announced (4 and 3 cases) |
| MH434 | file read before the profile guard | red, as announced |
| MH435, MH436 | profile written again, then empty hobbies completed | red, as announced (2 and 3 cases) |
| MH437 | guard of the rows without a profile removed | red, as announced: 3 cases |
| MH438 to MH440 | bubbles, steps, then hobbies left out of that guard | red, as announced: one case each |
| MH441 | rows without a profile taken for a content already present | red, as announced: 3 cases |
| MH442 to MH444 | profile, bubbles, then steps not saved | red, as announced: 4 cases each |
| MH445 | main hobbies not saved | red, as announced: 5 cases |
| MH446 | `save` instead of `saveAndFlush` for the profile | **survived**, as announced |
| MH447 | no transaction | red, as announced: 6 cases |
| MH448, MH449 | refusal of the database, then of the file ignored | red, as announced (5 and 6 cases) |
| MH450 | exception of the database rethrown as it is | red, as announced, failure message masked: 5 cases |
| MH451 | SQLState looked for in the first exception only | red, as announced: 3 cases |
| MH452 | message of the database instead of the SQLState | red, as announced, failure message masked: 3 cases |
| MH453 | `unknown` replaced by an empty text | red, as announced |
| MH454 | refusal at commit not caught | red, as announced: 3 cases |
| MH455, MH456 | cause kept: database, then Jackson | red, as announced, failure messages masked (2 and 1 cases) |
| MH457 | e-mail logged | red, as announced, failure message masked |
| MH458 | SQL error logger at `WARN` | red, as announced, failure message masked |
| MH459 | log line removed | red, as announced: 3 cases |
| MH460 | numbers of bubbles and steps swapped in the log line | red, as announced |
| MH461 | logged before the commit | red, as announced |

### Survivors

- MH357 is wanted, not a gap: without their settings, both loggers inherit
  `INFO`. The guard of R27 checks the effective level, inherited levels
  included. The settings stay in `application.yml` as a statement of intent.
- MH428 is equivalent for the values in use: without `havingValue`, any value
  other than `false` enables the filling, and an absent setting still disables
  it. The setting is written by the administrator only.
- MH446 is equivalent: `save` only delays the insertion of the profile to the
  end of the transaction. The rows saved, or undone, are the same.

### Limits

- `LIMITE` R106: an error of Jackson without a position normally gives `line
  -1, column -1`. A `null` position, so a `NullPointerException`, stays
  possible in theory; no known case causes it. The startup would still fail,
  and the message of that exception holds no value of the file. No defensive
  code was written, since no test could prove it.
- `LIMITE` R106: Jackson 3.1.5 reports column 0 for an empty file, and the
  test expects exactly that. Another version of Jackson may turn it red
  without any defect in the reader. It is also why MH389 leaves that case
  green.
- `LIMITE` R111: the web server already listens when the filling runs, since
  it is an `ApplicationRunner`. For a short time, a request could find empty
  tables, and a refused filling stops a server that had started to answer. No
  endpoint reads the content in slice 11b; this is to be reviewed in slice
  11c.
- `LIMITE` R113: `HomeSeederTest#fillsNothingWhenDisabled` was never seen red
  alone. Only MH425 turns it red, with the two other tests of R113.
- `LIMITE` R117: when the rollback fails after a refusal, Spring logs the
  original exception at `ERROR`, with the message of the database, so maybe a
  refused value. Read in the code of `TransactionTemplate`; no test covers it.
- `LIMITE` R30, seen with MH431: in the message of a primary key violation, H2
  quotes the whole stored row of the profile, here the content shipped with
  the application. It was seen only in the exception received by the test,
  never in the output of the application. Slice 11d, which writes the profile,
  must prove that the HTTP response holds nothing of it. Settled in slice 11d
  (R8, R11, R53 and R54).
- MH365, MH375 and MH413 are artificial: no option of Jackson accepts a word
  for an integer or a truncated document, and MH413 changes the test itself.
- The refusal at commit is proven with a fake transaction manager: the schema
  has no constraint checked at commit, so no real startup gets there.
- Tests green when written, since the code was already there or had nothing to
  fill, each with the mutations that turned it red:
  - `HomeSeedReaderTest#rejectsWrongEncoding` (1): MH379, MH388, MH389, MH408.
  - `HomeSeedReaderTest#readsStepTypes` (1): MH407, MH415.
  - `HomeSeedReaderLeakTest#missingFileHasNoCause` (1): MH378, MH416.
  - `HomeSeederTest#fillsNothingNextToAProfile` (1): MH432, MH433, MH436.
  - `HomeSeederTest#doesNotReadTheFileNextToAProfile` (1): MH432 to MH436.
  - `HomeSeederTest#fillsNothingWhenDisabled` (1): MH425.
  - `HomeSeederTest#fillsNothingUnderTheTestProfile` (1): MH425, MH427.
  - `HomeSeederTest#fillsNothingWithoutTheSetting` (1): MH425, MH426.
  - `HomeSeederCommitRefusalTest` (4): MH447, MH448, MH450 to MH455, MH459,
    MH461.
