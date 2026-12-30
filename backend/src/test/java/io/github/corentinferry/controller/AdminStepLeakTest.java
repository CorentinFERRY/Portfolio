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
 * R26 of slice 11d2: a write of the steps, refused or accepted, never writes
 * what the client sent, and a refusal writes no line at WARN or ERROR.
 * Production configuration, real HTTP, and an in-memory database of its own.
 *
 * <p>A fixed witness in mixed case is sent in the path or in the body. It is
 * searched whole, by marker and by fragment, ignoring case. An order holds
 * numbers only, so its witness is an id that no step has and that looks like
 * no other number of the tests.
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
class AdminStepLeakTest {

	private static final String MARKER = "Rq11d2Step";
	private static final String FRAGMENT = "M6rK3";
	private static final String WITNESS = MARKER + FRAGMENT;
	private static final String WITNESS_ID = "8264937150264";

	private static final String DATABASE = "admin-step-leak";
	private static final String STEPS = "/api/admin/home/steps";
	private static final String MANAGER = STEPS + "/9000000202";
	private static final String ORDER = "/api/admin/home/order/steps";
	private static final String VALID = "{\"type\":\"EDUCATION\",\"title\":\"Course\",\"startYear\":2022}";
	/** Valid too, with the witness in every text. */
	private static final String VALID_WITNESS = "{\"type\":\"EDUCATION\",\"title\":\"" + WITNESS + "\",\"place\":\""
			+ WITNESS + "\",\"detail\":\"" + WITNESS + "\",\"startYear\":2020}";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'TOOL', 'Git', 'git', 0)";
	private static final String INSERT_STEPS = "INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (9000000202, 'EXPERIENCE', 'Store manager', 2017, 1), (9000000203, 'EDUCATION', 'High school', 2012, 0)";
	private static final String INSERT_FILLER =
			"INSERT INTO home_step (step_type, title, start_year, position) VALUES ('EDUCATION', 'Filler', 2000, ?)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (331, 'Reading', 'Mostly novels', 0)";
	private static final String INVALID_REQUEST = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String SCHOOL = "[EDUCATION, 0, High school, null, null, 2012]";
	private static final String STORED = SCHOOL + ", [EXPERIENCE, 1, Store manager, null, null, 2017]";
	private static final String WITNESS_VALUES = "<witness>, <witness>, <witness>, 2020]";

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
		jdbcTemplate().update(INSERT_STEPS);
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
		LoggerFactory.getLogger(AdminStepLeakTest.class).warn("capture control line");

		assertEquals(List.of("WARN | capture control line"), recordsSince(before, output));
	}

	// R26
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("refusals")
	void refusalLeaksNothing(Refusal refusal, CapturedOutput output) throws Exception {
		refusal.storeItsRows();
		String strictReading = strictReadingOf(refusal);
		int before = output.getAll().length();
		HttpResponse<String> response = send(refusal.method(), refusal.path(), refusal.body());

		assertEquals(refusal.answer() + " | witness in the request: true, strict reading: " + refusal.strictReading()
				+ ", witness in the answer: false, in the output: false" + state(refusal.steps()),
				answer(response) + " | witness in the request: " + holdsWitness(refusal.path() + refusal.body())
						+ ", strict reading: " + strictReading + ", witness in the answer: " + holdsWitness(response.body())
						+ ", in the output: " + holdsWitness(output.getAll().substring(before)) + state());
	}

	// R26: a refusal of the client is no event of the server, from any logger.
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

	// R26: the witness is read back from the table, exactly as it was sent.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("acceptedWrites")
	void acceptedWriteNeverLogsTheContent(AcceptedWrite write, CapturedOutput output) throws Exception {
		int before = output.getAll().length();
		HttpResponse<String> response = send(write.method(), write.path(), VALID_WITNESS);

		assertEquals(write.status() + " | witness stored: true, in the output: false" + state(write.steps()),
				response.statusCode() + " | witness stored: " + storedTitles().contains(WITNESS)
						+ ", in the output: " + holdsWitness(output.getAll().substring(before)) + state());
	}

	static Stream<Refusal> refusals() {
		return Stream.of(
				new Refusal("json", "POST", STEPS,
						"{\"type\":\"EDUCATION\",\"title\":\"Course\",\"startYear\":2022,\"" + WITNESS + "\":\"x\"}",
						AdminStepRequest.class, "refused, witness quoted: true", INVALID_REQUEST, false),
				new Refusal("content", "POST", STEPS,
						"{\"type\":\"EDUCATION\",\"title\":\"Course\\n" + WITNESS + "\",\"startYear\":2022}",
						AdminStepRequest.class, "accepted",
						"400 | application/json | {\"error\":\"invalid_content\",\"field\":\"step.title\",\"rule\":\"line_break\"}",
						false),
				new Refusal("end before start", "POST", STEPS,
						VALID_WITNESS.replace("\"startYear\":2020", "\"startYear\":2020,\"endYear\":2019"),
						AdminStepRequest.class, "accepted",
						"400 | application/json | {\"error\":\"invalid_content\",\"field\":\"step.endYear\",\"rule\":\"end_before_start\"}",
						false),
				new Refusal("invalid id", "PUT", STEPS + "/" + WITNESS, VALID, AdminStepRequest.class, "accepted",
						INVALID_REQUEST, false),
				new Refusal("unknown id", "PUT", STEPS + "/9000000999", VALID_WITNESS, AdminStepRequest.class,
						"accepted", "404 | application/json | {\"error\":\"step_not_found\"}", false),
				new Refusal("limit reached", "POST", STEPS, VALID_WITNESS, AdminStepRequest.class, "accepted",
						"409 | application/json | {\"error\":\"limit_reached\"}", true),
				new Refusal("stale order", "PUT", ORDER, "{\"ids\":[9000000202,9000000203," + WITNESS_ID + "]}",
						AdminOrderRequest.class, "accepted", "409 | application/json | {\"error\":\"stale_order\"}",
						false),
				new Refusal("id of a deletion", "DELETE", STEPS + "/" + WITNESS, "", null, "no body",
						INVALID_REQUEST, false),
				new Refusal("text in the order", "PUT", ORDER, "{\"ids\":[9000000202,\"" + WITNESS + "\"]}",
						AdminOrderRequest.class, "refused, witness quoted: true", INVALID_REQUEST, false));
	}

	static Stream<AcceptedWrite> acceptedWrites() {
		return Stream.of(
				new AcceptedWrite("creation", "POST", STEPS, 201, STORED + ", [EDUCATION, 2, " + WITNESS_VALUES),
				new AcceptedWrite("update", "PUT", MANAGER, 204, SCHOOL + ", [EDUCATION, 1, " + WITNESS_VALUES));
	}

	/** Named by toString, so that no report shows the witness of its path or body. */
	record Refusal(String name, String method, String path, String body, Class<?> bodyType, String strictReading,
			String answer, boolean fullTimeline) {

		/** A full timeline holds 20 steps: the two of every test, then 18 others. */
		void storeItsRows() {
			if (fullTimeline) {
				for (int position = 2; position < 20; position++) {
					jdbcTemplate().update(INSERT_FILLER, position);
				}
			}
		}

		String steps() {
			StringBuilder steps = new StringBuilder(STORED);
			if (fullTimeline) {
				for (int position = 2; position < 20; position++) {
					steps.append(", [EDUCATION, ").append(position).append(", Filler, null, null, 2000]");
				}
			}
			return steps.toString();
		}

		@Override
		public String toString() {
			return name;
		}
	}

	/** Named by toString, like Refusal. Its body is VALID_WITNESS. */
	record AcceptedWrite(String name, String method, String path, int status, String steps) {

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

	private static List<String> storedTitles() {
		return jdbcTemplate().queryForList("SELECT title FROM home_step", String.class);
	}

	private static String state(String steps) {
		return " | profile: [[1, Someone Example]] | bubbles: [[131, Git]] | steps: [" + steps
				+ "] | hobbies: [[331, Reading]]";
	}

	/** The rows of the four tables, masked. The ids of the steps are left out: that of a creation is generated. */
	private static String state() {
		return masked(" | profile: " + rows("SELECT id, full_name FROM home_profile") + " | bubbles: "
				+ rows("SELECT id, label FROM home_bubble") + " | steps: "
				+ rows("SELECT step_type, position, title, place, detail, start_year FROM home_step ORDER BY position, id")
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

	private static int port() {
		return ((WebServerApplicationContext) context).getWebServer().getPort();
	}

	private static JdbcTemplate jdbcTemplate() {
		return context.getBean(JdbcTemplate.class);
	}

}
