package io.github.corentinferry.home;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static io.github.corentinferry.home.SeedJson.replacing;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R117: the output of a real startup tells what was done with the initial
 * content, never what it holds, whether it is saved or refused. Spring Boot
 * logs the exception that stops a startup with its whole stack trace, and H2
 * quotes the refused value.
 *
 * <p>The witness is fixed; it is searched whole, by marker and by a fragment,
 * ignoring case. Failure messages mask it.
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeSeederOutputTest {

	private static final String MARKER = "rq11bseed";
	private static final String FRAGMENT = "V8nQ4";
	private static final String WITNESS = MARKER + "-" + FRAGMENT + "z";
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	@TempDir
	private Path directory;

	@Test
	void logsTheNumberOfSavedRows(CapturedOutput output) {
		String outcome = new SeedStartup("home-seeder-output-counts").start(SeedStartup.FILLING, SeedStartup.FAKE_FILE);

		assertTrue(output.getAll().contains(
				"Initial home content inserted: profile 1, bubbles 9, steps 2, main hobbies 2"), outcome);
	}

	@Test
	void logsThatTheContentIsAlreadyPresent(CapturedOutput output) {
		SeedStartup database = new SeedStartup("home-seeder-output-present");
		database.prepare("INSERT INTO home_profile (id, status, availability, location, title, presentation, email,"
				+ " full_name) VALUES (1, 'EMPLOYED', 'UNAVAILABLE', 'Kept', 'Kept', 'Kept', 'kept@example.com', 'Kept')");

		String outcome = database.start(SeedStartup.FILLING, SeedStartup.FAKE_FILE);

		assertTrue(output.getAll().contains("Initial home content already present, nothing inserted"), outcome);
	}

	@Test
	void savedValuesAreNotLogged(CapturedOutput output) throws IOException {
		SeedStartup database = new SeedStartup("home-seeder-output-saved");

		String outcome = startWith(database, json -> replacing("Fake location", WITNESS)
				.andThen(replacing("fake@example.com", WITNESS + "@example.com"))
				.andThen(replacing("Fake tool A", WITNESS))
				.andThen(replacing("Fake step A", WITNESS))
				.andThen(replacing("Fake hobby description B", WITNESS))
				.apply(json));

		assertEquals("started, rows [1, 9, 2, 2]", outcome);
		assertNoWitness(output);
	}

	@Test
	void valueRefusedByTheDatabaseIsNotLogged(CapturedOutput output) throws IOException {
		SeedStartup database = new SeedStartup("home-seeder-output-refused");
		database.prepare("ALTER TABLE home_hobby ALTER COLUMN description VARCHAR(5) NOT NULL");

		String outcome = startWith(database, replacing("Fake hobby description B", WITNESS));

		assertEquals("initial home content: not saved, SQLState 22001, rows [0, 0, 0, 0]", outcome);
		assertNoWitness(output);
	}

	@Test
	void valueRefusedByTheParserIsNotLogged(CapturedOutput output) throws IOException {
		SeedStartup database = new SeedStartup("home-seeder-output-unreadable");

		String outcome = startWith(database, replacing("\"Fake place A\"", WITNESS));

		assertEquals("initial home content: unreadable JSON at line 25, column 16, rows [0, 0, 0, 0]", outcome);
		assertNoWitness(output);
	}

	private String startWith(SeedStartup database, UnaryOperator<String> edit) throws IOException {
		Path file = Files.write(directory.resolve("content.json"), SeedJson.edited(edit).getContentAsByteArray());
		String outcome = database.start(SeedStartup.FILLING, "--portfolio.home.seed.location=" + file.toUri());
		return masked(outcome) + ", " + database.rows();
	}

	private static void assertNoWitness(CapturedOutput output) {
		List<String> leaking = output.getAll().lines().filter(line -> SECRETS.matcher(line).find())
				.map(HomeSeederOutputTest::masked).toList();
		assertTrue(leaking.isEmpty(), () -> "the output holds a part of the witness: " + leaking);
	}

	private static String masked(String text) {
		return SECRETS.matcher(String.valueOf(text)).replaceAll("<witness>");
	}

}
