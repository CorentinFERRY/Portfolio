package io.github.corentinferry.controller;

import io.github.corentinferry.config.ProductionContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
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
import java.util.stream.Stream;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R50 of slice 11d2: a write of the main hobbies, refused or accepted, never
 * writes what the client sent, and a refusal writes no line at WARN or ERROR.
 * Production configuration, real HTTP, and an in-memory database of its own.
 *
 * <p>One refusal for each method of the controller. A fixed witness in mixed
 * case is sent in the path or in the body. It is searched whole, by marker and
 * by fragment, ignoring case. An order holds numbers only, so its witness is
 * an id that no hobby has and that looks like no other number of the tests.
 *
 * <p>Each case is one assertion over one masked text, which also proves that
 * the case is not green for nothing: the exact answer and the rows of the four
 * tables show the refusal, and "witness in the request" shows that there was
 * something to leak. A step has the id of the updated hobby.
 */
@ExtendWith(OutputCaptureExtension.class)
class AdminHobbyLeakTest {

	private static final String MARKER = "Rq11d2Hobby";
	private static final String FRAGMENT = "C5wL9";
	private static final String WITNESS = MARKER + FRAGMENT;
	private static final String WITNESS_ID = "8264937150264";

	private static final String DATABASE = "admin-hobby-leak";
	private static final String HOBBIES = "/api/admin/home/hobbies";
	private static final String CHESS = HOBBIES + "/9000000402";
	private static final String ORDER = "/api/admin/home/order/hobbies";
	/** Valid, with the witness in both texts. */
	private static final String VALID_WITNESS =
			"{\"title\":\"" + WITNESS + "\",\"description\":\"" + WITNESS + "\"}";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'TOOL', 'Git', 'git', 0)";
	private static final String INSERT_STEP =
			"INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (9000000402, 'EXPERIENCE', 'Store manager', 2017, 4)";
	private static final String INSERT_HOBBIES = "INSERT INTO home_hobby (id, title, description, position) VALUES (9000000402, 'Chess', 'Club games', 1), (9000000403, 'Cooking', 'Weekend meals', 0)";
	private static final String COOKING = "[0, Cooking, Weekend meals]";
	private static final String STORED = COOKING + ", [1, Chess, Club games]";

	/** The level is the second field of a log record: "2026-12-19T09:18:49.274+01:00 ERROR 3147 --- [...". */
	private static final Pattern WARN_OR_ERROR = Pattern.compile("^\\S+\\s+(WARN|ERROR)\\s");
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT) + "|"
					+ Pattern.quote(WITNESS_ID),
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
	void insertRows() {
		HomeTables.clear(jdbcTemplate());
		jdbcTemplate().update(INSERT_PROFILE);
		jdbcTemplate().update(INSERT_BUBBLE);
		jdbcTemplate().update(INSERT_STEP);
		jdbcTemplate().update(INSERT_HOBBIES);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate());
	}

	/** Precondition: the rows of this class live in its own in-memory database, never in the local file. */
	@Test
	void usesItsOwnInMemoryDatabase() throws SQLException {
		try (Connection connection = context.getBean(DataSource.class).getConnection()) {
			assertEquals("jdbc:h2:mem:" + DATABASE, connection.getMetaData().getURL());
		}
	}

	/** Control: without it, a silent console or a new log format would make every absence below green for nothing. */
	@Test
	void warningsReachTheCapturedOutputAndTheirLevelIsRead(CapturedOutput output) {
		int before = output.getAll().length();
		LoggerFactory.getLogger(AdminHobbyLeakTest.class).warn("capture control line");

		assertEquals(List.of("WARN | capture control line"), recordsSince(before, output));
	}

	// R50
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("refusals")
	void refusalLeaksNothing(Refusal refusal, CapturedOutput output) throws Exception {
		int before = output.getAll().length();
		HttpResponse<String> response = send(refusal.method(), refusal.path(), refusal.body());

		assertEquals(refusal.answer() + " | witness in the request: true, in the answer: false, in the output: false"
				+ state(STORED),
				answer(response) + " | witness in the request: " + holdsWitness(refusal.path() + refusal.body())
						+ ", in the answer: " + holdsWitness(response.body()) + ", in the output: "
						+ holdsWitness(output.getAll().substring(before)) + state());
	}

	// R50: a refusal of the client is no event of the server, from any logger.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("refusals")
	void refusalWritesNoLine(Refusal refusal, CapturedOutput output) throws Exception {
		int before = output.getAll().length();
		HttpResponse<String> response = send(refusal.method(), refusal.path(), refusal.body());

		assertEquals(refusal.answer() + " | witness in the request: true | records at WARN or ERROR: []",
				answer(response) + " | witness in the request: " + holdsWitness(refusal.path() + refusal.body())
						+ " | records at WARN or ERROR: " + recordsSince(before, output));
	}

	// R50: the witness is read back from the table, exactly as it was sent.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("acceptedWrites")
	void acceptedWriteNeverLogsTheContent(AcceptedWrite write, CapturedOutput output) throws Exception {
		int before = output.getAll().length();
		HttpResponse<String> response = send(write.method(), write.path(), VALID_WITNESS);

		assertEquals(write.status() + " | hobbies with the witness: 1, in the output: false" + state(write.hobbies()),
				response.statusCode() + " | hobbies with the witness: " + hobbiesWithTheWitness()
						+ ", in the output: " + holdsWitness(output.getAll().substring(before)) + state());
	}

	static Stream<Refusal> refusals() {
		return Stream.of(
				new Refusal("content of a creation", "POST", HOBBIES,
						"{\"title\":\"Drawing\\n" + WITNESS + "\",\"description\":\"" + WITNESS + "\"}",
						"400 | application/json | {\"error\":\"invalid_content\",\"field\":\"hobby.title\",\"rule\":\"line_break\"}"),
				new Refusal("unknown id of an update", "PUT", HOBBIES + "/9000000999", VALID_WITNESS,
						"404 | application/json | {\"error\":\"hobby_not_found\"}"),
				new Refusal("invalid id of a deletion", "DELETE", HOBBIES + "/" + WITNESS, "",
						"400 | application/json | {\"error\":\"invalid_request\"}"),
				new Refusal("stale order", "PUT", ORDER, "{\"ids\":[9000000402,9000000403," + WITNESS_ID + "]}",
						"409 | application/json | {\"error\":\"stale_order\"}"));
	}

	static Stream<AcceptedWrite> acceptedWrites() {
		return Stream.of(
				new AcceptedWrite("creation", "POST", HOBBIES, 201, STORED + ", [2, <witness>, <witness>]"),
				new AcceptedWrite("update", "PUT", CHESS, 204, COOKING + ", [1, <witness>, <witness>]"));
	}

	/** Named by toString, so that no report shows the witness of its path or body. */
	record Refusal(String name, String method, String path, String body, String answer) {

		@Override
		public String toString() {
			return name;
		}
	}

	/** Named by toString, like Refusal. Its body is VALID_WITNESS. */
	record AcceptedWrite(String name, String method, String path, int status, String hobbies) {

		@Override
		public String toString() {
			return name;
		}
	}

	private static HttpResponse<String> send(String method, String path, String body)
			throws IOException, InterruptedException {
		String authToken = ProductionAdminToken.create();
		String csrfToken = AdminHttp.csrfToken(port());
		return switch (method) {
			case "POST" -> AdminHttp.postJson(port(), path, body, authToken, csrfToken);
			case "PUT" -> AdminHttp.putJson(port(), path, body, authToken, csrfToken);
			case "DELETE" -> AdminHttp.delete(port(), path, authToken, csrfToken);
			default -> throw new IllegalArgumentException(method);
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

	/** Both texts compared by the database, whole and with their case, which the masked rows do not show. */
	private static Integer hobbiesWithTheWitness() {
		return jdbcTemplate().queryForObject("SELECT COUNT(*) FROM home_hobby WHERE title = ? AND description = ?",
				Integer.class, WITNESS, WITNESS);
	}

	private static String state(String hobbies) {
		return " | profile: [[1, Someone Example]] | bubbles: [[131, Git]] | steps: [[9000000402, EXPERIENCE, Store manager, 2017, 4]] | hobbies: ["
				+ hobbies + "]";
	}

	/** The rows of the four tables, masked. The ids of the hobbies are left out: that of a creation is generated. */
	private static String state() {
		return masked(" | profile: " + rows("SELECT id, full_name FROM home_profile") + " | bubbles: "
				+ rows("SELECT id, label FROM home_bubble") + " | steps: "
				+ rows("SELECT id, step_type, title, start_year, position FROM home_step ORDER BY id")
				+ " | hobbies: " + rows("SELECT position, title, description FROM home_hobby ORDER BY position, id"));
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

	private static int port() {
		return ((WebServerApplicationContext) context).getWebServer().getPort();
	}

	private static JdbcTemplate jdbcTemplate() {
		return context.getBean(JdbcTemplate.class);
	}

}
