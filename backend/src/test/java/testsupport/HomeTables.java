package testsupport;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Empties the four tables of the home content. The test database is shared by
 * the contexts of the JVM, so each test class calls it before and after each
 * test: no row outlives the test that wrote it.
 */
public final class HomeTables {

	private HomeTables() {
	}

	public static void clear(JdbcTemplate jdbcTemplate) {
		jdbcTemplate.update("DELETE FROM home_profile");
		jdbcTemplate.update("DELETE FROM home_bubble");
		jdbcTemplate.update("DELETE FROM home_step");
		jdbcTemplate.update("DELETE FROM home_hobby");
	}

}
