package io.github.corentinferry.selection;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ImportAutoConfiguration(JdbcTemplateAutoConfiguration.class)
class RepositorySelectionRepositoryTest {

	private final RepositorySelectionRepository repository;
	private final TestEntityManager entityManager;
	private final JdbcTemplate jdbcTemplate;

	@Autowired
	RepositorySelectionRepositoryTest(RepositorySelectionRepository repository,
			TestEntityManager entityManager, JdbcTemplate jdbcTemplate) {
		this.repository = repository;
		this.entityManager = entityManager;
		this.jdbcTemplate = jdbcTemplate;
	}

	// The test database is shared with the @SpringBootTest classes, whose
	// committed rows may still be there. The deletion runs inside the test
	// transaction, so it is rolled back with it.
	@BeforeEach
	void emptySelectionTable() {
		jdbcTemplate.update("DELETE FROM repository_selection");
	}

	@Test
	void savesSelectionAndReadsItBack() {
		repository.save(new RepositorySelection(42L));
		entityManager.flush();
		entityManager.clear();

		RepositorySelection reloaded = repository.findById(42L).orElseThrow();

		assertEquals(42L, reloaded.githubId());
	}

	// SimpleJpaRepository.delete() silently skips an entity it believes new. A
	// row read from the database must therefore be deletable; the row is
	// written by JDBC and the context cleared, so that the entity is loaded,
	// never one this context persisted itself.
	@Test
	void loadedSelectionIsDeleted() {
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", 9L);
		entityManager.clear();
		RepositorySelection loaded = repository.findById(9L).orElseThrow();

		repository.delete(loaded);
		entityManager.flush();

		assertEquals(0, jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM repository_selection WHERE github_id = ?", Integer.class, 9L));
	}

	// One statement that reports the rows it removed: a row deleted meanwhile by
	// another request gives 0, never an error. Rows written by JDBC and counted
	// by JDBC, so that neither side relies on this persistence context.
	@Test
	void deleteSelectionCountsDeletedRows() {
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", 9L);
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", 8L);
		entityManager.clear();

		assertEquals(1, repository.deleteSelection(9L), "first deletion of the id");
		assertEquals(0, repository.deleteSelection(9L), "second deletion of the same id");

		assertEquals(0, jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM repository_selection WHERE github_id = ?", Integer.class, 9L),
				"the deleted row is gone");
		assertEquals(1, jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM repository_selection WHERE github_id = ?", Integer.class, 8L),
				"the other row is kept");
	}

	@Test
	void duplicateGithubIdViolatesPrimaryKey() {
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", 7L);

		assertThrowsExactly(DuplicateKeyException.class,
				() -> jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", 7L));
	}

	@Test
	void nullGithubIdViolatesNotNullConstraint() {
		assertThrowsExactly(DataIntegrityViolationException.class,
				() -> jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", new Object[] { null }));
	}

}
