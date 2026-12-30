package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import testsupport.AdminHttp;
import testsupport.HomeTables;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R7 to R13 of slice 11d2, and R23 and R24 for the POST: POST
 * /api/admin/home/steps adds one step at the end of the timeline, or refuses it
 * and changes nothing.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. The rows
 * inserted here have ids above nine billion, far from the ids the database
 * generates, so a row with a smaller id is the created one: it is shown as
 * "new" and comes first.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables, so that a write to another table shows.
 * The bounds 19, 20 and 21 are written out, never read from the production
 * constant.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminStepCreateEndpointTest {

	private static final String PATH = "/api/admin/home/steps";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final long FIRST_TEST_ID = 9_000_000_000L;
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'QUALITY', 'Rigorous', 'rigorous', 0)";
	private static final String INSERT_STEP = "INSERT INTO home_step (id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (331, 'Reading', 'Mostly novels', 0)";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final String SELECT_BUBBLES =
			"SELECT id, bubble_group, label, label_key, position FROM home_bubble ORDER BY id";
	private static final String SELECT_STEPS = "SELECT id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position FROM home_step ORDER BY id";
	private static final String SELECT_HOBBIES = "SELECT id, title, description, position FROM home_hobby ORDER BY id";

	/** The steps of every test, sorted by id, of the two types; the positions do not follow the ids. */
	private static final List<String> STORED = List.of(
			"[9000000201, EDUCATION, Developer course, Campus, Eight months, 2022, 10, 2023, 6, 1]",
			"[9000000202, EXPERIENCE, Store manager, null, null, 2019, null, null, null, 0]");
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	private static final String BUBBLES = "bubbles: [[131, QUALITY, Rigorous, rigorous, 0]]";
	private static final String HOBBIES = "hobbies: [[331, Reading, Mostly novels, 0]]";

	/** A body the POST accepts, the answer to it after its id, and its row before its position. */
	private static final String VALID = "{\"type\":\"EXPERIENCE\",\"title\":\"Developer\",\"place\":\"Rennes\",\"detail\":\"Java team\",\"startYear\":2023,\"startMonth\":9,\"endYear\":2024,\"endMonth\":8}";
	private static final String VALID_ANSWER = "\"type\":\"EXPERIENCE\",\"title\":\"Developer\",\"place\":\"Rennes\",\"detail\":\"Java team\",\"startYear\":2023,\"startMonth\":9,\"endYear\":2024,\"endMonth\":8}";
	private static final String VALID_ROW = "[new, EXPERIENCE, Developer, Rennes, Java team, 2023, 9, 2024, 8, ";
	private static final String INVALID_REQUEST = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String UNAVAILABLE = "503 | application/json | {\"error\":\"profile_unavailable\"}";
	private static final String LIMIT_REACHED = "409 | application/json | {\"error\":\"limit_reached\"}";

	@LocalServerPort
	private int port;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private String csrfToken;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	@BeforeEach
	void prepare() throws Exception {
		HomeTables.clear(jdbcTemplate);
		jdbcTemplate.update(INSERT_PROFILE);
		jdbcTemplate.update(INSERT_BUBBLE);
		jdbcTemplate.update(INSERT_HOBBY);
		insertStep(201, "EDUCATION", "Developer course", "Campus", "Eight months", 2022, 10, 2023, 6, 1);
		insertStep(202, "EXPERIENCE", "Store manager", null, null, 2019, null, null, null, 0);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R7: after the two steps, whatever their types: the timeline has one order.
	@Test
	void createsAtTheEnd() throws Exception {
		String outcome = post(VALID);

		assertEquals(created(VALID_ANSWER) + " | " + state(PROFILE, with(VALID_ROW + "2]", STORED)),
				outcome + " | " + state());
	}

	// R7: there may be gaps; the end is after the last position, not at the number of steps.
	@Test
	void appendsAfterAGap() throws Exception {
		insertStep(203, "EDUCATION", "Degree", null, null, 2015, null, null, null, 5);

		String outcome = post(VALID);

		assertEquals(created(VALID_ANSWER) + " | " + state(PROFILE, with(VALID_ROW + "6]", STORED,
				"[9000000203, EDUCATION, Degree, null, null, 2015, null, null, null, 5]")), outcome + " | " + state());
	}

	@Test
	void createsTheFirst() throws Exception {
		jdbcTemplate.update("DELETE FROM home_step");

		String outcome = post(VALID);

		assertEquals(created(VALID_ANSWER) + " | " + state(PROFILE, List.of(VALID_ROW + "0]")),
				outcome + " | " + state());
	}

	// R8: outer spaces, one of them a no-break space, a decomposed accent (e, then
	// U+0301) and a Windows line ending; the answer and the row hold the same texts.
	@Test
	void storesNormalizedTexts() throws Exception {
		String outcome = post("{\"type\":\"EDUCATION\",\"title\":\"\u00a0 De\u0301veloppeur \",\"place\":\" Rennes \",\"detail\":\"One\\r\\nTwo \",\"startYear\":2023,\"startMonth\":9,\"endYear\":2024,\"endMonth\":8}");

		assertEquals(created("\"type\":\"EDUCATION\",\"title\":\"D\u00e9veloppeur\",\"place\":\"Rennes\",\"detail\":\"One\\nTwo\",\"startYear\":2023,\"startMonth\":9,\"endYear\":2024,\"endMonth\":8}")
				+ " | " + state(PROFILE, with(
						"[new, EDUCATION, D\u00e9veloppeur, Rennes, One\nTwo, 2023, 9, 2024, 8, 2]", STORED)),
				outcome + " | " + state());
	}

	// R8: absent from the body, null in the answer and in the row.
	@Test
	void keepsAbsentOptionals() throws Exception {
		String outcome = post("{\"type\":\"EDUCATION\",\"title\":\"Degree\",\"startYear\":2023}");

		assertEquals(created("\"type\":\"EDUCATION\",\"title\":\"Degree\",\"place\":null,\"detail\":null,\"startYear\":2023,\"startMonth\":null,\"endYear\":null,\"endMonth\":null}")
				+ " | " + state(PROFILE, with("[new, EDUCATION, Degree, null, null, 2023, null, null, null, 2]", STORED)),
				outcome + " | " + state());
	}

	// R9: the field and the rule in the answer, never the value.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("brokenRules")
	void refusesBrokenRule(String name, String body, String field, String rule) throws Exception {
		assertEquals(invalidContent(field, rule) + " | " + state(PROFILE, STORED), post(body) + " | " + state());
	}

	// R10: the schema does not compare the end with the start, so only the
	// application can refuse these two. The field is the one that decides.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({
			"earlier year, 2023, 5, 2022, 6, endYear",
			"same year and earlier month, 2023, 5, 2023, 4, endMonth"})
	void refusesEndBeforeStart(String name, int startYear, int startMonth, int endYear, int endMonth, String field)
			throws Exception {
		String outcome = post("{\"type\":\"EXPERIENCE\",\"title\":\"Developer\",\"startYear\":" + startYear
				+ ",\"startMonth\":" + startMonth + ",\"endYear\":" + endYear + ",\"endMonth\":" + endMonth + "}");

		assertEquals("400 | application/json | {\"error\":\"invalid_content\",\"field\":\"step." + field
				+ "\",\"rule\":\"end_before_start\"} | " + state(PROFILE, STORED), outcome + " | " + state());
	}

	// R11: every value of the first stored step, position apart.
	@Test
	void acceptsTheSameStepTwice() throws Exception {
		String outcome = post("{\"type\":\"EDUCATION\",\"title\":\"Developer course\",\"place\":\"Campus\",\"detail\":\"Eight months\",\"startYear\":2022,\"startMonth\":10,\"endYear\":2023,\"endMonth\":6}");

		assertEquals(created("\"type\":\"EDUCATION\",\"title\":\"Developer course\",\"place\":\"Campus\",\"detail\":\"Eight months\",\"startYear\":2022,\"startMonth\":10,\"endYear\":2023,\"endMonth\":6}")
				+ " | " + state(PROFILE, with(
						"[new, EDUCATION, Developer course, Campus, Eight months, 2022, 10, 2023, 6, 2]", STORED)),
				outcome + " | " + state());
	}

	// R12: with 19 steps the twentieth is accepted; 21 cannot come from the
	// application, but a timeline that holds too many must not accept one more.
	@ParameterizedTest(name = "[{index}] {0} steps")
	@CsvSource({"19, true", "20, false", "21, false"})
	void respectsTheLimit(int count, boolean accepted) throws Exception {
		List<String> before = replaceStepsBy(count);

		String outcome = post(VALID);

		assertEquals(accepted
				? created(VALID_ANSWER) + " | " + state(PROFILE, with(VALID_ROW + "19]", before))
				: LIMIT_REACHED + " | " + state(PROFILE, before), outcome + " | " + state());
	}

	// R13: the content is checked before the limit.
	@Test
	void brokenRuleInAFullTable() throws Exception {
		List<String> full = replaceStepsBy(20);

		assertEquals(invalidContent("title", "blank") + " | " + state(PROFILE, full),
				post(VALID.replace("\"Developer\"", "\"  \"")) + " | " + state());
	}

	// R13: the absence of the profile is answered before the content and the limit.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"valid, Developer, 1", "invalid content, '', 1", "full table, Developer, 20"})
	void answersUnavailableFirst(String name, String title, int count) throws Exception {
		List<String> before = replaceStepsBy(count);
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, before),
				post(VALID.replace("\"Developer\"", "\"" + title + "\"")) + " | " + state());
	}

	// R13: an unreadable body is answered before the absence of the profile.
	@Test
	void refusesUnreadableBodyFirst() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED),
				post("{\"type\":\"EXPERIENCE\",\"title\":") + " | " + state());
	}

	// R23: right after the POST, the public read and the admin read both show the step in its place.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String status = post(VALID).substring(0, 3);

		String manager = "\"type\":\"EXPERIENCE\",\"title\":\"Store manager\",\"place\":null,\"detail\":null,\"startYear\":2019,\"startMonth\":null,\"endYear\":null,\"endMonth\":null}";
		String course = "\"type\":\"EDUCATION\",\"title\":\"Developer course\",\"place\":\"Campus\",\"detail\":\"Eight months\",\"startYear\":2022,\"startMonth\":10,\"endYear\":2023,\"endMonth\":6}";
		assertEquals("201 | public: 200 [{" + manager + ",{" + course + ",{" + VALID_ANSWER + "]"
				+ " | admin: 200 [{\"id\":9000000202," + manager + ",{\"id\":9000000201," + course + ",{\"id\":"
				+ createdId() + "," + VALID_ANSWER + "] | " + state(PROFILE, with(VALID_ROW + "2]", STORED)),
				status + " | public: " + stepsOf(get("/api/home", false)) + " | admin: "
						+ stepsOf(get("/api/admin/home", true)) + " | " + state());
	}

	/** The valid body with one value changed or left out. */
	static Stream<Arguments> brokenRules() {
		return Stream.of(
				Arguments.of("type absent", VALID.replace("\"type\":\"EXPERIENCE\",", ""), "type", "missing"),
				Arguments.of("type null", VALID.replace("\"EXPERIENCE\"", "null"), "type", "missing"),
				Arguments.of("title absent", VALID.replace("\"title\":\"Developer\",", ""), "title", "missing"),
				Arguments.of("title blank", VALID.replace("\"Developer\"", "\"  \""), "title", "blank"),
				Arguments.of("title of 121 characters", VALID.replace("Developer", "x".repeat(121)), "title",
						"too_long"),
				Arguments.of("title on two lines", VALID.replace("Developer", "Deve\\nloper"), "title", "line_break"),
				Arguments.of("place of 121 characters", VALID.replace("Rennes", "x".repeat(121)), "place", "too_long"),
				Arguments.of("detail of 1001 characters", VALID.replace("Java team", "x".repeat(1001)), "detail",
						"too_long"),
				Arguments.of("start year absent", VALID.replace("\"startYear\":2023,", ""), "startYear", "missing"),
				Arguments.of("start year 1949", VALID.replace("2023", "1949"), "startYear", "out_of_range"),
				Arguments.of("start month 13", VALID.replace("\"startMonth\":9", "\"startMonth\":13"), "startMonth",
						"out_of_range"),
				Arguments.of("end year 2101", VALID.replace("2024", "2101"), "endYear", "out_of_range"),
				Arguments.of("end month 13", VALID.replace("\"endMonth\":8", "\"endMonth\":13"), "endMonth",
						"out_of_range"),
				Arguments.of("end month without a year", VALID.replace("\"endYear\":2024,", ""), "endYear", "missing"));
	}

	private void insertStep(int number, String type, String title, String place, String detail, Integer startYear,
			Integer startMonth, Integer endYear, Integer endMonth, int position) {
		jdbcTemplate.update(INSERT_STEP, FIRST_TEST_ID + number, type, title, place, detail, startYear, startMonth,
				endYear, endMonth, position);
	}

	/** Puts this number of steps in place of the stored ones, and returns the rows of the whole table. */
	private List<String> replaceStepsBy(int count) {
		jdbcTemplate.update("DELETE FROM home_step");
		IntStream.range(0, count).forEach(index -> insertStep(301 + index, "EDUCATION", "Step " + index, null, null,
				2001, null, null, null, index));
		return IntStream.range(0, count).mapToObj(index -> "[" + (FIRST_TEST_ID + 301 + index) + ", EDUCATION, Step "
				+ index + ", null, null, 2001, null, null, null, " + index + "]").toList();
	}

	/** The new row, which has the smallest id, then the rows present before, then the ones of the test. */
	private static List<String> with(String created, List<String> stored, String... others) {
		List<String> rows = new ArrayList<>(List.of(created));
		rows.addAll(stored);
		rows.addAll(List.of(others));
		return rows;
	}

	/** The answer to an accepted POST: the id read back from the table, then the eight other values. */
	private String created(String valuesAfterId) {
		return "201 | application/json | {\"id\":" + createdId() + "," + valuesAfterId;
	}

	/** The id of the only row that this class did not insert, or what was found instead. */
	private String createdId() {
		List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM home_step WHERE id < ?", Long.class,
				FIRST_TEST_ID);
		return ids.size() == 1 ? ids.getFirst().toString() : "created rows: " + ids;
	}

	private static String invalidContent(String field, String rule) {
		return "400 | application/json | {\"error\":\"invalid_content\",\"field\":\"step." + field
				+ "\",\"rule\":\"" + rule + "\"}";
	}

	private String post(String body) throws IOException, InterruptedException {
		HttpResponse<String> response = AdminHttp.postJson(port, PATH, body, TestJwts.valid(), csrfToken);
		return response.statusCode() + " | " + response.headers().firstValue("Content-Type").orElse("none") + " | "
				+ response.body();
	}

	private HttpResponse<String> get(String path, boolean asAdmin) throws IOException, InterruptedException {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
		if (asAdmin) {
			request.header("Cookie", TestJwts.COOKIE_NAME + "=" + TestJwts.valid());
		}
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}
	}

	/** The status, then the steps of a read, or its whole body when it has none. */
	private static String stepsOf(HttpResponse<String> response) {
		String steps = response.statusCode() == 200
				? MAPPER.readTree(response.body()).path("steps").toString() : response.body();
		return response.statusCode() + " " + steps;
	}

	private static String state(String profile, List<String> steps) {
		return profile + " | " + BUBBLES + " | steps: " + steps + " | " + HOBBIES;
	}

	/** The rows of the four tables, the id of a created step shown as "new". */
	private String state() {
		List<List<Object>> steps = rows(SELECT_STEPS);
		steps.stream().filter(step -> (Long) step.getFirst() < FIRST_TEST_ID).forEach(step -> step.set(0, "new"));
		return "profile: " + rows(SELECT_PROFILE) + " | bubbles: " + rows(SELECT_BUBBLES) + " | steps: " + steps
				+ " | hobbies: " + rows(SELECT_HOBBIES);
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private List<List<Object>> rows(String sql) {
		return jdbcTemplate.queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values())).toList();
	}

}
