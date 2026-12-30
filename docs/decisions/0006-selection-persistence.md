# 0006 - Selection persistence

Date: 2026-11-24
Status: Accepted

## Context
The admin selection of published GitHub repositories must survive a local backend
restart. Early slices use H2 and PostgreSQL is planned later. The selection is
small and administered by one user, so simplicity is preferred over a migration
tool or a general-purpose ordering model.

## Decision
- The `repository_selection` table has one column, `github_id BIGINT NOT NULL`,
  used as the single-column primary key. The stable numeric GitHub id is the
  only persisted fact: no repository name and no display order are stored.
  `list()` sorts the ids in memory before returning them.
- `schema.sql` creates the table with `CREATE TABLE IF NOT EXISTS`, and
  `spring.jpa.hibernate.ddl-auto=validate` checks the entity mapping at startup.
  Flyway is deferred to the PostgreSQL migration.
- `spring.sql.init.mode=always` and `schema.sql` are temporary. They would also
  run against PostgreSQL, so they must be replaced when the database changes.
- `spring.jpa.open-in-view: false` is set because this is a REST API with no
  server-side view and no lazy loading to defer into a web layer.
- H2 stays in `runtime` scope, so it is also inside the production jar until
  PostgreSQL is introduced. The test profile uses in-memory H2, and the H2
  console is disabled.

## Limits assumed
- `add` uses `existsById` followed by `save`. Two concurrent additions of the
  same id can both pass the check and raise a primary-key violation. This is
  accepted for single-admin use; the error should be translated to HTTP 409 if
  concurrent administration becomes a requirement. Superseded by the slice 10
  amendment below: the violation is absorbed and both requests get 204.
- `list` sorts in memory and has no pagination. This is accepted for a small
  administered selection; a repository-derived ordered query can replace it if
  the list grows.

## PROUVÉ

- Schema creation and mapping: `PersistenceConfigurationTest#schemaCreatesRepositorySelectionTable`,
  `RepositorySelectionRepositoryTest#savesSelectionAndReadsItBack`.
- Constraints: `RepositorySelectionRepositoryTest#duplicateGithubIdViolatesPrimaryKey`
  and `RepositorySelectionRepositoryTest#nullGithubIdViolatesNotNullConstraint`.
- No-op removal and input validation: `RepositorySelectionServiceTest#removingAbsentGithubIdIsNoOp`
  and `RepositorySelectionServiceTest#addRejectsNonPositiveGithubId`.
- Ordering: `RepositorySelectionServiceOrderingTest#listSortsByGithubIdAscending`
  uses Mockito without Spring and was replayed successfully after mutation M2
  removed the sort. `RepositorySelectionServiceTest#listIsSortedByGithubIdAscending`
  checks the end-to-end contract, but is not the proof of sorting on its own.
- `ddl-auto=validate` was checked in both directions by mutations M3 and M4:
  renaming `github_id` in `schema.sql` and renaming the `@Column` in the entity
  made context startup fail with schema validation. All repository tests then
  failed together; this was a context startup failure, not a clean red in one
  named method.

## NON PROUVÉ - reserves

- M2 removed `NOT NULL` and the `PRIMARY KEY` together because the primary key
  implies non-nullability under H2. It proves the absence of any non-null
  protection, not `NOT NULL` alone. `github_id` is protected by both `NOT NULL`
  and the primary key.
- The first ordering test, `RepositorySelectionServiceTest#listIsSortedByGithubIdAscending`,
  passed by accident under H2 primary-key order before the Mockito test was
  added. The proof of sorting is
  `RepositorySelectionServiceOrderingTest#listSortsByGithubIdAscending`.
- M4 removed `existsById` and `RepositorySelectionServiceTest#addingSameGithubIdTwiceKeepsOneRow`
  stayed green. Sequential idempotence comes from `save` merging by id and from
  the primary key, not from `existsById`. Superseded by the slice 10
  amendment below: `save` now persists a new selection, and removing
  `existsById` makes that test fail (MP14).
- When validation is removed, `RepositorySelectionServiceTest#addRejectsNonPositiveGithubId`
  fails on the expected exception, but its `assertEquals(0, repository.count())`
  is not reached: `save` writes the row, `schema.sql` has no `CHECK > 0`, and
  the `@DataJpaTest` transaction rolls the row back. The test proves the
  exception, not database-level rejection in production.
- The `@Transactional` annotations on the service are not proven by
  `RepositorySelectionServiceTest`: those tests run inside the transaction
  managed by `@DataJpaTest`.

## Manual jar smoke test

This is a manual verification, not a repository test. Two successive starts of
the packaged jar were observed, one process at a time, with the PID captured,
that PID killed and waited for, and the port checked free between the starts.
No `ERROR` line appeared in the filtered startup output. `GET /api/health`
returned HTTP 200 on both starts, and `backend/data/portfolio.mv.db` was present
after each stop. Git ignores that path through the `*.mv.db` rule.

The file content was not read. The presence of `repository_selection` is deduced
from successful `ddl-auto=validate`, not read from the file. The second start did
not fail on an existing file while `spring.sql.init.mode=always` and
`CREATE TABLE IF NOT EXISTS` are configured; this is consistent with an
idempotent schema replay, but the script execution was not directly observed in
the filtered output.

No selection was written through the jar because no endpoint exposes that
operation. Survival of a selection across a restart is therefore NOT proven:
only startup on a file-backed URL and the non-failing second startup were
observed.

## Amendment: slice 10, group 3 (2026-12-04)

`PUT /api/admin/repositories/{id}/selection` adds a repository to the
selection. Two concurrent requests for the same id must both get 204, which
replaces the 409 considered above. Requirements R23 to R35 and their
mutations are in `docs/slice10-requirements.md`.

### Decisions

- **Persist rather than merge.** The id is assigned, never generated, so
  Spring Data took every `RepositorySelection` for an existing row and saved
  it with a merge: a read, then an insert only if nothing was read. The
  entity now implements `Persistable<Long>` with a `@Transient` flag, so that
  a new selection is persisted. A concurrent insert of the same id then always
  ends in a primary key violation, never in a silent read. With a merge, the
  deterministic race test passed without the absorption (counter-proof C1).
- **`@PrePersist`, not `@PostPersist`.** The flag turns false in
  `@PostLoad`, otherwise `SimpleJpaRepository.delete()` and `deleteAll()`
  skip a loaded entity (MP12a), and in `@PrePersist`. For an assigned id,
  Hibernate runs `@PostPersist` only after the insert, at flush, so an entity
  added then removed in the same transaction still looked new and was not
  deleted (`RepositorySelectionServiceTest#removeDeletesSelection`, MP12b).
- **Absorption limited to SQLState 23505.** `AdminRepositoryService.select`
  catches `DataIntegrityViolationException` around `add()` and absorbs it only
  when its cause chain holds an `SQLException` with SQLState 23505, the unique
  violation of the SQL standard on H2 as on PostgreSQL. The primary key is the
  only unique constraint of the table. Any other violation propagates (MP6).
- **`select` is not transactional.** The insert runs at the commit of the
  transaction of `add()`, so the violation surfaces from that call, where the
  catch sees it (MP2). Inside a wider transaction, it would surface at the
  outer commit, after the catch, and the request would fail (MP7).
- `existsById` stays in `add`: an id already selected gets 204 without any
  write attempt, so the common repeat goes through no primary key violation
  (MP14).

### Limits

- The GitHub check uses the cached client: a repository created a moment ago
  can get 404 until the cache entry expires.
- The race was only run on H2. Under PostgreSQL, a concurrent insert not yet
  committed makes the second insert wait, then fail with the same 23505; not
  run.

## Amendment: slice 10, group 4 (2026-12-04)

`DELETE /api/admin/repositories/{id}/selection` removes a repository from
the selection: 204 whether the id was selected or not, without any GitHub
call. Requirements R36 to R48 and their mutations are in
`docs/slice10-requirements.md`.

### Decisions

- **One delete statement.** `remove` no longer reads the row and then
  deletes the loaded entity. It runs
  `delete from RepositorySelection s where s.githubId = :githubId`, a
  `@Modifying` query with a bound parameter that returns the number of rows
  deleted. With a read then a delete, two concurrent removals both load the
  row; the second one's delete touches 0 rows at flush and fails. MD4
  restored that code and the deterministic race test observed the cause:
  Hibernate's `StaleStateException` (`Unexpected row count (expected row
  count 1 but was 0)`), wrapped in a `StaleObjectStateException` and
  translated by Spring into `ObjectOptimisticLockingFailureException`,
  without any `OptimisticLockException`. No handler takes it, so it would be
  a 500; under MockMvc no status is produced, since MockMvc rethrows the
  exception, so the 500 itself was not observed. The single statement leaves
  no window: the second removal deletes 0 rows and gets 204.
- **The removal no longer depends on `@PostLoad`.** No entity is loaded or
  built to be deleted. `@PostLoad` is still needed by `delete()` and
  `deleteAll()` on loaded entities, and stays proven by MP12a.
- **`flushAutomatically` and `clearAutomatically` are both kept.** The
  statement bypasses the persistence context. The clear after it stops a
  removed entity from being served again in the same transaction (MD5). The
  flush before it keeps an addition still pending in that transaction from
  being dropped by that clear. Hibernate's own AUTO flush covers that case
  only in flush mode AUTO: with the attribute removed, the AUTO test stayed
  green (MD6, the SQL log showing the insert sent before the delete), while
  the same scenario in flush mode COMMIT lost the addition (MD6b). The
  attribute forces the flush whatever the mode.
- **`remove` keeps its own `@Transactional`.** The query needs a
  transaction, and the controller opens none: without it, the explicit flush
  fails with `TransactionRequiredException` before the statement runs
  (MD13).

### Observed

- The CSRF filter runs before the authentication: without the cookie and
  without the token the DELETE gets 403, and under MD9 (CSRF ignored on
  `/api/admin/**`) that case became 401.

### Limits

- The race was only run on H2. Under PostgreSQL, the second delete waits
  for the first one's lock, then deletes 0 rows; not run.

## Amendment: slice 11b, group 5 (2026-12-17)

The home content is stored in the same database as the selection. Its
decisions and limits are in `docs/decisions/0019-home-content-persistence.md`.
The decisions above on the selection do not change.

### Decisions

- **`schema.sql` creates five tables**: `repository_selection`, and the four
  tables of the home content (`home_profile`, `home_bubble`, `home_step` and
  `home_hobby`), each with `CREATE TABLE IF NOT EXISTS`.
- **No `data.sql` and no Flyway.** The initial content is saved by an
  `ApplicationRunner`, in an empty database only, through the same Java rules
  as any other writing. The selection has no initial content.
- **Flyway is planned by ADR 0006 for the PostgreSQL migration in slice 13.**
  As a new dependency, its addition will be confirmed then. Until then,
  `schema.sql` and `spring.sql.init` manage the schema.

### Limits

- `CREATE TABLE IF NOT EXISTS` never changes a table that already exists. If
  the form of a table changes before Flyway, the local H2 file must be
  deleted, which erases both the selection and the home content. Superseded by
  the slice 11d amendment below: the file is moved, not deleted.
- `ddl-auto=validate` checks the columns and their types, not their length nor
  the constraints (ADR 0019).

## Amendment: slice 11d, group 5 (2026-12-30)

Since slice 11d, the administrator can change the profile and the bubbles of
the home page (ADR 0021). The local H2 file therefore holds content entered by
hand, which the initial content file cannot give back.

### Decisions

- **When the form of a table changes before Flyway, the local H2 file is moved
  out of `backend/data/`, not deleted.** The backend is stopped first, and the
  next start creates a new database. The moved file keeps the selection and
  the home content.

### Limits

- Nothing copies the old content into the new database: the selection and the
  changes of the administrator have to be entered again.
