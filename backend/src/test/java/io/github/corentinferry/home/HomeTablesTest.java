package io.github.corentinferry.home;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import testsupport.HomeTables;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * HomeTables empties each of the four tables. A table left out would let the
 * rows of one test reach another, which shows only in some orders of the
 * classes. Here, not in testsupport: DataJpaTest looks for the application in
 * the packages above the test.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ImportAutoConfiguration(JdbcTemplateAutoConfiguration.class)
class HomeTablesTest {

	private final JdbcTemplate jdbcTemplate;

	@Autowired
	HomeTablesTest(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	// The counts before are in the same assertion: tables empty from the start prove nothing.
	@Test
	void clearEmptiesTheFourTables() {
		jdbcTemplate.update("INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email)"
				+ " VALUES (1, 'Someone Example', 'EMPLOYED', 'UNAVAILABLE', 'Nantes', 'Developer', 'Text', 'someone@example.com')");
		jdbcTemplate.update("INSERT INTO home_bubble (bubble_group, label, label_key, position) VALUES ('TOOL', 'Git', 'git', 0)");
		jdbcTemplate.update("INSERT INTO home_step (step_type, title, start_year, position) VALUES ('EDUCATION', 'Degree', 2018, 0)");
		jdbcTemplate.update("INSERT INTO home_hobby (title, description, position) VALUES ('Reading', 'Mostly novels', 0)");
		List<Integer> before = rowCounts();

		HomeTables.clear(jdbcTemplate);

		assertEquals("before [1, 1, 1, 1], after [0, 0, 0, 0]", "before " + before + ", after " + rowCounts());
	}

	/** The number of rows of the profile, the bubbles, the steps and the main hobbies. */
	private List<Integer> rowCounts() {
		return List.of(
				jdbcTemplate.queryForObject("SELECT COUNT(*) FROM home_profile", Integer.class),
				jdbcTemplate.queryForObject("SELECT COUNT(*) FROM home_bubble", Integer.class),
				jdbcTemplate.queryForObject("SELECT COUNT(*) FROM home_step", Integer.class),
				jdbcTemplate.queryForObject("SELECT COUNT(*) FROM home_hobby", Integer.class));
	}

}
