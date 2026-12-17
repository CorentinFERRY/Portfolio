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
 * R47 and R48: a bubble is read back as written, each field lands in its own
 * column, the group by name, and the list is sorted by group, position, then
 * id. The context is flushed and cleared before every read, so that the rows
 * come from the database. In the sort tests, the insertion order and the
 * alphabetical order both differ from the expected one, or from each other
 * when the insertion order is the expected one: H2 may return the rows in
 * either order when a criterion is missing.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ImportAutoConfiguration(JdbcTemplateAutoConfiguration.class)
class HomeBubbleRepositoryTest {

	private final HomeBubbleRepository repository;
	private final TestEntityManager entityManager;
	private final JdbcTemplate jdbcTemplate;

	@Autowired
	HomeBubbleRepositoryTest(HomeBubbleRepository repository, TestEntityManager entityManager,
			JdbcTemplate jdbcTemplate) {
		this.repository = repository;
		this.entityManager = entityManager;
		this.jdbcTemplate = jdbcTemplate;
	}

	@Test
	void roundTripKeepsEveryField() {
		HomeBubble saved = save(BubbleGroup.TOOL, "Git", 7);
		flushAndClear();

		assertEquals(List.of(Arrays.asList(saved.id(), BubbleGroup.TOOL, "Git", "git", 7)),
				repository.findAllByOrderByGroupAscPositionAscIdAsc().stream()
						.map(bubble -> Arrays.asList(bubble.id(), bubble.group(), bubble.label(), bubble.labelKey(),
								bubble.position()))
						.toList());
	}

	@Test
	void storesEachFieldInItsColumn() {
		HomeBubble saved = save(BubbleGroup.TOOL, "Git", 7);
		flushAndClear();

		assertEquals(List.of(Arrays.asList(saved.id(), "TOOL", "Git", "git", 7)),
				jdbcTemplate.query("SELECT id, bubble_group, label, label_key, position FROM home_bubble",
						(row, number) -> Arrays.asList(row.getObject(1), row.getObject(2), row.getObject(3),
								row.getObject(4), row.getObject(5))));
	}

	// TOOL is not first in the enum: stored by rank, it would read 3.
	@Test
	void storesGroupByName() {
		save(BubbleGroup.TOOL, "Git", 7);
		flushAndClear();

		assertEquals(List.of("TOOL"), jdbcTemplate.query("SELECT bubble_group FROM home_bubble",
				(row, number) -> String.valueOf(row.getObject(1))));
	}

	// The order of the groups is the one of their codes; the display order is
	// decided by the caller (slice 11c).
	@Test
	void keepsGroupsTogether() {
		save(BubbleGroup.TOOL, "Git", 0);
		save(BubbleGroup.LANGUAGE, "Java", 1);
		save(BubbleGroup.TOOL, "Maven", 2);
		save(BubbleGroup.LANGUAGE, "SQL", 3);
		flushAndClear();

		assertEquals(List.of("Java", "SQL", "Git", "Maven"), sortedLabels());
	}

	@Test
	void sortsByPosition() {
		save(BubbleGroup.TOOL, "beta", 2);
		save(BubbleGroup.TOOL, "alpha", 1);
		save(BubbleGroup.TOOL, "gamma", 0);
		flushAndClear();

		assertEquals(List.of("gamma", "alpha", "beta"), sortedLabels());
	}

	@Test
	void breaksTiesById() {
		save(BubbleGroup.TOOL, "zeta", 1);
		save(BubbleGroup.TOOL, "mid", 1);
		save(BubbleGroup.TOOL, "alpha", 1);
		flushAndClear();

		assertEquals(List.of("zeta", "mid", "alpha"), sortedLabels());
	}

	private HomeBubble save(BubbleGroup group, String label, int position) {
		return repository.save(new HomeBubble(group, label, position));
	}

	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}

	private List<String> sortedLabels() {
		return repository.findAllByOrderByGroupAscPositionAscIdAsc().stream().map(HomeBubble::label).toList();
	}

}
