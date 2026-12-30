package io.github.corentinferry.controller;

import io.github.corentinferry.config.ProductionContext;
import io.github.corentinferry.home.HomeContentWriteService;
import io.github.corentinferry.home.StepType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R27 of slice 11d2, the proof of the limit R82 of slice 11b: a step that the
 * database itself refuses never shows its title, although H2 quotes it.
 * Production configuration, real HTTP, and an in-memory database of its own.
 *
 * <p>The refusal is real: the title column, shortened to 8 characters for the
 * time of a test, refuses the witness, 15 characters long and valid for the
 * content rules. The creation is refused by its INSERT, the update by its
 * UPDATE, which leaves at the commit only.
 *
 * <p>Each case is one assertion over one masked text. "Witness in the chain"
 * comes from a direct call of the service with the same values: it proves that
 * there is something to leak. That call is made before the measured output,
 * which holds the HTTP request only.
 */
@ExtendWith(OutputCaptureExtension.class)
class AdminStepDatabaseErrorLeakTest {

	private static final String MARKER = "Rq11d2Step";
	private static final String FRAGMENT = "M6rK3";
	private static final String WITNESS = MARKER + FRAGMENT;

	private static final String DATABASE = "admin-step-database-error-leak";
	private static final String STEPS = "/api/admin/home/steps";
	private static final long MANAGER_ID = 9_000_000_202L;
	private static final String TITLE_WITNESS =
			"{\"type\":\"EDUCATION\",\"title\":\"" + WITNESS + "\",\"startYear\":2020}";
	private static final String SHORTEN_TITLE = "ALTER TABLE home_step ALTER COLUMN title SET DATA TYPE VARCHAR(8)";
	/** The size of schema.sql. */
	private static final String RESTORE_TITLE = "ALTER TABLE home_step ALTER COLUMN title SET DATA TYPE VARCHAR(240)";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'TOOL', 'Git', 'git', 0)";
	/** Titles of 8 characters at most, so that the column can be shortened. */
	private static final String INSERT_STEPS = "INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (9000000202, 'EXPERIENCE', 'Manager', 2017, 1), (9000000203, 'EDUCATION', 'School', 2012, 0)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (331, 'Reading', 'Mostly novels', 0)";
	private static final String INTERNAL_ERROR = "500 | application/json | {\"error\":\"internal_error\"}";
	private static final String UNCHANGED = " | profile: [[1, Someone Example]] | bubbles: [[131, Git]] | steps: [[9000000202, EXPERIENCE, Manager, null, null, 2017, 1], [9000000203, EDUCATION, School, null, null, 2012, 0]] | hobbies: [[331, Reading]]";

	/** The level is the second field of a log record: "2026-12-19T09:18:49.274+01:00 ERROR 3147 --- [...". */
	private static final Pattern WARN_OR_ERROR = Pattern.compile("^\\S+\\s+(WARN|ERROR)\\s");
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithProductionConfiguration() {
		context = ProductionContext.start(DATABASE);
	}

	@AfterAll
	static void close() {
		if (context != null) {
			context.close();
		}
	}

	@BeforeEach
	void insertRowsThenShortenTheColumn() {
		HomeTables.clear(jdbcTemplate());
		jdbcTemplate().update(INSERT_PROFILE);
		jdbcTemplate().update(INSERT_BUBBLE);
		jdbcTemplate().update(INSERT_STEPS);
		jdbcTemplate().update(INSERT_HOBBY);
		jdbcTemplate().execute(SHORTEN_TITLE);
	}

	/** After every test, a failed one included. */
	@AfterEach
	void restoreTheColumnThenEmptyTables() {
		jdbcTemplate().execute(RESTORE_TITLE);
		HomeTables.clear(jdbcTemplate());
	}

	/** Precondition: the ALTER above changes this database only, never the local file. */
	@Test
	void usesItsOwnInMemoryDatabase() throws SQLException {
		try (Connection connection = context.getBean(DataSource.class).getConnection()) {
			assertEquals("jdbc:h2:mem:" + DATABASE, connection.getMetaData().getURL());
		}
	}

	// R27
	@ParameterizedTest(name = "[{index}] {0}")
	@EnumSource
	void databaseErrorLeaksNothing(Write write, CapturedOutput output) throws Exception {
		boolean chainHoldsWitness = serviceFailureHoldsWitness(write);
		int before = output.getAll().length();
		HttpResponse<String> response = send(write);

		assertEquals(INTERNAL_ERROR + " | witness in the chain: true, in the answer: false, in the output: false"
				+ UNCHANGED,
				answer(response) + " | witness in the chain: " + chainHoldsWitness + ", in the answer: "
						+ holdsWitness(response.body()) + ", in the output: "
						+ holdsWitness(output.getAll().substring(before)) + state());
	}

	// R27: exactly one record, at ERROR, with the fixed text.
	@ParameterizedTest(name = "[{index}] {0}")
	@EnumSource
	void databaseErrorWritesOneErrorLine(Write write, CapturedOutput output) throws Exception {
		boolean chainHoldsWitness = serviceFailureHoldsWitness(write);
		int before = output.getAll().length();
		HttpResponse<String> response = send(write);

		assertEquals("500 | witness in the chain: true | records at WARN or ERROR: "
				+ List.of("ERROR | Home content write failed: JdbcSQLDataException, SQLState 22001"),
				response.statusCode() + " | witness in the chain: " + chainHoldsWitness
						+ " | records at WARN or ERROR: " + recordsSince(before, output));
	}

	enum Write {
		POST, PUT
	}

	/** The service called directly with the values of the request: does its failure quote the witness? */
	private static boolean serviceFailureHoldsWitness(Write write) {
		HomeContentWriteService service = context.getBean(HomeContentWriteService.class);
		try {
			switch (write) {
				case POST -> service.createStep(StepType.EDUCATION, WITNESS, null, null, 2020, null, null, null);
				case PUT -> service.updateStep(MANAGER_ID, StepType.EDUCATION, WITNESS, null, null, 2020, null, null,
						null);
			}
			return false;
		}
		catch (RuntimeException failure) {
			for (Throwable current = failure; current != null; current = current.getCause()) {
				if (holdsWitness(String.valueOf(current.getMessage()))) {
					return true;
				}
			}
			return false;
		}
	}

	private static HttpResponse<String> send(Write write) throws IOException, InterruptedException {
		int port = ((WebServerApplicationContext) context).getWebServer().getPort();
		String authToken = ProductionAdminToken.create();
		String csrfToken = AdminHttp.csrfToken(port);
		return switch (write) {
			case POST -> AdminHttp.postJson(port, STEPS, TITLE_WITNESS, authToken, csrfToken);
			case PUT -> AdminHttp.putJson(port, STEPS + "/" + MANAGER_ID, TITLE_WITNESS, authToken, csrfToken);
		};
	}

	private static String answer(HttpResponse<String> response) {
		return response.statusCode() + " | " + response.headers().firstValue("Content-Type").orElse("none") + " | "
				+ masked(response.body());
	}

	/** Every record at WARN or ERROR written since the given length, from any logger: its level, then its message, masked. */
	private static List<String> recordsSince(int before, CapturedOutput output) {
		return output.getAll().substring(before).lines()
				.filter(line -> WARN_OR_ERROR.matcher(line).find())
				.map(line -> line.split("\\s+", 3)[1] + " | " + masked(line.substring(line.indexOf(" : ") + 3)))
				.toList();
	}

	/** The rows of the four tables, masked. */
	private static String state() {
		return masked(" | profile: " + rows("SELECT id, full_name FROM home_profile") + " | bubbles: "
				+ rows("SELECT id, label FROM home_bubble") + " | steps: "
				+ rows("SELECT id, step_type, title, place, detail, start_year, position FROM home_step ORDER BY id")
				+ " | hobbies: " + rows("SELECT id, title FROM home_hobby"));
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private static List<List<Object>> rows(String sql) {
		return jdbcTemplate().queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values()))
				.toList();
	}

	private static boolean holdsWitness(String text) {
		return SECRETS.matcher(text).find();
	}

	private static String masked(String text) {
		return SECRETS.matcher(text).replaceAll("<witness>");
	}

	private static JdbcTemplate jdbcTemplate() {
		return context.getBean(JdbcTemplate.class);
	}

}
