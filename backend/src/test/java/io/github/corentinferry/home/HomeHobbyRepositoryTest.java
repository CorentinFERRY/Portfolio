package io.github.corentinferry.home;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R96 and R97: a hobby is read back as written, each field lands in its own
 * column, and the list is sorted by position, then id. The context is flushed
 * and cleared before every read, so that the rows come from the database.
 * Every value of a compared hobby is different, so that two swapped fields
 * are seen.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ImportAutoConfiguration(JdbcTemplateAutoConfiguration.class)
class HomeHobbyRepositoryTest {

	private final HomeHobbyRepository repository;
	private final TestEntityManager entityManager;
	private final JdbcTemplate jdbcTemplate;

	@Autowired
	HomeHobbyRepositoryTest(HomeHobbyRepository repository, TestEntityManager entityManager,
			JdbcTemplate jdbcTemplate) {
		this.repository = repository;
		this.entityManager = entityManager;
		this.jdbcTemplate = jdbcTemplate;
	}

	@Test
	void roundTripKeepsEveryField() {
		HomeHobby saved = repository.save(new HomeHobby("Reading", "First\nSecond", 7));
		flushAndClear();

		assertEquals(List.of(Arrays.asList(saved.id(), "Reading", "First\nSecond", 7)), storedHobbies());
	}

	@Test
	void storesEachFieldInItsColumn() {
		HomeHobby saved = repository.save(new HomeHobby("Reading", "First\nSecond", 7));
		flushAndClear();

		assertEquals(List.of(Arrays.asList(saved.id(), "Reading", "First\nSecond", 7)),
				jdbcTemplate.query("SELECT id, title, description, position FROM home_hobby",
						(row, number) -> Arrays.asList(row.getObject(1), row.getObject(2), row.getObject(3),
								row.getObject(4))));
	}

	// The insertion order is the reverse of the expected one.
	@Test
	void sortsByPosition() {
		save("third", 2);
		save("second", 1);
		save("first", 0);
		flushAndClear();

		assertEquals(List.of("first", "second", "third"), sortedTitles());
	}

	// H2 keeps the rows in primary key order, so this test sees a reversed id
	// but not an id missing from the sort.
	@Test
	void breaksTiesById() {
		save("zeta", 1);
		save("mid", 1);
		save("alpha", 1);
		flushAndClear();

		assertEquals(List.of("zeta", "mid", "alpha"), sortedTitles());
	}

	private void save(String title, int position) {
		repository.save(new HomeHobby(title, "Description", position));
	}

	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	private List<List<Object>> storedHobbies() {
		return repository.findAllByOrderByPositionAscIdAsc().stream()
				.map(hobby -> Arrays.<Object>asList(hobby.id(), hobby.title(), hobby.description(), hobby.position()))
				.toList();
	}

	private List<String> sortedTitles() {
		return repository.findAllByOrderByPositionAscIdAsc().stream().map(HomeHobby::title).toList();
	}

}
