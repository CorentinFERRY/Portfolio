# Slice 11b requirements traceability

Date: 2026-12-14
Slice: 11b (persistence of the home page content), group 0 (validation rules
of the text, `ContentRules`, R1 to R11 below)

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
| R10 | A violation carries the field and the rule; its message is `<field>: <code>`; the codes are a fixed contract, in this order: `missing`, `blank`, `too_long`, `line_break`, `carriage_return`, `control_character`, `format_character`, `lone_surrogate`, `line_separator`, `not_a_url`, `not_https`, `user_info`, `linkedin_host`, `linkedin_path`, `relative_path`, `email` | `ContentRulesTest#violationNamesFieldAndRule`, `#ruleCodesAreTheContract`; the field and rule checks of every refusal case | MH74 (message separator); MH75 (wrong field: 135 red); MH76 (wrong rule: 146 red); MH77 (one code renamed, artificial); MH78 (two rules swapped) | Proven |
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
