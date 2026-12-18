package io.github.corentinferry.selection;

import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.FlushModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.transaction.TestTransaction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Import(RepositorySelectionService.class)
@ImportAutoConfiguration(JdbcTemplateAutoConfiguration.class)
class RepositorySelectionServiceTest {

	private static final String COUNT_BY_ID = "SELECT COUNT(*) FROM repository_selection WHERE github_id = ?";

	private final RepositorySelectionService service;
	private final RepositorySelectionRepository repository;
	private final JdbcTemplate jdbcTemplate;
	private final EntityManager entityManager;

	@Autowired
	RepositorySelectionServiceTest(RepositorySelectionService service, RepositorySelectionRepository repository,
			JdbcTemplate jdbcTemplate, EntityManager entityManager) {
		this.service = service;
		this.repository = repository;
		this.jdbcTemplate = jdbcTemplate;
		this.entityManager = entityManager;
	}

	// The test database is shared with the @SpringBootTest classes, whose
	// committed rows may still be there. The deletion runs inside the test
	// transaction: rolled back with it, or committed by the tests that commit.
	@BeforeEach
	void emptySelectionTable() {
		jdbcTemplate.update("DELETE FROM repository_selection");
	}

	@Test
	void addThenListContainsGithubId() {
		service.add(42L);

		assertEquals(List.of(42L), service.list());
	}

	@Test
	void addingSameGithubIdTwiceKeepsOneRow() {
		service.add(42L);
		service.add(42L);

		assertEquals(1, repository.count());
	}

	@Test
	void removeDeletesSelection() {
		service.add(42L);

		service.remove(42L);

		assertEquals(List.of(), service.list());
	}

	@Test
	void removingAbsentGithubIdIsNoOp() {
		service.add(42L);

		service.remove(99L);

		assertEquals(List.of(42L), service.list());
	}

	// The deletion bypasses the persistence context: an entity loaded before it
	// must not be served again from that context afterwards.
	@Test
	void removedSelectionIsNotFoundInTheSameTransaction() {
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", 42L);
		assertTrue(repository.findById(42L).isPresent(), "precondition: the selection is loaded");

		service.remove(42L);

		assertFalse(repository.findById(42L).isPresent(), "a removed selection is still served");
	}

	// An addition still pending in the persistence context must reach the
	// database even when a removal runs after it in the same transaction:
	// clearing the context without flushing it first would lose the addition.
	// The transaction is committed so that JDBC reads what really landed; the
	// committed rows are then deleted, since no rollback will.
	@Test
	void pendingAdditionSurvivesARemovalInTheSameTransaction() {
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", 42L);
		try {
			service.add(7L);
			service.remove(42L);
			TestTransaction.flagForCommit();
			TestTransaction.end();

			assertEquals(1, jdbcTemplate.queryForObject(COUNT_BY_ID, Integer.class, 7L),
					"the pending addition of 7 was lost");
			assertEquals(0, jdbcTemplate.queryForObject(COUNT_BY_ID, Integer.class, 42L),
					"the removal of 42 was not committed");
		} finally {
			jdbcTemplate.update("DELETE FROM repository_selection WHERE github_id IN (?, ?)", 7L, 42L);
		}
	}

	// Same scenario under FlushModeType.COMMIT, where Hibernate does not flush
	// before a query on its own: only the explicit flush of the deletion keeps
	// the pending addition from being dropped by the clear that follows. The
	// test above stays as the guard of the default mode.
	@Test
	void pendingAdditionSurvivesARemovalEvenWithCommitFlushMode() {
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", 42L);
		try {
			entityManager.setFlushMode(FlushModeType.COMMIT);
			assertEquals(FlushModeType.COMMIT, entityManager.getFlushMode(), "precondition: flush mode");
			service.add(7L);
			service.remove(42L);
			TestTransaction.flagForCommit();
			TestTransaction.end();

			assertEquals(1, jdbcTemplate.queryForObject(COUNT_BY_ID, Integer.class, 7L),
					"the pending addition of 7 was lost");
			assertEquals(0, jdbcTemplate.queryForObject(COUNT_BY_ID, Integer.class, 42L),
					"the removal of 42 was not committed");
		} finally {
			jdbcTemplate.update("DELETE FROM repository_selection WHERE github_id IN (?, ?)", 7L, 42L);
		}
	}

	@Test
	void listIsEmptyWhenNothingSelected() {
		List<Long> githubIds = service.list();

		assertNotNull(githubIds);
		assertTrue(githubIds.isEmpty());
	}

	@Test
	void listIsSortedByGithubIdAscending() {
		service.add(30L);
		service.add(10L);
		service.add(20L);

		assertEquals(List.of(10L, 20L, 30L), service.list());
	}

	@ParameterizedTest
	@ValueSource(longs = { 0L, -1L })
	void addRejectsNonPositiveGithubId(long githubId) {
		assertThrowsExactly(IllegalArgumentException.class, () -> service.add(githubId));

		assertEquals(0, repository.count());
	}

}
