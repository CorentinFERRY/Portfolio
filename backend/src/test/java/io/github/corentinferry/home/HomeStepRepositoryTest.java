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
 * R80 and R81: a step is read back as written, each field lands in its own
 * column, the type by name, and the list is sorted by position, then id. The
 * context is flushed and cleared before every read, so that the rows come
 * from the database. Every value of a compared step is different, so that two
 * swapped fields are seen.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ImportAutoConfiguration(JdbcTemplateAutoConfiguration.class)
class HomeStepRepositoryTest {

	private final HomeStepRepository repository;
	private final TestEntityManager entityManager;
	private final JdbcTemplate jdbcTemplate;

	@Autowired
	HomeStepRepositoryTest(HomeStepRepository repository, TestEntityManager entityManager, JdbcTemplate jdbcTemplate) {
		this.repository = repository;
		this.entityManager = entityManager;
		this.jdbcTemplate = jdbcTemplate;
	}

	@Test
	void roundTripKeepsEveryField() {
		HomeStep saved = repository.save(
				new HomeStep(StepType.EXPERIENCE, "Developer", "Nantes", "First\nSecond", 2018, 5, 2019, 6, 7));
		flushAndClear();

		assertEquals(List.of(Arrays.asList(saved.id(), StepType.EXPERIENCE, "Developer", "Nantes", "First\nSecond",
				2018, 5, 2019, 6, 7)), storedSteps());
	}

	@Test
	void roundTripKeepsAbsentOptionals() {
		HomeStep saved = repository.save(
				new HomeStep(StepType.EXPERIENCE, "Developer", null, null, 2018, null, null, null, 7));
		flushAndClear();

		assertEquals(List.of(Arrays.asList(saved.id(), StepType.EXPERIENCE, "Developer", null, null,
				2018, null, null, null, 7)), storedSteps());
	}

	@Test
	void storesEachFieldInItsColumn() {
		HomeStep saved = repository.save(
				new HomeStep(StepType.EXPERIENCE, "Developer", "Nantes", "First\nSecond", 2018, 5, 2019, 6, 7));
		flushAndClear();

		assertEquals(List.of(Arrays.asList(saved.id(), "EXPERIENCE", "Developer", "Nantes", "First\nSecond",
				2018, 5, 2019, 6, 7)),
				jdbcTemplate.query("SELECT id, step_type, title, place, detail, start_year, start_month, end_year,"
						+ " end_month, position FROM home_step",
						(row, number) -> Arrays.asList(row.getObject(1), row.getObject(2), row.getObject(3),
								row.getObject(4), row.getObject(5), row.getObject(6), row.getObject(7),
								row.getObject(8), row.getObject(9), row.getObject(10))));
	}

	@Test
	void storesTypeByName() {
		save(StepType.EXPERIENCE, "Developer", 7);
		flushAndClear();

		assertEquals(List.of("EXPERIENCE"), jdbcTemplate.query("SELECT step_type FROM home_step",
				(row, number) -> String.valueOf(row.getObject(1))));
	}

	// Neither the insertion order nor the types grouped in either order give
	// the expected list.
	@Test
	void sortsByPositionWhateverTheType() {
		save(StepType.EXPERIENCE, "third", 2);
		save(StepType.EDUCATION, "second", 1);
		save(StepType.EXPERIENCE, "first", 0);
		flushAndClear();

		assertEquals(List.of("first", "second", "third"), sortedTitles());
	}

	// H2 keeps the rows in primary key order, so this test sees a reversed id
	// but not an id missing from the sort.
	@Test
	void breaksTiesById() {
		save(StepType.EXPERIENCE, "zeta", 1);
		save(StepType.EDUCATION, "mid", 1);
		save(StepType.EXPERIENCE, "alpha", 1);
		flushAndClear();

		assertEquals(List.of("zeta", "mid", "alpha"), sortedTitles());
	}

	private void save(StepType type, String title, int position) {
		repository.save(new HomeStep(type, title, null, null, 2018, null, null, null, position));
	}

	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	private List<List<Object>> storedSteps() {
		return repository.findAllByOrderByPositionAscIdAsc().stream()
				.map(step -> Arrays.<Object>asList(step.id(), step.type(), step.title(), step.place(), step.detail(),
						step.startYear(), step.startMonth(), step.endYear(), step.endMonth(), step.position()))
				.toList();
	}

	private List<String> sortedTitles() {
		return repository.findAllByOrderByPositionAscIdAsc().stream().map(HomeStep::title).toList();
	}

}
