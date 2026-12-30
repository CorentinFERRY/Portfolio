# 0021 - Admin home writes

Date: 2026-12-30
Status: Accepted (slice 11d)

## Context

The home content is stored and filled since slice 11b (ADR 0019), and served
to the public site since slice 11c (ADR 0020). Slice 11d lets the
administrator change it: the profile, and the bubbles of the five groups. It
also adds the full name and the GitHub link to the profile. The steps and the
main hobbies are read by the admin, but not written yet: that is slice 11d2.
Done there: see the slice 11d2 amendment below.
The dashboard comes in slice 11e.

The content is personal, e-mail included. No value of it may reach a log or
an error body, and a refused value may not either.

Findings use the classification of ADR 0010 (`OBSERVE`, `DEDUIT`, `LIMITE`,
`POINT OUVERT`). Requirements, tests and mutations are in
`docs/slice11d-requirements.md` (R1 to R91, MW1 to MW263). `OBSERVE` on
2026-12-23 refers to the 19 requests sent with curl to the packaged jar,
listed there in group 5.

## Decisions

### Routes

All under `/api/admin/home`, so behind the session cookie, and the CSRF token
for a write (R55, R89).

| Route | Body | Accepted |
| --- | --- | --- |
| `GET /api/admin/home` | none | 200, the whole content with the ids |
| `PUT /api/admin/home/profile` | the 12 values of the profile | 204 |
| `POST /api/admin/home/bubbles` | `group`, `label` | 201, `id` and normalized `label` |
| `PUT /api/admin/home/bubbles/{id}` | `label` | 204 |
| `DELETE /api/admin/home/bubbles/{id}` | none | 204 |
| `PUT /api/admin/home/bubbles/groups/{group}/order` | `ids`, all the ids of the group | 204 |

Eight more routes since slice 11d2: see the amendment below.

### Admin read, with the ids

- `GET /api/admin/home` gives the public content plus the id of each bubble,
  step and main hobby, which the dashboard needs to name what it changes.
  Neither position nor label key (R36).
- **Its own records.** `AdminHomeResponse` shares none with `HomeResponse`, so
  an id added for the admin cannot reach the public answer (R41).

### One write, one table

- **Each admin write changes one table, in one transaction** (R51, R84). The
  deletion of a bubble and the renumbering of its group are one transaction
  too: if the renumbering fails, the bubble comes back (R79).
- **A read never shows half of a write. It can mix two distinct writes, and so
  show a combination that never existed**: the old profile is read, then a
  `PUT` of the profile and a `POST` of a bubble are committed, then the new
  bubbles are read.
- That takes two writes committed during one read, and the next request is
  right. Accepted as a limit.
- `DEDUIT` from the code and from the default isolation: each table is read by
  one query, and each query sees what was committed before it. No test runs a
  read and two writes at the same time.
- **If a write ever changes several tables, the isolation of the public read
  must be reviewed** (`REPEATABLE READ`). The initial filling already writes
  four tables, but in one transaction and in an empty database only: a read
  that finds no profile answers 503 and reads nothing else (ADR 0020).

### The PUT never creates the profile

- `PUT /api/admin/home/profile` replaces the 12 values, all or nothing. An
  optional value left out is cleared (R42, R44, R50).
- **Without a profile, every write answers 503 `profile_unavailable`** and
  creates nothing (R49, R71, R77, R82). The profile marks a content saved in
  full (ADR 0019): a write that created it would make an empty home page look
  complete, and the initial filling would never run again.

### Positions set by the server

- **No request holds a position.** A new bubble goes after the last one of its
  group; a deletion and an order give the group the positions 0 to n-1 (R66,
  R78, R80).
- An order is the list of all the ids of the group. A list that is not exactly
  the group was made from an outdated page: it is refused whole, never applied
  in part (R81).

### 20 bubbles per group

One constant of `HomeBubbles`, used by the initial content and by the creation
(R63, R64, R70). A rename does not apply it (R72). In a full group, a label
already there is answered `duplicate_bubble`, not `limit_reached`: deleting
another bubble would not make that label acceptable.

### Strict JSON for the marked bodies only

- **The four request records of these routes carry `@StrictJsonBody`** and are
  read with the settings of `StrictJson`, shared with the reader of the
  initial content. An unknown field, a repeated key, a number for a text or
  for an enum are refused, not converted (R13, R15, R47, R86). Six records
  since slice 11d2: see the amendment below.
- **The other bodies keep the reading of Spring Boot**, the login among them,
  so what slice 9 proved does not change (R16).
- It matters for the order: read loosely, an id sent as a text or as a decimal
  would be converted to a known id, and the group reordered (MW211).
- A test fails if a route under `/api/admin/home` reads a body that is not
  marked, or that has a primitive component: an absent number would silently
  become 0 (R59).

### Order of the refusals

The security filters come first: 403 without the CSRF token, then 401 without
a session. Then, by route:

| Route | Order |
| --- | --- |
| `PUT profile` | unusable body (400), absent profile (503), content (400) |
| `POST bubbles` | unusable body (400), absent profile (503), content (400), duplicate (409), limit (409) |
| `PUT bubbles/{id}` | unusable body or id (400), absent profile (503), unknown id (404), content (400), duplicate (409) |
| `DELETE bubbles/{id}` | invalid id (400), absent profile (503), unknown id (404) |
| `PUT bubbles/groups/{group}/order` | unusable body, list or group (400), absent profile (503), outdated list (409) |

For the steps and the main hobbies, see the slice 11d2 amendment below.

### Error codes

| Status | Body | Meaning |
| --- | --- | --- |
| 400 | `{"error":"invalid_request"}` | body, id, group or list that cannot be used |
| 400 | `{"error":"invalid_content","field":...,"rule":...}` | a content rule is broken; never the value |
| 401 | `{"error":"unauthorized"}` | no valid session |
| 403 | the default error body of Spring Boot | no valid CSRF token |
| 404 | `{"error":"bubble_not_found"}` | no bubble has this id |
| 409 | `{"error":"duplicate_bubble"}` | label already in the group, whatever its case |
| 409 | `{"error":"limit_reached"}` | the group already holds 20 bubbles |
| 409 | `{"error":"stale_order"}` | the list is not exactly the group |
| 500 | `{"error":"internal_error"}` | any other failure of the database |
| 503 | `{"error":"profile_unavailable"}` | no profile |

Completed by the slice 11d2 amendment below: two more 404, and `limit_reached`
and `stale_order` for the steps and the main hobbies too.

`OBSERVE` on 2026-12-23: the 403 for a missing CSRF token holds `timestamp`,
`status`, `error` and `path` only, neither message, nor stack, nor a value
that was sent.

`HomeContentWriteAdvice` applies only to the controllers marked
`@HomeContentWrites`. The other endpoints keep their answers, and a test
fails if a route under `/api/admin/home` is on a controller without the mark
(R10, R59).

### The 409 of the database, recognised by the name of the constraint

- Java looks for the duplicate first. If it saw nothing, because another
  request committed in between, `uq_home_bubble_group_label_key` refuses the
  row, with the same 409 (R85).
- **Only the name of the constraint tells it apart.** A duplicate primary key
  has the same SQLState, `23505`, and the same kind (R6, MW8, MW9).
- The name is searched along the whole cause chain. Only its first word is
  compared, without the schema prefix nor the case; without a name, the answer
  is a 500 (R5, R12). Under H2 the name comes from the message of the
  database, which may quote the value: it is never logged nor returned.

### A 500 leaves one line, without message nor stack

A 500 `internal_error` writes exactly one ERROR line: a fixed text, the type
of the root cause and its SQLState when there is one. Never the message, the
stack or the value, since H2 quotes the refused row (R11, R54, R88). A 400, a
404, a 503 and the 409 `duplicate_bubble` write no line at WARN or ERROR (R11,
R54, R87). `DEDUIT` from the code for `limit_reached` and `stale_order`: their
handlers log nothing either, but no test reads the output. Proven since: see
the slice 11d2 amendment below.

### The LinkedIn rule stays as it is

- **LinkedIn is checked less strictly than GitHub, on purpose.** `https`, the
  exact host and the path `/in/` are already required, only the administrator
  writes this field, and a URL copied from LinkedIn may carry a trailing slash
  or parameters.
- **The GitHub rule is stricter, because the URL of a GitHub profile has only
  one segment**: `https://github.com/` and one identifier, without port, query,
  fragment, trailing slash nor second segment (R19, R20).

What the LinkedIn rule lets through:

| Form | Status |
| --- | --- |
| Trailing slash | Tested (`ContentRulesTest#acceptsLinkedInProfiles`) |
| Empty port, `https://www.linkedin.com:/in/...` | `OBSERVE` on 2026-12-23: accepted, stored and served as it was sent, `:` included |
| Query, fragment, sub-path, `%2F` | `DEDUIT` from the code of `ContentRules.optionalLinkedIn`, not run |

### The CSRF cookie is cleared by every authenticated request

- `OBSERVE` on 2026-12-23: every request that carried the session and the CSRF
  cookie, and that passed both checks, got an answer that clears the CSRF
  cookie: 200, 201, 204, 400 and 409, a plain `GET` included. The refusals of
  the security filters, 403 and 401, did not clear it.
- `DEDUIT` from the bytecode of Spring Security 7.1.1, not run in a debugger:
  1. our `SessionCreationPolicy.STATELESS` makes `SessionManagementConfigurer`
     add a `SessionManagementFilter`, which it leaves out by default;
  2. in stateless mode, that filter uses a `NullSecurityContextRepository`,
     whose `containsContext` is always false, so it takes every authenticated
     request for a new login;
  3. it then calls `CsrfAuthenticationStrategy`, registered by
     `CsrfConfigurer`. When the request carries a CSRF token, that class saves
     a `null` token, which clears the cookie.

  A 403 comes from `CsrfFilter`, which runs before that filter. Without a
  session there is no authentication, so the third step does not happen.
- The configuration is not changed. The frontend already asks for a token
  before each change of the selection (ADR 0016), and the dashboard of slice
  11e must do the same.

## Options rejected

- **The duplicate recognised by its SQLState or by its kind**: a duplicate
  primary key would be answered as a duplicate bubble (MW8, MW9).
- **The limit checked before the duplicate**: see "20 bubbles per group".
- **An order applied in part when the list is not exactly the group**: the list
  was made from an outdated page, which has to be read again.
- **A lock, or a version sent back by the client**: there is one
  administrator, and the last write wins.
- **`REPEATABLE READ` on the public read now**: no write changes several
  tables.
- **Bean Validation**, left open by ADR 0019: the constructors of the entities
  already apply every rule, and the dependency is not added.

## Limits

- `LIMITE`: a read can mix two distinct writes, see "One write, one table".
- `LIMITE`: with two admin tabs, the last write of the profile wins, without a
  warning.
- `LIMITE`, `DEDUIT`, not tested: two `DELETE` of the same bubble at the same
  time can give a 500 for one of them, instead of a 404.
- `LIMITE`, `DEDUIT`, not tested: two `POST` in the same group at the same time
  can exceed 20 bubbles, since each one counts before the other is committed.
  With the same label, the unique constraint still refuses one of them.
- `LIMITE`, `DEDUIT`, not tested: these two `POST` can also give their bubbles
  the same position, since each one reads the last position before the other is
  committed, and the schema has no `UNIQUE` on it. The id then decides their
  order when they are read, and the next deletion or order in the group
  renumbers it.
- `LIMITE`, `DEDUIT`, not tested: an order can write back the old label of a
  bubble renamed in the meantime, since Hibernate updates every column of a
  changed row.
- `LIMITE`: two bubbles of a group cannot exchange their labels in one
  request: the first rename is a duplicate.
- `LIMITE`: the curl scenario read its cookies from a file that it did not
  write again after each answer. The exact sequence of a browser, which obeys
  the clearing of the CSRF cookie, was not run. Run since with curl, see the
  slice 11d2 amendment below; not yet in a browser.

## Follow-ups

- Slice 11d2 (the three points are done, see the amendment below):
  - the writes of the steps and of the main hobbies, with their maximum
    number and their renumbering;
  - the limit R82 of slice 11b: the exception of a refused step keeps the
    start of the value. Prove that it does not reach the HTTP answer;
  - prove on the HTTP answer that a step that ends before it starts is refused
    with 400 `invalid_content` and the rule `end_before_start`, on the field
    `step.endYear`, or `step.endMonth` when the years are equal.
- Slice 11e: ask for a CSRF token just before each write, with no other
  authenticated request between the two. Another one would clear the cookie,
  and the write would get a 403 (`DEDUIT`). Check the real sequence in a
  browser. The 403 was observed since with curl, see the slice 11d2 amendment
  below; the check in a browser remains.
- Slice 13: check `getConstraintName()` again on PostgreSQL. If the name has
  another form there, a duplicate seen only by the database would answer 500
  instead of 409.

## Amendment: slice 11d2, group 3 (2026-12-30)

Slice 11d2 adds the admin writes of the steps and of the main hobbies. Its
requirements (R1 to R52) and mutations (MX1 to MX164) are in
`docs/slice11d2-requirements.md`: in this amendment, the numbers are those of
that document, unless another slice is named. `OBSERVE` on 2026-12-30 refers
to the 39 requests sent with curl to the packaged jar, listed there in group 3.

### Routes

All under `/api/admin/home`, with the session cookie and the CSRF token (R28,
R51).

| Route | Body | Accepted |
| --- | --- | --- |
| `POST steps` | `type`, `title`, `place`, `detail`, `startYear`, `startMonth`, `endYear`, `endMonth` | 201, `id` and the 8 normalized values |
| `PUT steps/{id}` | the same 8 values | 204 |
| `DELETE steps/{id}` | none | 204 |
| `PUT order/steps` | `ids`, all the ids of the timeline | 204 |
| `POST hobbies` | `title`, `description` | 201, `id` and the 2 normalized texts |
| `PUT hobbies/{id}` | the same 2 texts | 204 |
| `DELETE hobbies/{id}` | none | 204 |
| `PUT order/hobbies` | `ids`, all the ids of the main hobbies | 204 |

- **The order is not under the list it changes.** A `DELETE` on `steps/order`
  would reach the route of one step, with `order` as its id, and be answered
  400 instead of 405 (MX68). `DEDUIT` for the main hobbies, whose routes have
  the same form.
- **A `PUT` replaces every value.** An optional value of a step left out is
  cleared (R14). A main hobby has none: a text left out is refused with the
  rule `missing`, neither cleared nor kept (R40).

### The rules above hold for the two lists

- **One write, one table, one transaction.** A write of the steps changes
  `home_step` only (R24), a write of the main hobbies `home_hobby` only (R48).
  A deletion and its renumbering are one transaction (R20, R44). So the public
  read keeps its default isolation, with the limit already accepted above.
- **Without a profile, every write answers 503 `profile_unavailable`** and
  creates nothing (R13, R18 and R22 for the steps, R38, R42 and R46 for the
  main hobbies).
- **No request holds a position.** A new element goes after the last one (R7,
  R33); a deletion and an order give the positions 0 to n-1 (R19, R21, R43,
  R45). The timeline is one list, education and experience mixed.
- **Strict JSON.** Six request records now carry `@StrictJsonBody`: the
  profile, the new bubble, the label of a bubble, the step, the main hobby, and
  one record for the three orders (R25, R49).

### 20 steps, 10 main hobbies

One constant each, in `HomeSteps` and in `HomeHobbies`, used by the creation
(R12, R37) and by the initial content (R4, R5, R31, R32). An update does not
apply it, since it adds nothing (R14, R39).

### Order of the refusals and new codes

After the 403 and the 401 of the security filters:

| Route | Order |
| --- | --- |
| `POST steps`, `POST hobbies` | unusable body (400), absent profile (503), content (400), limit (409) |
| `PUT steps/{id}`, `PUT hobbies/{id}` | unusable body or id (400), absent profile (503), unknown id (404), content (400) |
| `DELETE steps/{id}`, `DELETE hobbies/{id}` | invalid id (400), absent profile (503), unknown id (404) |
| `PUT order/steps`, `PUT order/hobbies` | unusable body or list (400), absent profile (503), outdated list (409) |

| Status | Body | Meaning |
| --- | --- | --- |
| 404 | `{"error":"step_not_found"}` | no step has this id |
| 404 | `{"error":"hobby_not_found"}` | no main hobby has this id |
| 409 | `{"error":"limit_reached"}` | also: 20 steps, or 10 main hobbies, are already there |
| 409 | `{"error":"stale_order"}` | also: the list is not exactly the timeline, or the main hobbies |

### A move checks the position only

`HomeStep.moveTo` and `HomeHobby.moveTo` do not check the other values again,
unlike `HomeBubble.moveTo`. The schema accepts a step that ends before it
starts, and a title that is empty or too long for Java. Checked again, one such
row would block every deletion and every order of its list (MX11, MX93).

### No duplicate rule

Two identical steps, or two identical main hobbies, are accepted, on the
creation (R11, R36) and on the update (R14, R39). The same job can be held
twice, and nothing in the schema tells two such rows apart.

### What this slice proves

- **A step that ends before it starts** is refused on the HTTP answer, by the
  `POST` (R10) and by the `PUT` (R16): 400 `invalid_content`, rule
  `end_before_start`, on `step.endYear`, or on `step.endMonth` when the years
  are equal. The constructor of `HomeStep` is the only defence (MX22, MX37).
- **The limits R82 and R98 of slice 11b are closed**: a step (R27) or a main
  hobby (R50) refused by the database with `22001` gives exactly 500
  `internal_error` and one ERROR line. The title is in the exception, in
  neither the answer nor the output.
- **`limit_reached` and `stale_order` write no line at WARN or ERROR.** Both
  are proven for the steps, each handler by its own mutation (R26, MX81, MX82),
  and `stale_order` for the main hobbies too (R50, MX153). `DEDUIT` for the
  other uses, which go through the same two handlers.

### The CSRF token, as a browser would handle it

`OBSERVE` on 2026-12-30, with a cookie file that curl read and wrote again at
each request:

1. `GET /api/auth/csrf`: a token is in the file;
2. `GET /api/admin/home`, authenticated: 200, and the cookie is cleared;
3. `POST hobbies`, so without a token: 403, with a new CSRF cookie;
4. `GET /api/auth/csrf`: 204, and the token of the 403 is kept;
5. the same `POST`: 201.

- So a token must be asked for just before each write, with no other
  authenticated request between the two. The cause in Spring Security, given
  above, stays `DEDUIT`.
- The body of the 403 is the one described above, on a step route and on two
  main hobby routes: `timestamp`, `status`, `error` and `path` only.
- `LIMITE`: curl only imitates the clearing of the cookie. The check in a real
  browser remains to be done in slice 11e.

### Limits

`LIMITE`, `DEDUIT`, not tested, for two requests at the same time, as for the
bubbles:

- two `DELETE` of the same element can give a 500 for one of them, instead of a
  404;
- two `POST` can exceed 20 steps or 10 main hobbies, and give two elements the
  same position;
- an order can write back the old values of an element updated in the meantime.

### Follow-ups

- Slice 11e: a new step goes to the end of the timeline, so the dashboard must
  let the administrator move it up at once.
