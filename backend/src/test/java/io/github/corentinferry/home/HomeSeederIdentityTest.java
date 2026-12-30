package io.github.corentinferry.home;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static io.github.corentinferry.home.SeedJson.removing;
import static io.github.corentinferry.home.SeedJson.replacing;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * R31 and R32: a file without a full name, with a name too long or with a
 * refused GitHub link stops the startup with an exact message and leaves
 * every table empty; the refused value is never written to the output. The
 * last test fills an empty database and reads both values back from their
 * columns (adjustment 4).
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeSeederIdentityTest {

	private static final String MARKER = "rq11didentity";
	private static final String FRAGMENT = "H5tN2";
	private static final String WITNESS = MARKER + "-" + FRAGMENT + "x";
	private static final int MAX_FULL_NAME = 80;
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	@TempDir
	private Path directory;

	// R31
	@Test
	void refusesToStartWithoutTheFullName() throws IOException {
		SeedStartup database = new SeedStartup("home-seeder-identity-no-name");

		String outcome = startWith(database, removing(" \"fullName\": \"Fake full name\","));

		assertEquals("initial home content: profile: profile.fullName: missing, rows [0, 0, 0, 0]", outcome);
	}

	// R32: the message proves the refusal, for the expected reason (lesson 9).
	@ParameterizedTest(name = "{0}")
	@MethodSource
	void refusesToStartOnAnIdentityRule(UnaryOperator<String> edit, String name, String expected,
			CapturedOutput output) throws IOException {
		SeedStartup database = new SeedStartup("home-seeder-identity-" + name);

		String outcome = startWith(database, edit);

		assertEquals(expected, outcome);
		List<String> leaking = output.getAll().lines().filter(line -> SECRETS.matcher(line).find())
				.map(HomeSeederIdentityTest::masked).toList();
		assertTrue(leaking.isEmpty(), () -> "the output holds a part of the witness: " + leaking);
	}

	static Stream<Arguments> refusesToStartOnAnIdentityRule() {
		String tooLong = WITNESS + "a".repeat(MAX_FULL_NAME + 1 - WITNESS.length());
		return Stream.of(
				arguments(named("full name of 81 code points", replacing("\"Fake full name\"", "\"" + tooLong + "\"")),
						"long-name", "initial home content: profile: profile.fullName: too_long, rows [0, 0, 0, 0]"),
				arguments(named("GitHub link on another host",
						replacing("\"https://github.com/fake-user\"", "\"https://" + WITNESS + ".example/x\"")),
						"other-host", "initial home content: profile: profile.githubUrl: github_host, rows [0, 0, 0, 0]"));
	}

	// Adjustment 4: from the file to the columns, without the entity in between.
	@Test
	void fillsTheNameAndTheGitHubLink() {
		SeedStartup database = new SeedStartup("home-seeder-identity-filling");

		String outcome = database.start(SeedStartup.FILLING, SeedStartup.FAKE_FILE);

		assertEquals("started, [Fake full name | https://github.com/fake-user]",
				outcome + ", " + database.query("SELECT full_name, github_url FROM home_profile"));
	}

	private String startWith(SeedStartup database, UnaryOperator<String> edit) throws IOException {
		Path file = Files.write(directory.resolve("content.json"), SeedJson.edited(edit).getContentAsByteArray());
		String outcome = database.start(SeedStartup.FILLING, "--portfolio.home.seed.location=" + file.toUri());
		return masked(outcome) + ", " + database.rows();
	}

	private static String masked(String text) {
		return SECRETS.matcher(String.valueOf(text)).replaceAll("<witness>");
	}

}
