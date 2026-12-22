package io.github.corentinferry.controller;

import io.github.corentinferry.config.ProductionContext;
import io.github.corentinferry.home.BubbleGroup;
import io.github.corentinferry.home.HomeContentWriteService;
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
import testsupport.HiddenBubbles;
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
 * R88 of slice 11d: a creation that the database itself refuses never shows
 * the label, although H2 quotes it. Production configuration, real HTTP, and
 * an in-memory database of its own.
 *
 * <p>Both refusals are real. A label column shortened to 8 characters refuses
 * the witness, 16 characters long and valid for the content rules. And the
 * unique constraint refuses a bubble that HiddenBubbles hides from the Java
 * check; H2 then quotes the label key, in lower case, so the witness is
 * searched ignoring case.
 *
 * <p>Each case is one assertion over one masked text. "Witness in the chain"
 * comes from a direct call of the service with the same values: it proves that
 * there is something to leak. That call is made before the measured output,
 * which holds the HTTP request only.
 */
@ExtendWith(OutputCaptureExtension.class)
class AdminBubbleDatabaseErrorLeakTest {

	private static final String MARKER = "Rq11dBubble";
	private static final String FRAGMENT = "N8sK4";
	private static final String WITNESS = MARKER + FRAGMENT;

	private static final String DATABASE = "admin-bubble-database-error-leak";
	private static final String BUBBLES = "/api/admin/home/bubbles";
	private static final String TOOL_WITNESS = "{\"group\":\"TOOL\",\"label\":\"" + WITNESS + "\"}";
	private static final String SHORTEN_LABEL = "ALTER TABLE home_bubble ALTER COLUMN label SET DATA TYPE VARCHAR(8)";
	/** The size of schema.sql. */
	private static final String RESTORE_LABEL = "ALTER TABLE home_bubble ALTER COLUMN label SET DATA TYPE VARCHAR(80)";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLES = "INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (9000000102, 'TOOL', 'Maven', 'maven', 1), (9000000103, 'TOOL', 'Git', 'git', 0)";
	private static final String INSERT_WITNESS = "INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (9000000104, 'TOOL', ?, LOWER(?), 2)";
	private static final String INSERT_STEP = "INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (231, 'EDUCATION', 'Developer course', 2022, 0)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (331, 'Reading', 'Mostly novels', 0)";
	private static final String INTERNAL_ERROR = "500 | application/json | {\"error\":\"internal_error\"}";
	private static final String DUPLICATE = "409 | application/json | {\"error\":\"duplicate_bubble\"}";
	private static final String NOTHING_LEAKED = ", in the answer: false, in the output: false";
	private static final String STORED = "[TOOL, 0, Git, git], [TOOL, 1, Maven, maven]";

	/** The level is the second field of a log record: "2026-12-19T09:18:49.274+01:00 ERROR 3147 --- [...". */
	private static final Pattern WARN_OR_ERROR = Pattern.compile("^\\S+\\s+(WARN|ERROR)\\s");
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithTheSpy() {
		context = ProductionContext.start(DATABASE, HiddenBubbles.class);
	}

	@AfterAll
	static void close() {
		if (context != null) {
			context.close();
		}
	}

	@BeforeEach
	void insertRows() {
		HomeTables.clear(jdbcTemplate());
		jdbcTemplate().update(INSERT_PROFILE);
		jdbcTemplate().update(INSERT_BUBBLES);
		jdbcTemplate().update(INSERT_STEP);
		jdbcTemplate().update(INSERT_HOBBY);
		spy().reset();
	}

	/** After every test, a failed one included: the unique constraint needs the full column, whatever the order. */
	@AfterEach
	void restoreTheColumnThenEmptyTables() {
		jdbcTemplate().execute(RESTORE_LABEL);
		HomeTables.clear(jdbcTemplate());
	}

	/** Precondition: the ALTER above changes this database only, never the local file. */
	@Test
	void usesItsOwnInMemoryDatabase() throws SQLException {
		try (Connection connection = context.getBean(DataSource.class).getConnection()) {
			assertEquals("jdbc:h2:mem:" + DATABASE, connection.getMetaData().getURL());
		}
	}

	// R88
	@Test
	void databaseErrorLeaksNothing(CapturedOutput output) throws Exception {
		jdbcTemplate().execute(SHORTEN_LABEL);
		boolean chainHoldsWitness = serviceFailureHoldsWitness();
		int before = output.getAll().length();
		HttpResponse<String> response = post();

		assertEquals(INTERNAL_ERROR + " | witness in the chain: true" + NOTHING_LEAKED + state(STORED),
				answer(response) + " | witness in the chain: " + chainHoldsWitness + leaks(response, before, output)
						+ state());
	}

	// R88: exactly one record, at ERROR, with the fixed text.
	@Test
	void databaseErrorWritesOneErrorLine(CapturedOutput output) throws Exception {
		jdbcTemplate().execute(SHORTEN_LABEL);
		boolean chainHoldsWitness = serviceFailureHoldsWitness();
		int before = output.getAll().length();
		HttpResponse<String> response = post();

		assertEquals("500 | witness in the chain: true | records at WARN or ERROR: "
				+ List.of("ERROR | Home content write failed: JdbcSQLDataException, SQLState 22001"),
				response.statusCode() + " | witness in the chain: " + chainHoldsWitness
						+ " | records at WARN or ERROR: " + recordsSince(before, output));
	}

	// R88: the constraint refuses, not the Java check, whose exception holds no value.
	@Test
	void uniqueNetLeaksNothing(CapturedOutput output) throws Exception {
		jdbcTemplate().update(INSERT_WITNESS, WITNESS, WITNESS);
		spy().hide(WITNESS);
		boolean chainHoldsWitness = serviceFailureHoldsWitness();
		int before = output.getAll().length();
		HttpResponse<String> response = post();

		assertEquals(DUPLICATE
				+ " | refused by: the database, ConstraintViolationException on uq_home_bubble_group_label_key, at the commit: false"
				+ " | witness in the chain: true" + NOTHING_LEAKED + state(STORED + ", [TOOL, 2, <witness>, <witness>]"),
				answer(response) + " | refused by: " + spy().refusedBy() + " | witness in the chain: " + chainHoldsWitness
						+ leaks(response, before, output) + state());
	}

	/** The service called directly with the values of the POST: does its failure quote the witness? */
	private static boolean serviceFailureHoldsWitness() {
		try {
			context.getBean(HomeContentWriteService.class).createBubble(BubbleGroup.TOOL, WITNESS);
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

	private static HttpResponse<String> post() throws IOException, InterruptedException {
		int port = ((WebServerApplicationContext) context).getWebServer().getPort();
		return AdminHttp.postJson(port, BUBBLES, TOOL_WITNESS, ProductionAdminToken.create(),
				AdminHttp.csrfToken(port));
	}

	private static String answer(HttpResponse<String> response) {
		return response.statusCode() + " | " + response.headers().firstValue("Content-Type").orElse("none") + " | "
				+ masked(response.body());
	}

	private static String leaks(HttpResponse<String> response, int before, CapturedOutput output) {
		return ", in the answer: " + holdsWitness(response.body()) + ", in the output: "
				+ holdsWitness(output.getAll().substring(before));
	}

	/** Every record at WARN or ERROR written since the given length, from any logger: its level, then its message, masked. */
	private static List<String> recordsSince(int before, CapturedOutput output) {
		return output.getAll().substring(before).lines()
				.filter(line -> WARN_OR_ERROR.matcher(line).find())
				.map(line -> line.split("\\s+", 3)[1] + " | " + masked(line.substring(line.indexOf(" : ") + 3)))
				.toList();
	}

	private static String state(String bubbles) {
		return " | profile: [[1, Someone Example]] | bubbles: [" + bubbles
				+ "] | steps: [[231, Developer course]] | hobbies: [[331, Reading]]";
	}

	/** The rows of the four tables, masked. */
	private static String state() {
		return masked(" | profile: " + rows("SELECT id, full_name FROM home_profile") + " | bubbles: "
				+ rows("SELECT bubble_group, position, label, label_key FROM home_bubble ORDER BY position, id")
				+ " | steps: " + rows("SELECT id, title FROM home_step") + " | hobbies: "
				+ rows("SELECT id, title FROM home_hobby"));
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

	private static HiddenBubbles spy() {
		return context.getBean(HiddenBubbles.class);
	}

	private static JdbcTemplate jdbcTemplate() {
		return context.getBean(JdbcTemplate.class);
	}

}
