package io.github.corentinferry.home;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.env.OriginTrackedMapPropertySource;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R112 to R116: when the initial content is saved, and what is left when it
 * is not. Each result holds both the end of the startup and the number of
 * rows, so that neither is taken for granted.
 */
class HomeSeederTest {

	private static final String PROFILE = "INSERT INTO home_profile"
			+ " (id, status, availability, location, title, presentation, email, full_name) VALUES"
			+ " (1, 'EMPLOYED', 'UNAVAILABLE', 'Kept location', 'Kept title', 'Kept text', 'kept@example.com', 'Kept')";

	@Test
	void keepsTheContentOfALaterStartup() {
		SeedStartup database = new SeedStartup("home-seeder-second-start");
		database.start(SeedStartup.FILLING, SeedStartup.FAKE_FILE);
		database.prepare("UPDATE home_profile SET title = 'Changed title'", "DELETE FROM home_hobby");

		String second = database.start(SeedStartup.FILLING, SeedStartup.FAKE_FILE);

		assertEquals("started, rows [1, 9, 2, 0], [Changed title]",
				second + ", " + database.rows() + ", " + database.query("SELECT title FROM home_profile"));
	}

	/** Lists emptied from the dashboard stay empty: the profile alone tells a filled database. */
	@Test
	void fillsNothingNextToAProfile() {
		SeedStartup database = new SeedStartup("home-seeder-profile-only");
		database.prepare(PROFILE);

		String outcome = database.start(SeedStartup.FILLING, SeedStartup.FAKE_FILE);

		assertEquals("started, rows [1, 0, 0, 0]", outcome + ", " + database.rows());
	}

	@Test
	void doesNotReadTheFileNextToAProfile() {
		SeedStartup database = new SeedStartup("home-seeder-file-not-read");
		database.prepare(PROFILE);

		String outcome = database.start(SeedStartup.FILLING, SeedStartup.MISSING_FILE);

		assertEquals("started, rows [1, 0, 0, 0]", outcome + ", " + database.rows());
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = ';', quoteCharacter = '"', value = {
			"bubble; INSERT INTO home_bubble (bubble_group, label, label_key, position) VALUES ('TOOL', 'Kept', 'kept', 0); rows [0, 1, 0, 0]",
			"step; INSERT INTO home_step (step_type, title, start_year, position) VALUES ('EDUCATION', 'Kept', 2001, 0); rows [0, 0, 1, 0]",
			"hobby; INSERT INTO home_hobby (title, description, position) VALUES ('Kept', 'Kept', 0); rows [0, 0, 0, 1]" })
	void refusesRowsWithoutAProfile(String kind, String row, String rows) {
		SeedStartup database = new SeedStartup("home-seeder-partial-" + kind);
		database.prepare(row);

		String outcome = database.start(SeedStartup.FILLING, SeedStartup.FAKE_FILE);

		assertEquals("initial home content: rows present without a profile, " + rows, outcome + ", " + database.rows());
	}

	/** The hobbies are saved last, so everything else is already written when their column refuses the text. */
	@Test
	void leavesNothingWhenTheDatabaseRefusesARow() {
		SeedStartup database = new SeedStartup("home-seeder-refused-row");
		database.prepare("ALTER TABLE home_hobby ALTER COLUMN description VARCHAR(5) NOT NULL");

		String outcome = database.start(SeedStartup.FILLING, SeedStartup.FAKE_FILE);

		assertEquals("initial home content: not saved, SQLState 22001, rows [0, 0, 0, 0]",
				outcome + ", " + database.rows());
	}

	@Test
	void refusesToStartWithoutTheFile() {
		SeedStartup database = new SeedStartup("home-seeder-missing-file");

		String outcome = database.start(SeedStartup.FILLING, SeedStartup.MISSING_FILE);

		assertEquals("initial home content: cannot be read, rows [0, 0, 0, 0]", outcome + ", " + database.rows());
	}

	@Test
	void refusesToStartOnABrokenRule(@TempDir Path directory) throws IOException {
		SeedStartup database = new SeedStartup("home-seeder-broken-rule");
		Path file = Files.write(directory.resolve("content.json"),
				SeedJson.edited(SeedJson.replacing("fake@example.com", "fake")).getContentAsByteArray());

		String outcome = database.start(SeedStartup.FILLING, "--portfolio.home.seed.location=" + file.toUri());

		assertEquals("initial home content: profile: profile.email: email, rows [0, 0, 0, 0]",
				outcome + ", " + database.rows());
	}

	@Test
	void fillsNothingWhenDisabled() {
		SeedStartup database = new SeedStartup("home-seeder-disabled");

		String outcome = database.start("--" + SeedStartup.ENABLED + "=false", SeedStartup.FAKE_FILE);

		assertEquals("started, rows [0, 0, 0, 0]", outcome + ", " + database.rows());
	}

	/** The other tests start the application with this profile and expect empty tables. */
	@Test
	void fillsNothingUnderTheTestProfile() {
		SeedStartup database = new SeedStartup("home-seeder-test-profile");

		String outcome = database.start(SeedStartup.FAKE_FILE);

		assertEquals("started, rows [0, 0, 0, 0]", outcome + ", " + database.rows());
	}

	/** Without the setting nothing is filled: only an explicit choice writes to the database. */
	@Test
	void fillsNothingWithoutTheSetting() {
		SeedStartup database = new SeedStartup("home-seeder-no-setting");
		Map<String, Boolean> present = new LinkedHashMap<>();

		String outcome = database.start(context -> {
			removeTheSetting(context);
			present.put("setting", context.getEnvironment().containsProperty(SeedStartup.ENABLED));
		}, SeedStartup.FAKE_FILE);

		assertEquals("{setting=false}, started, rows [0, 0, 0, 0]", present + ", " + outcome + ", " + database.rows());
	}

	/** Takes the setting out of the files that were loaded, application.yml included. */
	private static void removeTheSetting(ConfigurableApplicationContext context) {
		MutablePropertySources sources = context.getEnvironment().getPropertySources();
		for (PropertySource<?> source : List.copyOf(sources.stream().toList())) {
			if (source instanceof MapPropertySource file && file.containsProperty(SeedStartup.ENABLED)) {
				Map<String, Object> kept = new LinkedHashMap<>(file.getSource());
				kept.remove(SeedStartup.ENABLED);
				sources.replace(file.getName(), new OriginTrackedMapPropertySource(file.getName(), kept));
			}
		}
	}

}
