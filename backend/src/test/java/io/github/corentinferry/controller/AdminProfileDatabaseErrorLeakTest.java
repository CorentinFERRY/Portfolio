package io.github.corentinferry.controller;

import io.github.corentinferry.config.ProductionContext;
import io.github.corentinferry.home.Availability;
import io.github.corentinferry.home.HomeContentWriteService;
import io.github.corentinferry.home.ProfileStatus;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import testsupport.AdminHttp;
import testsupport.HomeTables;
import testsupport.ProductionAdminToken;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R53 and R54 of slice 11d for a failure of the database during PUT
 * /api/admin/home/profile, with the production configuration and over real
 * HTTP, in an in-memory database of its own, never the local file.
 *
 * <p>The failure is real: the location column of this database is shortened
 * to 8 characters, and the body sends the witness, 16 characters long and
 * valid for the content rules, as the location. H2 refuses it at the commit
 * and quotes it in its message.
 *
 * <p>R53: one neutral text holds the status, the Content-Type, the masked
 * body, whether the chain of the failure, read by a direct call of the
 * service, quotes the witness (there is something to leak), whether the
 * answer or the whole captured output holds it, and the stored profile.
 *
 * <p>R54: the failure writes exactly one record at WARN or ERROR, the fixed
 * line of HomeContentWriteAdvice, which also proves that the capture reads a
 * record and its level.
 */
@ExtendWith(OutputCaptureExtension.class)
class AdminProfileDatabaseErrorLeakTest {

	static final String MARKER = "Rq11dAdmin";
	static final String FRAGMENT = "D3kV9";
	static final String WITNESS = MARKER + FRAGMENT + "q";

	private static final String DATABASE = "admin-profile-database-error-leak";
	private static final String PATH = "/api/admin/home/profile";
	private static final String SHORTEN_LOCATION = "ALTER TABLE home_profile ALTER COLUMN location SET DATA TYPE VARCHAR(8)";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_LATER', 'From September', 'Nantes', 'Backend developer', 'First line', 'someone@example.com', 'https://www.linkedin.com/in/someone', 'https://github.com/someone', '/cv.pdf', 'Two weeks at school, two weeks at work')";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final String STORED = "[[1, Someone Example, SEEKING_JOB, AVAILABLE_LATER, From September, Nantes, Backend developer, First line, someone@example.com, https://www.linkedin.com/in/someone, https://github.com/someone, /cv.pdf, Two weeks at school, two weeks at work]]";
	private static final String WITNESS_LOCATION = "{\"fullName\":\"Other Person\",\"status\":\"EMPLOYED\",\"availability\":\"UNAVAILABLE\",\"availabilityNote\":\"Not before March\",\"location\":\"" + WITNESS + "\",\"title\":\"Java engineer\",\"presentation\":\"Third line\",\"email\":\"other@example.org\",\"linkedin\":\"https://www.linkedin.com/in/other-person\",\"githubUrl\":\"https://github.com/other-person\",\"cvLink\":\"/resume.pdf\",\"workRhythm\":\"Full time\"}";

	/** The level is the second field of a log record: "2026-12-19T09:18:49.274+01:00 ERROR 3147 --- [...". */
	private static final Pattern WARN_OR_ERROR = Pattern.compile("^\\S+\\s+(WARN|ERROR)\\s");
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithAShortLocation() {
		context = ProductionContext.start(DATABASE);
		context.getBean(JdbcTemplate.class).execute(SHORTEN_LOCATION);
	}

	@AfterAll
	static void close() {
		if (context != null) {
			context.close();
		}
	}

	@BeforeEach
	void insertTheProfile() {
		HomeTables.clear(jdbcTemplate());
		jdbcTemplate().update(INSERT_PROFILE);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate());
	}

	/** Precondition: the ALTER above changes this database only, never the local file. */
	@Test
	void usesItsOwnInMemoryDatabase() throws SQLException {
		try (Connection connection = context.getBean(DataSource.class).getConnection()) {
			assertEquals("jdbc:h2:mem:" + DATABASE, connection.getMetaData().getURL());
		}
	}

	@Test
	void databaseErrorLeaksNothing(CapturedOutput output) throws Exception {
		boolean chainHoldsWitness = serviceFailureHoldsWitness();
		HttpResponse<String> response = put();

		assertEquals("500 | application/json | {\"error\":\"internal_error\"}"
				+ " | witness in the chain: true, in the answer: false, in the output: false | profile: " + STORED,
				response.statusCode() + " | " + response.headers().firstValue("Content-Type").orElse("none")
						+ " | " + masked(response.body())
						+ " | witness in the chain: " + chainHoldsWitness
						+ ", in the answer: " + SECRETS.matcher(response.body()).find()
						+ ", in the output: " + output.getAll().lines().anyMatch(line -> SECRETS.matcher(line).find())
						+ " | profile: " + masked(storedProfile()));
	}

	/** Exactly one record, at ERROR, with the fixed text: its number, level and text in one list, masked. */
	@Test
	void databaseErrorWritesOneErrorLine(CapturedOutput output) throws Exception {
		int before = output.getAll().length();
		HttpResponse<String> response = put();

		assertEquals("500 | records at WARN or ERROR: "
				+ List.of("ERROR | Home content write failed: JdbcSQLDataException, SQLState 22001"),
				response.statusCode() + " | records at WARN or ERROR: " + recordsSince(before, output));
	}

	/** The service called directly with the body of the PUT: does its failure quote the witness? */
	private static boolean serviceFailureHoldsWitness() {
		try {
			context.getBean(HomeContentWriteService.class).updateProfile("Other Person", ProfileStatus.EMPLOYED,
					Availability.UNAVAILABLE, "Not before March", WITNESS, "Java engineer", "Third line",
					"other@example.org", "https://www.linkedin.com/in/other-person",
					"https://github.com/other-person", "/resume.pdf", "Full time");
			return false;
		}
		catch (RuntimeException failure) {
			for (Throwable current = failure; current != null; current = current.getCause()) {
				if (SECRETS.matcher(String.valueOf(current.getMessage())).find()) {
					return true;
				}
			}
			return false;
		}
	}

	/**
	 * Every record at WARN or ERROR written since the given length, from any
	 * logger: its level, then its message, masked. Stack lines start with no
	 * timestamp, so the record that carries them is counted once.
	 */
	private static List<String> recordsSince(int before, CapturedOutput output) {
		return output.getAll().substring(before).lines()
				.filter(line -> WARN_OR_ERROR.matcher(line).find())
				.map(line -> line.split("\\s+", 3)[1] + " | " + masked(line.substring(line.indexOf(" : ") + 3)))
				.toList();
	}

	private static HttpResponse<String> put() throws IOException, InterruptedException {
		int port = ((WebServerApplicationContext) context).getWebServer().getPort();
		return AdminHttp.putJson(port, PATH, WITNESS_LOCATION, ProductionAdminToken.create(),
				AdminHttp.csrfToken(port));
	}

	private static String storedProfile() {
		return String.valueOf(jdbcTemplate().queryForList(SELECT_PROFILE).stream()
				.map(row -> row.values().stream().map(String::valueOf).toList())
				.toList());
	}

	private static JdbcTemplate jdbcTemplate() {
		return context.getBean(JdbcTemplate.class);
	}

	private static String masked(String text) {
		return SECRETS.matcher(String.valueOf(text)).replaceAll("<witness>");
	}

}
