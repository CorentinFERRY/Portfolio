package testsupport;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Empties the four tables of the home content. The test database is shared by
 * the contexts of the JVM, so each test class calls it before and after each
 * test: no row outlives the test that wrote it.
 */
public final class HomeTables {

	private static final List<String> TABLES = List.of("home_profile", "home_bubble", "home_step", "home_hobby");

	private HomeTables() {
	}

	public static void clear(JdbcTemplate jdbcTemplate) {
		for (String table : TABLES) {
			jdbcTemplate.update("DELETE FROM " + table);
		}
	}

}
