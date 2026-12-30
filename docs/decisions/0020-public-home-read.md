# 0020 - Public home read

Date: 2026-12-18
Status: Accepted (slice 11c)

## Context

Slice 11b stores the content of the home page (profile, bubbles in groups,
steps, main hobbies) and fills an empty database at startup (ADR 0019). Slice
11c serves that content to the public site, read only. The admin writes come
in slice 11d, the dashboard in 11e and the public page in 11f.

The content is personal, e-mail included, and none of it may reach a log or
an error body.

Findings use the classification of ADR 0010 (`OBSERVE`, `DEDUIT`, `LIMITE`,
`POINT OUVERT`). Requirements, tests and mutations are in
`docs/slice11c-requirements.md` (R1 to R18, MO1 to MO59).

## Decisions

### Route

- **`GET /api/home`**, not `/api/profile`: the response holds a `profile`
  field among others, and the code lives in the `home` package.
- **`GET` only.** `SecurityConfig` gains one rule, `permitAll` for
  `GET /api/home`. Every other method (`POST`, `PUT`, `DELETE`, `PATCH`,
  `HEAD`, `OPTIONS`) and every other path under `/api/home` stays refused
  with 403 by the default denial (R14).
- **CORS inherited from `/api/**`**, as for `/api/projects` (ADR 0007): a
  listed origin is echoed, for `GET` only, without credentials; an unlisted
  origin and a preflight for `POST` are refused (R15). No configuration is
  added for the route.
- **The security headers of slice 8** (CSP, `Referrer-Policy: no-referrer`,
  `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`) are on the
  200, the 503 and the 403 (R16).
- **No caching duration of its own.** The route sets no cache header: the 200
  and the 503 carry the one of Spring Security,
  `no-cache, no-store, max-age=0, must-revalidate` (R17).
- **`Content-Type` exactly `application/json`**, without a charset, on the
  200 and on the 503 (R9, R13).

### Absent profile

- **503 `{"error":"profile_unavailable"}`**, without `Retry-After`, since the
  end of the absence cannot be known (R13). The read service raises
  `HomeUnavailableException`, whose message is fixed and holds no value;
  `HomeUnavailableAdvice` turns it into the 503 and logs nothing, since the
  absence is an expected state, not a failure.
- **The profile is read first.** It is the marker of a content saved in full
  (ADR 0019). Without it, no other table is read, even when they hold rows
  (R7), and the answer is the same 503 (R13).
- The seeder is not moved: the 503 covers the time the database is empty.

### Read transaction

- **`@Transactional(readOnly = true)`** on `HomeReadService.read`, with the
  default isolation. The four reads (profile, bubbles, steps, main hobbies)
  run in one active, read-only transaction (R8).
- `OBSERVE` (MO21): without `@Transactional`, `HomeReadServiceTest` stays
  green. The entities have no association, so nothing is loaded lazily and no
  read fails outside a transaction. The transaction is therefore proven by
  its name, not by a failure: `HomeReadServiceTransactionTest` reads the name
  of the current transaction in each of the four reads and expects
  `io.github.corentinferry.home.HomeReadService.read`. Without the annotation
  the four reads see no transaction (MO21); with `readOnly = false` they are
  not read-only (MO22).
- `open-in-view` stays `false`.

### Response

`HomeResponse` is a record built for the page; no entity is exposed.

- `profile`: `status`, `availability`, `availabilityNote`, `location`,
  `title`, `presentation`, `email`, `linkedin`, `cvLink`, `workRhythm`.
  Completed by the slice 11d amendment below: `fullName` and `githubUrl`.
- `bubbleGroups`: an array of `{group, labels}`. The five groups are always
  there, a group without a bubble with `labels: []` (R5, R6). The other
  hobbies (`OTHER_HOBBY`) stay a bubble group, as in ADR 0019, and are not
  moved to `mainHobbies`.
- `steps`: `type`, `title`, `place`, `detail`, `startYear`, `startMonth`,
  `endYear`, `endMonth`, the dates flat. An ongoing step has a `null` end
  (R3, R10).
- `mainHobbies`: `title`, `description`.
- **Neither id, nor position, nor `labelKey`.** The order of each array is
  the display order.
- **An absent value is a `null` that is present**, never a missing field nor
  an empty text (R2, R10).
- **Codes written by their name** (`SEEKING_JOB`, `QUALITY`, `EDUCATION`...),
  never by their number. Their French labels belong to the frontend (R11).

### Display order of the bubble groups

`QUALITY`, `OTHER_HOBBY`, `LANGUAGE`, `FRAMEWORK`, `TOOL`: the order of the
mock-ups, a constant of `HomeReadService` (R5).

- Not `BubbleGroup.values()`: the order of the enum is only the contract of
  the codes, and must not decide the page (MO1).
- Not the order of the repository, which sorts the groups by their stored
  name, so alphabetically (MO2).

The tests save the groups in another order (`TOOL`, `LANGUAGE`,
`OTHER_HOBBY`, `FRAMEWORK`, `QUALITY`), with positions against the order of
the ids, so that neither the insertion nor the ids give the expected order.

### E-mail exposed as it is

The e-mail is returned without masking. Anyone, robots included, can collect
it from this public route. The risk of collection is accepted.

### Text returned as it is

The texts are returned exactly as they are stored: no escaping and no new
filtering at the read (R12). They were checked when written (`ContentRules`,
ADR 0019). Rendering them escaped and checking that a link uses `https:` is
the job of the page, in slice 11f.

## Options rejected

- **`/api/profile`**: `profile` is only one field of the response.
- **`Retry-After` on the 503**: the end of the absence cannot be known.
- **`values()` or the alphabetical order for the groups**: see above.

## Limits

- `LIMITE`: the server answers before the initial content is saved.
  `OBSERVE` on 2026-12-18, at a startup of the packaged jar on a new
  database: the window lasts 0.409 s, from `Tomcat started` (14:33:41.680),
  when the server listens, to `Initial home content inserted`
  (14:33:42.089). `Started PortfolioBackendApplication` comes 0.392 s before
  the end of the filling.
  `DEDUIT`: in that window `GET /api/home` answers the 503. With
  `portfolio.home.seed.enabled=false`, nothing is filled, and the 503 lasts
  until a profile exists.
- `LIMITE`: `HomeResponse` is a record, so its `toString` holds every value,
  e-mail included. A log that writes the returned object would write it. No
  such log is configured and no test covers it.
- `LIMITE`: an unexpected failure of the read (the database unreachable, for
  example) is not handled by `HomeUnavailableAdvice`. `DEDUIT`: it goes
  through the default error dispatch of ADR 0010 and answers 500. No test of
  this slice covers it.
- `LIMITE`: with the default isolation, each read sees what was committed
  before it. Today only the seeder writes, in one transaction, and the
  profile is read first. Once slice 11d writes the profile and the bubbles
  separately, a read could combine an old profile with new bubbles. Answered
  in ADR 0021: accepted, as long as each write changes one table.
- `LIMITE`: MO6 to MO8 (bubbles, steps, then hobbies read without
  `ORDER BY`) depend on H2, which gives the rows in the order of the primary
  key. To be played again on PostgreSQL in slice 13.
- `LIMITE` R11: only the statuses were seen red by their value (MO44). The
  availabilities, the bubble groups and the step types were seen red only
  through their status code.
- `LIMITE` R15: three CORS assertions (the `Vary` line, the body of the
  refusal, the absent `Access-Control-Allow-Origin`) were proven by test
  mutations only. That behaviour belongs to the CORS filter of Spring
  Security.
- `LIMITE` R18: the mutations that put a label in the 503 body or in a log,
  or invert the check of the profile, are artificial. The code has no such
  path; they show that the leak tests would see it.
- `LIMITE`: a CV link may be a relative path (`/...`, ADR 0019), which is not
  an `https:` URL. Slice 11f must decide how the page renders it.

## Follow-ups

- Slice 11f: the TypeScript type of the response and the service that calls
  `GET /api/home`, escaped rendering, `https:` check of the links, the
  relative CV link.
- Slice 11d: the admin writes, and with them the risk of an old profile read
  with new bubbles. Answered in ADR 0021.
- Slice 13: MO6 to MO8 on PostgreSQL.

## Amendment: slice 11d, group 5 (2026-12-30)

Slice 11d adds two values to the profile and the first admin writes. Its
decisions and limits are in `docs/decisions/0021-admin-home-writes.md`. The
decisions above on the route, the 503 and the read transaction do not change.

### Decisions

- **`profile` has 12 fields**, in this order: `fullName`, `status`,
  `availability`, `availabilityNote`, `location`, `title`, `presentation`,
  `email`, `linkedin`, `githubUrl`, `cvLink`, `workRhythm`. `fullName` is
  required; an absent `githubUrl` is a `null` that is present (R34 of slice
  11d).
- **The default isolation is kept.** A read never shows half of a write. It
  can mix two distinct writes, and so show a combination that never existed.
  It is to be reviewed if a write ever changes several tables (ADR 0021).

### Observed

- `OBSERVE` on 2026-12-23, with the packaged jar on a new database: after
  `Started PortfolioBackendApplication`, `GET /api/home` answered 503 once,
  then 200 less than 0.4 s later. The 503 of the first limit above was a
  `DEDUIT` until then.
