package io.github.corentinferry.home;

import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R111: a startup on an empty database saves the whole content of the file,
 * each value in its column and each list in its order. The columns are read
 * by SQL, not through the entities that wrote them.
 */
class HomeSeederFillingTest {

	private static final SeedStartup DATABASE = new SeedStartup("home-seeder-filling");

	private static String outcome;

	@BeforeAll
	static void startOnAnEmptyDatabase() {
		outcome = DATABASE.start(SeedStartup.FILLING, SeedStartup.FAKE_FILE);
	}

	@Test
	void savesTheProfile() {
		List<String> rows = DATABASE.query("SELECT id, status, availability, availability_note, location, title,"
				+ " presentation, email, linkedin_url, cv_link, work_rhythm FROM home_profile");

		assertEquals(List.of("1 | EMPLOYED | AVAILABLE_LATER | Fake availability note | Fake location | Fake title é"
				+ " | Fake first line\nFake second line | fake@example.com | https://www.linkedin.com/in/fake"
				+ " | /fake-cv.pdf | Fake work rhythm"), rows, outcome);
	}

	@Test
	void savesTheBubbles() {
		List<String> rows = DATABASE.query("SELECT bubble_group, position, label FROM home_bubble"
				+ " ORDER BY bubble_group, position, id");

		assertEquals(List.of(
				"FRAMEWORK | 0 | Fake framework",
				"LANGUAGE | 0 | Fake language B",
				"LANGUAGE | 1 | Fake language A",
				"OTHER_HOBBY | 0 | Fake other hobby",
				"QUALITY | 0 | Fake quality A",
				"QUALITY | 1 | Fake quality B",
				"TOOL | 0 | Fake tool A",
				"TOOL | 1 | Fake tool B",
				"TOOL | 2 | Fake tool C"), rows, outcome);
	}

	@Test
	void savesTheSteps() {
		List<String> rows = DATABASE.query("SELECT position, step_type, title, place, detail, start_year, start_month,"
				+ " end_year, end_month FROM home_step ORDER BY position, id");

		assertEquals(List.of(
				"0 | EDUCATION | Fake step A | Fake place A | Fake detail A | 2001 | 2 | 2003 | 4",
				"1 | EXPERIENCE | Fake step B | null | null | 2005 | null | null | null"), rows, outcome);
	}

	@Test
	void savesTheMainHobbies() {
		List<String> rows = DATABASE.query("SELECT position, title, description FROM home_hobby ORDER BY position, id");

		assertEquals(List.of(
				"0 | Fake hobby B | Fake hobby description B",
				"1 | Fake hobby A | Fake hobby description A"), rows, outcome);
	}

}
