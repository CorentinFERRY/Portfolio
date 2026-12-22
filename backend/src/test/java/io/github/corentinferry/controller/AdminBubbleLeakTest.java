package io.github.corentinferry.controller;

import io.github.corentinferry.config.ProductionContext;
import io.github.corentinferry.home.StrictJson;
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
import tools.jackson.core.JacksonException;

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
 * R87 of slice 11d: a write of the bubbles, refused or accepted, never writes
 * what the client sent. Production configuration, real HTTP, and an in-memory
 * database of its own.
 *
 * <p>A fixed witness in mixed case is sent in the path or in the body. It is
 * searched whole, by marker and by fragment, ignoring case; no searched text
 * is the word "bubble" alone, which the codes of the answers hold.
 *
 * <p>Each case is one assertion over one masked text, which also proves that
 * the case is not green for nothing: the exact answer and the rows of the four
 * tables show the refusal, "witness in the request" shows that there was
 * something to leak, and "strict reading" tells whether the body itself is
 * refused, with a message that quotes the witness, or is a valid one. That
 * direct reading comes before the measured output, which holds the HTTP
 * request only.
 */
@ExtendWith(OutputCaptureExtension.class)
class AdminBubbleLeakTest {

	private static final String MARKER = "Rq11dBubble";
	private static final String FRAGMENT = "N8sK4";
	private static final String WITNESS = MARKER + FRAGMENT;

	private static final String DATABASE = "admin-bubble-leak";
	private static final String BUBBLES = "/api/admin/home/bubbles";
	private static final String MAVEN = BUBBLES + "/9000000102";
	private static final String TOOL_WITNESS = "{\"group\":\"TOOL\",\"label\":\"" + WITNESS + "\"}";
	private static final String LABEL_WITNESS = "{\"label\":\"" + WITNESS + "\"}";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLES = "INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (9000000102, 'TOOL', 'Maven', 'maven', 1), (9000000103, 'TOOL', 'Git', 'git', 0)";
	private static final String INSERT_WITNESS = "INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (9000000104, 'TOOL', ?, LOWER(?), 2)";
	private static final String INSERT_STEP = "INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (231, 'EDUCATION', 'Developer course', 2022, 0)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (331, 'Reading', 'Mostly novels', 0)";
	private static final String INVALID_REQUEST = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String STORED = "[TOOL, 0, Git, git], [TOOL, 1, Maven, maven]";
	private static final String STORED_WITNESS = ", [TOOL, 2, <witness>, <witness>]";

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
	void insertRows() {
		HomeTables.clear(jdbcTemplate());
		jdbcTemplate().update(INSERT_PROFILE);
		jdbcTemplate().update(INSERT_BUBBLES);
		jdbcTemplate().update(INSERT_STEP);
		jdbcTemplate().update(INSERT_HOBBY);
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
		LoggerFactory.getLogger(AdminBubbleLeakTest.class).warn("capture control line");

		assertEquals(List.of("WARN | capture control line"), recordsSince(before, output));
	}

	// R87
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("refusals")
	void refusalLeaksNothing(Refusal refusal, CapturedOutput output) throws Exception {
		refusal.storeItsRows();
		String strictReading = strictReadingOf(refusal);
		int before = output.getAll().length();
		HttpResponse<String> response = send(refusal.method(), refusal.path(), refusal.body());

		assertEquals(refusal.answer() + " | witness in the request: true, strict reading: " + refusal.strictReading()
				+ ", witness in the answer: false, in the output: false" + state(refusal.bubbles()),
				answer(response) + " | witness in the request: " + holdsWitness(refusal.path() + refusal.body())
						+ ", strict reading: " + strictReading + ", witness in the answer: " + holdsWitness(response.body())
						+ ", in the output: " + holdsWitness(output.getAll().substring(before)) + state());
	}

	// R87: a refusal of the client is no event of the server, from any logger.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("refusals")
	void refusalWritesNoLine(Refusal refusal, CapturedOutput output) throws Exception {
		refusal.storeItsRows();
		int before = output.getAll().length();
		HttpResponse<String> response = send(refusal.method(), refusal.path(), refusal.body());

		assertEquals(refusal.answer() + " | witness in the request: true | records at WARN or ERROR: []",
				answer(response) + " | witness in the request: " + holdsWitness(refusal.path() + refusal.body())
						+ " | records at WARN or ERROR: " + recordsSince(before, output));
	}

	// R87: the witness is read back from the table, exactly as it was sent.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("acceptedWrites")
	void acceptedWriteNeverLogsTheContent(AcceptedWrite write, CapturedOutput output) throws Exception {
		int before = output.getAll().length();
		HttpResponse<String> response = send(write.method(), write.path(), write.body());

		assertEquals(write.status() + " | witness stored: true, in the output: false" + state(write.bubbles()),
				response.statusCode() + " | witness stored: " + storedLabels().contains(WITNESS)
						+ ", in the output: " + holdsWitness(output.getAll().substring(before)) + state());
	}

	static Stream<Refusal> refusals() {
		return Stream.of(
				new Refusal("json", "POST", BUBBLES,
						"{\"group\":\"TOOL\",\"label\":\"Docker\",\"" + WITNESS + "\":\"x\"}", AdminBubbleRequest.class,
						"refused, witness quoted: true", INVALID_REQUEST, false),
				new Refusal("content", "POST", BUBBLES, "{\"group\":\"TOOL\",\"label\":\"Docker\\n" + WITNESS + "\"}",
						AdminBubbleRequest.class, "accepted",
						"400 | application/json | {\"error\":\"invalid_content\",\"field\":\"bubble.label\",\"rule\":\"line_break\"}",
						false),
				new Refusal("id", "PUT", BUBBLES + "/" + WITNESS, "{\"label\":\"Docker\"}",
						AdminBubbleLabelRequest.class, "accepted", INVALID_REQUEST, false),
				new Refusal("group", "PUT", BUBBLES + "/groups/" + WITNESS + "/order",
						"{\"ids\":[9000000102,9000000103]}", AdminBubbleOrderRequest.class, "accepted", INVALID_REQUEST,
						false),
				new Refusal("unknown id", "PUT", BUBBLES + "/9000000999", LABEL_WITNESS, AdminBubbleLabelRequest.class,
						"accepted", "404 | application/json | {\"error\":\"bubble_not_found\"}", false),
				new Refusal("duplicate", "POST", BUBBLES, TOOL_WITNESS, AdminBubbleRequest.class, "accepted",
						"409 | application/json | {\"error\":\"duplicate_bubble\"}", true),
				new Refusal("id of a deletion", "DELETE", BUBBLES + "/" + WITNESS, "", null, "no body",
						INVALID_REQUEST, false));
	}

	static Stream<AcceptedWrite> acceptedWrites() {
		return Stream.of(
				new AcceptedWrite("creation", "POST", BUBBLES, TOOL_WITNESS, 201, STORED + STORED_WITNESS),
				new AcceptedWrite("rename", "PUT", MAVEN, LABEL_WITNESS, 204,
						"[TOOL, 0, Git, git], [TOOL, 1, <witness>, <witness>]"));
	}

	/** Named by toString, so that no report shows the witness of its path or body. */
	record Refusal(String name, String method, String path, String body, Class<?> bodyType, String strictReading,
			String answer, boolean witnessStored) {

		void storeItsRows() {
			if (witnessStored) {
				jdbcTemplate().update(INSERT_WITNESS, WITNESS, WITNESS);
			}
		}

		String bubbles() {
			return witnessStored ? STORED + STORED_WITNESS : STORED;
		}

		@Override
		public String toString() {
			return name;
		}
	}

	/** Named by toString, like Refusal. */
	record AcceptedWrite(String name, String method, String path, String body, int status, String bubbles) {

		@Override
		public String toString() {
			return name;
		}
	}

	/** The same body read by the strict settings directly: is it valid, and if not, does the refusal quote the witness? */
	private static String strictReadingOf(Refusal refusal) {
		if (refusal.bodyType() == null) {
			return "no body";
		}
		try {
			StrictJson.builder().build().readValue(refusal.body(), refusal.bodyType());
			return "accepted";
		}
		catch (JacksonException unreadable) {
			return "refused, witness quoted: " + holdsWitness(unreadable.getMessage());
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

	private static List<String> storedLabels() {
		return jdbcTemplate().queryForList("SELECT label FROM home_bubble", String.class);
	}

	private static String state(String bubbles) {
		return " | profile: [[1, Someone Example]] | bubbles: [" + bubbles
				+ "] | steps: [[231, Developer course]] | hobbies: [[331, Reading]]";
	}

	/** The rows of the four tables, masked. The ids of the bubbles are left out: that of a creation is generated. */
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

	private static int port() {
		return ((WebServerApplicationContext) context).getWebServer().getPort();
	}

	private static JdbcTemplate jdbcTemplate() {
		return context.getBean(JdbcTemplate.class);
	}

}
