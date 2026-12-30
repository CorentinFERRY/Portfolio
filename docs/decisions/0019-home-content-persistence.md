# 0019 - Home content persistence

Date: 2026-12-17
Status: Accepted (slice 11b)

## Context

The home page will show a profile, bubbles in groups (qualities, languages,
frameworks, tools, other hobbies), the steps of a timeline and the main
hobbies. The administrator must be able to change all of it later from the
dashboard, so it lives in the database, not in the frontend.

Slice 11b stores this content and fills an empty database. It adds no
endpoint: the public read comes in slice 11c, the admin writes in 11d, the
dashboard in 11e and the public page in 11f.

The content is personal, e-mail included. No value of it may reach a log or
the message of one of our exceptions.

Findings use the classification of ADR 0010 (`OBSERVE`, `DEDUIT`, `LIMITE`,
`POINT OUVERT`). Requirements, tests and mutations are in
`docs/slice11b-requirements.md` (R1 to R117, MH1 to MH461).

## Decisions

### Model

- **One profile, with the fixed id 1.** The constructor sets it, and the
  table holds `PRIMARY KEY` and `CHECK (id = 1)`. The entity does not
  implement `Persistable`, unlike `RepositorySelection` (ADR 0006): the guard
  against overwriting the profile is the one of the filling, below.
- **One table for all the bubbles**, with a group column. The other hobbies
  are a group of bubbles; the main hobbies, which have a description, have
  their own table.
- **Generated ids** (`IDENTITY`) for the bubbles, the steps and the hobbies.
- **Codes, not labels.** The status, the availability, the bubble group and
  the step type are Java enums stored by name in a `VARCHAR(32)` column.
  Their French labels belong to the frontend.
- **Absent is `NULL`**, and an empty text is refused, so that there is only
  one way to say that a value is absent. Optional values: the LinkedIn URL,
  the CV link, the work rhythm and the availability note of the profile; the
  place, the detail, the start month and the end of a step. The description
  of a main hobby is required.
- **Dates.** A year from 1950 to 2100, and a month when it is known. An
  ongoing step has no end. The months are compared only when both exist and
  the years are equal. A date in the future is accepted, so no rule depends
  on the clock.
- **Order.** Each list has a `position`, zero or more, without `UNIQUE`: gaps
  and equal positions are accepted, and the id decides between equal
  positions. Slice 11d will renumber them. Done in slice 11d for the bubbles,
  in slice 11d2 for the steps and the main hobbies.
- **Duplicate bubbles.** Two labels of a group that differ only by case are
  the same one. Java computes a key (`label_key`: the normalized label in
  lower case with `Locale.ROOT`, then NFC), and the table holds
  `UNIQUE (bubble_group, label_key)`. Two main hobbies may share a title.

### Rules in Java, the schema as a net

`ContentRules` is plain Java, called by the constructors of the entities. An
instance always holds the normalized form, whoever creates it: the filling
today, the admin endpoints in slice 11d.

The texts are normalized to NFC and stripped, CRLF becomes LF, and the
control and format characters are refused. The lengths are counted in code
points. LinkedIn must be an `https` URL of `linkedin.com` or
`www.linkedin.com` under `/in/`; the CV link is an `https` URL or a path that
starts with a single `/`. A violation names the field and the rule, never the
value.

The schema repeats what it can check simply (presence, length, codes, ranges,
uniqueness). It is a net, not the exact rule: a direct SQL insertion can
still store a blank title or a step that ends before it starts.

### `VARCHAR(2n)` for a limit of `n` code points

H2 2.4.240 counts the UTF-16 units of a text, and a code point takes at most
two of them. With `VARCHAR(n)`, H2 would refuse a text of emojis that Java
accepts. Each text column is therefore twice as long as its Java limit, and
the database is never stricter than Java. This stays the rule under
PostgreSQL: the columns do not go back to `n`.

### `CHECK` on a list of codes, written with `CASE`

`OBSERVE` (H2 2.4.240, plain JDBC, in memory and on file): a `CHECK` written
with `IN` stops working once the session that created the table is closed. A
valid code is then refused with SQLState `23514`, and the root cause is
`The database has been closed`. The same list written with `OR` is stored as
`IN`, and has the same defect. Once the file is closed and opened again, the
constraint works.

`DEDUIT`: the constant list keeps the session of its creation to compare the
values. On file, the defect would last from the startup that creates the
table to the next one, so for the very startup that fills it.

The four lists of codes are therefore written as
`CASE column WHEN 'CODE' THEN TRUE ... ELSE FALSE END`, which H2 stores as it
is. `BETWEEN` and `end_month IS NULL OR end_year IS NOT NULL`, which compares
no constant, were observed safe in the same conditions. The four
`*CheckSessionTest` classes close the session that created the tables, then
insert, so they do not depend on the order of the tests.

### What `ddl-auto=validate` does not see

- `OBSERVE`: the application starts without a primary key (MH112), and with a
  column that is too short (`description VARCHAR(5)`). `validate` compares the
  type codes of the columns, not their length (read in Hibernate 7.4.5).
- It does not check the `NOT NULL`, `UNIQUE` and `CHECK` constraints either.
  Each of them has its own JDBC test, which names the expected SQLState.
- `OBSERVE`: H2 checks `NOT NULL` before `CHECK`. Without its `NOT NULL`, a
  column of codes still refuses `NULL`, with `23513` from its `CASE` instead
  of `23502` (MH167, MH269). The tests tell them apart by the SQLState.
- For an enum stored by name, Hibernate expects an `ENUM` type under H2, but
  accepts a `VARCHAR` column as equivalent (`Dialect.equivalentTypes`), so no
  `@JdbcTypeCode` is needed. Not verified under PostgreSQL.

### Nothing of the content in the logs

Three Hibernate loggers are set in `application.yml`:

- `org.hibernate.orm.jdbc.bind` and `org.hibernate.orm.jdbc.extract` at
  `INFO`: at `TRACE`, they write every bound and every read value;
- `org.hibernate.orm.jdbc.error` at `ERROR`: at `WARN`, it writes the message
  of the database.

H2 quotes values in some of its messages: the stored row or key for a
duplicate (`23505`), the start of the text for a value that is too long
(`22001`). Tests read the real output of the production configuration after
such refusals, and guards read the effective level of the loggers.

### Initial filling

`HomeSeeder` is an `ApplicationRunner`. At startup, it reads
`home/initial-content.json` and saves it, in an empty database only.

- **The profile is the marker.** Once it is there, the file is not even read,
  and nothing is added, completed nor overwritten: a list that the
  administrator has emptied stays empty after a restart. Changing the file
  therefore changes nothing in a database already filled.
- **Rows without a profile stop the startup.** No known path leads there, so
  the filling does not guess.
- **One transaction.** The whole content is saved, or nothing. It is a
  `TransactionTemplate`, not an annotation, so that a refusal at the commit is
  caught in the same place as the others.
- **The same rules as any other writing.** The file goes through the
  constructors of the entities, then through the check of the duplicate
  bubbles.
- **A strict reader.** Unknown fields or groups, duplicate keys, missing
  groups and converted values are refused, since Jackson would otherwise
  accept or convert some mistakes in silence. Its mapper is private, so the
  one of the API does not change.
- **A refusal stops the startup**, with a message that names the place, the
  field and the rule, or the line and the column, or the SQLState. It has no
  cause: the exceptions of Jackson and of the database quote the value, and
  Spring Boot logs the exception that stops a startup.
- **The log gives numbers only**, written once the transaction is committed.
- **An explicit setting.** `portfolio.home.seed.enabled` is `true` in
  `application.yml` and `false` in the test profile. Without the setting,
  nothing is filled.

### Content of the initial file

The file is committed, with texts supplied by the administrator.

- The e-mail `contact@example.com` is the only provisional value. It must be
  replaced from the dashboard before the site goes live.
- `workRhythm` is absent on purpose. It is optional, so it is stored as
  `NULL`, and may be filled later from the dashboard.
- The LinkedIn URL is not in the file either, by choice of the administrator,
  who will enter it from the dashboard: no personal URL is written in the
  initial file.

## Options rejected

- **`data.sql`**: it runs at every startup, with no possible condition on the
  absence of the profile. The content would also go through SQL, without the
  Java rules (`ContentRules`) that the writes of the dashboard will use in
  slice 11d.
- **Flyway now**: Flyway is planned by ADR 0006 for the PostgreSQL migration in
  slice 13. As a new dependency, its addition will be confirmed then. Until
  then, `schema.sql` and `spring.sql.init` manage the schema.
- **`IN` or `OR` in the `CHECK` constraints**: the defect of H2 above.
- **A foreign key to a table of codes**: it works, but its refusal (`23506`)
  quotes the value, and the table of codes would have to be filled first.
- **Bean Validation**: the constructors call the rules, so an invalid entity
  cannot exist, and the custom rules (code points, NFC, `Cc` and `Cf`
  characters) are simpler to write in Java. To be discussed again in slice 11d
  for the HTTP input.
- **`VARCHAR(n)`**: stricter than Java under H2.
- **`UNIQUE` on the positions**: the renumbering of slice 11d would put two
  rows at the same position in the middle of a transaction. Sorting by
  position, then by id, is enough to make the order deterministic.

## Surviving mutations

One survivor is wanted: MH357 removes the settings of `bind` and `extract`.
Both loggers then inherit `INFO`, and the guard checks the effective level.
The settings stay as a statement of intent.

The others are equivalent, or covered by a second check:

- MH46 (`path == null` in the LinkedIn rule): the host check refuses the same
  URLs first.
- MH55 (a second `@` in the e-mail): the characters of the domain refuse it
  too. MH57 removes both checks, and is red.
- MH123 and MH124 (status as `ORDINAL`, with a `VARCHAR` type): Hibernate
  still stores the name.
- MH280 and MH339 (id removed from the sort of the steps, then of the
  hobbies): equivalent under H2 only, which reads the rows by primary key.
- MH428 (`havingValue` removed from the condition of the filling): any value
  other than `false` would enable it. Only the administrator writes this
  setting.
- MH446 (`save` instead of `saveAndFlush` for the profile): the insertion is
  only delayed, and the result is the same.

## Limits

- `LIMITE`: an emoji built with a zero width joiner is refused, since the
  joiner is a format character.
- `LIMITE`: an error of Jackson without a position normally gives
  `line -1, column -1`. A `null` position, so a `NullPointerException`, stays
  possible in theory; no known case causes it. The startup would still fail,
  without any value in the message.
- `LIMITE`: Jackson 3.1.5 reports column 0 for an empty file, and a test
  expects it. Another version may turn that test red without any defect.
- `LIMITE`: when the rollback fails after a refusal, Spring logs the original
  exception at `ERROR`, so maybe the refused value. Read in
  `TransactionTemplate`; no test covers it.
- `LIMITE`: a refusal at the commit is proven with a fake transaction manager
  only. No constraint of the schema is checked at that moment.
- `LIMITE`: no mutation turns the test of the setting at `false` red alone.

## Open points

Slice 11c, public read:

- `POINT OUVERT`: the web server already listens while the filling runs. A
  request could find empty tables for a short time, and a refused filling
  stops a server that had started to answer. Answered in ADR 0020: without a
  profile, `GET /api/home` answers 503.

Slice 11d, admin writes:

- `POINT OUVERT`: the exception of a refusal keeps the message of the
  database. For a duplicate primary key, H2 quotes the whole row of the
  profile (MH431), seen only in the exception received by a test, never in
  the output. It must be translated without being chained, and tested on the
  real output and on the HTTP response. Answered in ADR 0021 for the profile
  and the bubbles; postponed to slice 11d2 for the steps and the hobbies.
  Done there, see the slice 11d2 amendment below.
- `POINT OUVERT`: the violation of a duplicate bubble does not say which one
  it is. Answered below: not needed by the admin writes.
- `POINT OUVERT`: no maximum number of bubbles, steps or hobbies. Answered in
  ADR 0021 for the bubbles, 20 per group; postponed to slice 11d2 for the
  steps and the hobbies. Done there, see the slice 11d2 amendment below.
- `POINT OUVERT`: swapping two labels of a group in one transaction may break
  the `UNIQUE` constraint on the way. Answered below: not offered.
- `POINT OUVERT`: the positions have to be renumbered. Their check is written
  three times (`HomeBubble`, `HomeStep`, `HomeHobby`), and could then be
  shared. Answered in ADR 0021 for the bubbles; the check is shared by the
  three entities; the renumbering of the steps and the hobbies is postponed
  to slice 11d2. Done there, see the slice 11d2 amendment below.

Slice 13, PostgreSQL, where nothing of this slice has run yet:

- `POINT OUVERT`: play MH280 and MH339 again. SQL promises no order between
  equal positions, so they may no longer be equivalent.
- `POINT OUVERT`: check how `validate` sees an enum in a `VARCHAR` column, and
  which values the messages of the database quote.
- `POINT OUVERT`: check the `CHECK` constraints written with `CASE`, and the
  text columns in `VARCHAR(2n)`.
- `POINT OUVERT`: confirm the addition of Flyway, planned by ADR 0006. It would
  then manage the four tables of the home content too.

## Amendment: slice 11d, group 5 (2026-12-30)

Slice 11d adds the admin writes of the profile and of the bubbles. Its
decisions and limits are in `docs/decisions/0021-admin-home-writes.md`, its
requirements (R1 to R91) in `docs/slice11d-requirements.md`.

### Decisions

- **The profile gains a full name and a GitHub link.** `full_name` is required
  and `github_url` optional, with the columns twice as long as their Java
  limits, as above (R23, R25, R27, R28).
- **The exception of a refusal is not translated.** It still holds the message
  of the database. It is caught at the edge of the application, which answers
  a code and writes one line without message nor stack. Proven on the real
  output and on the HTTP response, for the profile and the bubbles (R8, R11,
  R53, R54, R88).
- **The duplicate bubble is not named.** An admin write sends one label, so
  the 409 `duplicate_bubble` can only be about that one (R69, R74). In the
  initial content, the refusal still does not say which bubble it is.
- **20 bubbles per group**, in the initial content too (R63, R64, R70).
- **No swap of two labels.** No route changes two labels at once, and the
  first of two renames is refused as a duplicate.
- **The deletion and the order renumber a group** from 0 to n-1 (R78, R80).
  The check of a position is written once, in `ContentRules.position` (R1).
- **The strict settings of the reader are shared.** `StrictJson` holds them for
  the initial content and for the bodies of the admin writes (R13).
- **Bean Validation is still not added.** The admin writes go through the same
  entities, so through the same rules.

### Limits

- `CREATE TABLE IF NOT EXISTS` does not add the new columns to a table that
  already exists. `DEDUIT`: `validate` then refuses to start on a database
  created before slice 11d. The README says what to do with the file.

### Postponed to slice 11d2

- The writes of the steps and of the main hobbies, with their maximum number,
  their renumbering and the HTTP answer of a refusal by the database (limit
  R82 of slice 11b). Done, see the amendment below.

## Amendment: slice 11d2, group 3 (2026-12-30)

Slice 11d2 adds the admin writes of the steps and of the main hobbies. Its
decisions and limits are in the slice 11d2 amendment of
`docs/decisions/0021-admin-home-writes.md`, its requirements (R1 to R52) in
`docs/slice11d2-requirements.md`. The numbers below are those of that document,
unless another slice is named.

### Decisions

- **20 steps and 10 main hobbies at most**, in the initial content too, where
  the limit is checked before the elements themselves (R5, R32). A file with 21
  steps stops the startup and saves nothing (R6); `DEDUIT` for 11 main hobbies,
  from the refusal of the reader (R32).
- **The deletion and the order renumber the whole list** from 0 to n-1 (R19,
  R21, R43, R45). The steps are one list, education and experience mixed.
- **A step or a main hobby that the database refuses shows no value.** The
  exception still holds the message of the database, with the start of the
  title. The answer is exactly 500 `internal_error`, with one ERROR line and
  without the title (R27, R50). The limits R82 and R98 of slice 11b are closed.
- **A renumbering checks the position only.** The schema is a net, so a direct
  SQL insertion can store a step or a main hobby that the constructor would
  refuse. Such a row does not block the renumbering of the others (R3, R30).
- The schema does not change.
