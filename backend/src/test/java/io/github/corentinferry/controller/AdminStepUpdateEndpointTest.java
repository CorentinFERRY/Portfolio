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
import org.junit.jupiter.params.provider.ValueSource;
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
 * R14 to R18 of slice 11d2 for the PUT, and R23 and R24: PUT
 * /api/admin/home/steps/{id} replaces the eight values of one step, which
 * keeps its id and its place, or refuses them and changes nothing.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. The updated
 * step, "Store manager", is neither the first nor the last of the timeline,
 * and the positions follow neither the ids nor each other, so a step that
 * moved is always seen. None of its eight values is the one of the valid body,
 * so a value that was not replaced is seen too.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables, so that a write to another step or to
 * another table shows.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminStepUpdateEndpointTest {

	private static final String PATH = "/api/admin/home/steps/";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final String MANAGER = "9000000202";
	private static final String UNKNOWN = "9000000999";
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

	private static final String COURSE_ROW =
			"[9000000201, EDUCATION, Developer course, Campus, Eight months, 2022, 10, 2023, 6, 5]";
	private static final String MANAGER_ROW =
			"[9000000202, EXPERIENCE, Store manager, Annecy shop, Team of six, 2017, 3, 2020, 11, 3]";
	private static final String SCHOOL_ROW =
			"[9000000203, EDUCATION, High school, null, null, 2012, null, null, null, 0]";
	private static final List<String> STORED = withManagerAs(MANAGER_ROW);
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	private static final String BUBBLES = "bubbles: [[131, QUALITY, Rigorous, rigorous, 0]]";
	private static final String HOBBIES = "hobbies: [[331, Reading, Mostly novels, 0]]";

	/** A body the PUT accepts, and the values of its row, between the id and the position. */
	private static final String VALID = "{\"type\":\"EDUCATION\",\"title\":\"Java degree\",\"place\":\"Rennes\",\"detail\":\"Two years\",\"startYear\":2023,\"startMonth\":9,\"endYear\":2025,\"endMonth\":8}";
	private static final String VALID_VALUES = "EDUCATION, Java degree, Rennes, Two years, 2023, 9, 2025, 8";
	private static final String UPDATED = "204 | none | ";
	private static final String INVALID_REQUEST = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String UNAVAILABLE = "503 | application/json | {\"error\":\"profile_unavailable\"}";
	private static final String NOT_FOUND = "404 | application/json | {\"error\":\"step_not_found\"}";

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
		insertStep(201, "EDUCATION", "Developer course", "Campus", "Eight months", 2022, 10, 2023, 6, 5);
		insertStep(202, "EXPERIENCE", "Store manager", "Annecy shop", "Team of six", 2017, 3, 2020, 11, 3);
		insertStep(203, "EDUCATION", "High school", null, null, 2012, null, null, null, 0);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R14: the eight values; the id, the position and the other steps stay.
	@Test
	void replacesEveryValue() throws Exception {
		String outcome = put(MANAGER, VALID);

		assertEquals(UPDATED + " | " + state(PROFILE, withManagerAs("[9000000202, " + VALID_VALUES + ", 3]")),
				outcome + " | " + state());
	}

	// R14: the five optional values, all stored before, are absent from the body.
	@Test
	void clearsAbsentOptionals() throws Exception {
		String outcome = put(MANAGER, "{\"type\":\"EDUCATION\",\"title\":\"Java degree\",\"startYear\":2023}");

		assertEquals(UPDATED + " | " + state(PROFILE, withManagerAs(
				"[9000000202, EDUCATION, Java degree, null, null, 2023, null, null, null, 3]")),
				outcome + " | " + state());
	}

	// R14: outer spaces, one of them a no-break space, a decomposed accent (e, then
	// U+0301) and a Windows line ending.
	@Test
	void storesNormalizedTexts() throws Exception {
		String outcome = put(MANAGER, "{\"type\":\"EDUCATION\",\"title\":\"\u00a0 De\u0301veloppeur \",\"place\":\" Rennes \",\"detail\":\"One\\r\\nTwo \",\"startYear\":2023,\"startMonth\":9,\"endYear\":2025,\"endMonth\":8}");

		assertEquals(UPDATED + " | " + state(PROFILE, withManagerAs(
				"[9000000202, EDUCATION, D\u00e9veloppeur, Rennes, One\nTwo, 2023, 9, 2025, 8, 3]")),
				outcome + " | " + state());
	}

	// R14: an update adds no step, so the limit of 20 does not apply.
	@Test
	void updatesInAFullTable() throws Exception {
		jdbcTemplate.update("DELETE FROM home_step");
		IntStream.range(0, 20).forEach(index -> insertStep(301 + index, "EXPERIENCE", "Step " + index, null, null,
				2001, null, null, null, index));

		String outcome = put("9000000311", VALID);

		List<String> expected = IntStream.range(0, 20).mapToObj(index -> "[" + (FIRST_TEST_ID + 301 + index) + ", "
				+ (index == 10 ? VALID_VALUES : "EXPERIENCE, Step " + index + ", null, null, 2001, null, null, null")
				+ ", " + index + "]").toList();
		assertEquals(UPDATED + " | " + state(PROFILE, expected), outcome + " | " + state());
	}

	// R14: no duplicate rule; every value of "Developer course", position apart.
	@Test
	void acceptsTheValuesOfAnother() throws Exception {
		String outcome = put(MANAGER, "{\"type\":\"EDUCATION\",\"title\":\"Developer course\",\"place\":\"Campus\",\"detail\":\"Eight months\",\"startYear\":2022,\"startMonth\":10,\"endYear\":2023,\"endMonth\":6}");

		assertEquals(UPDATED + " | " + state(PROFILE, withManagerAs(
				"[9000000202, EDUCATION, Developer course, Campus, Eight months, 2022, 10, 2023, 6, 3]")),
				outcome + " | " + state());
	}

	// R15: the field and the rule in the answer, never the value.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("brokenRules")
	void refusesBrokenRule(String name, String body, String field, String rule) throws Exception {
		assertEquals("400 | application/json | {\"error\":\"invalid_content\",\"field\":\"step." + field
				+ "\",\"rule\":\"" + rule + "\"} | " + state(PROFILE, STORED), put(MANAGER, body) + " | " + state());
	}

	// R16: the schema does not compare the end with the start, so only the
	// application can refuse these two. The field is the one that decides. The
	// other values are valid and none is the stored one, so a partial update shows.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({
			"earlier year, 2023, 5, 2022, 6, endYear",
			"same year and earlier month, 2023, 5, 2023, 4, endMonth"})
	void refusesEndBeforeStart(String name, int startYear, int startMonth, int endYear, int endMonth, String field)
			throws Exception {
		String outcome = put(MANAGER, "{\"type\":\"EDUCATION\",\"title\":\"Java degree\",\"place\":\"Rennes\",\"detail\":\"Two years\",\"startYear\":"
				+ startYear + ",\"startMonth\":" + startMonth + ",\"endYear\":" + endYear + ",\"endMonth\":" + endMonth
				+ "}");

		assertEquals("400 | application/json | {\"error\":\"invalid_content\",\"field\":\"step." + field
				+ "\",\"rule\":\"end_before_start\"} | " + state(PROFILE, STORED), outcome + " | " + state());
	}

	// R17: only the exact writing of a positive long is an id; the last value has 20 digits.
	@ParameterizedTest(name = "[{index}] {0}")
	@ValueSource(strings = {"0", "007", "-1", "+1", "abc", "1.5", "9223372036854775808", "10000000000000000000"})
	void refusesInvalidId(String id) throws Exception {
		assertEquals(INVALID_REQUEST + " | " + state(PROFILE, STORED), put(id, VALID) + " | " + state());
	}

	// R17, and R18 for the third case: the id is looked up before the content is checked.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"absent, 9000000999, Java degree", "largest long, 9223372036854775807, Java degree",
			"absent and invalid content, 9000000999, ''"})
	void refusesUnknownId(String name, String id, String title) throws Exception {
		assertEquals(NOT_FOUND + " | " + state(PROFILE, STORED), put(id, validWithTitle(title)) + " | " + state());
	}

	// R18: the absence of the profile is answered before the unknown id and the content.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"valid, 9000000202, Java degree", "absent id, 9000000999, Java degree",
			"invalid content, 9000000202, ''"})
	void answersUnavailableFirst(String name, String id, String title) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, STORED),
				put(id, validWithTitle(title)) + " | " + state());
	}

	// R18
	@Test
	void refusesInvalidIdBeforeTheProfileCheck() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED), put("abc", VALID) + " | " + state());
	}

	// R18: neither the profile nor the step exists, and the body is still answered first.
	@Test
	void refusesUnreadableBodyFirst() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED),
				put(UNKNOWN, "{\"type\":\"EDUCATION\",\"title\":") + " | " + state());
	}

	// R23: right after the PUT, the public read and the admin read both show the new values in their place.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String status = put(MANAGER, VALID).substring(0, 3);

		String school = "\"type\":\"EDUCATION\",\"title\":\"High school\",\"place\":null,\"detail\":null,\"startYear\":2012,\"startMonth\":null,\"endYear\":null,\"endMonth\":null}";
		String updated = "\"type\":\"EDUCATION\",\"title\":\"Java degree\",\"place\":\"Rennes\",\"detail\":\"Two years\",\"startYear\":2023,\"startMonth\":9,\"endYear\":2025,\"endMonth\":8}";
		String course = "\"type\":\"EDUCATION\",\"title\":\"Developer course\",\"place\":\"Campus\",\"detail\":\"Eight months\",\"startYear\":2022,\"startMonth\":10,\"endYear\":2023,\"endMonth\":6}";
		assertEquals("204 | public: 200 [{" + school + ",{" + updated + ",{" + course + "]"
				+ " | admin: 200 [{\"id\":9000000203," + school + ",{\"id\":9000000202," + updated
				+ ",{\"id\":9000000201," + course + "] | "
				+ state(PROFILE, withManagerAs("[9000000202, " + VALID_VALUES + ", 3]")),
				status + " | public: " + stepsOf(get("/api/home", false)) + " | admin: "
						+ stepsOf(get("/api/admin/home", true)) + " | " + state());
	}

	/** The valid body with one value changed or left out. */
	static Stream<Arguments> brokenRules() {
		return Stream.of(
				Arguments.of("type absent", VALID.replace("\"type\":\"EDUCATION\",", ""), "type", "missing"),
				Arguments.of("title blank", validWithTitle("  "), "title", "blank"),
				Arguments.of("detail of 1001 characters", VALID.replace("Two years", "x".repeat(1001)), "detail",
						"too_long"),
				Arguments.of("start month 13", VALID.replace("\"startMonth\":9", "\"startMonth\":13"), "startMonth",
						"out_of_range"),
				Arguments.of("end month without a year", VALID.replace("\"endYear\":2025,", ""), "endYear", "missing"));
	}

	private static String validWithTitle(String title) {
		return VALID.replace("\"Java degree\"", "\"" + title + "\"");
	}

	private void insertStep(int number, String type, String title, String place, String detail, Integer startYear,
			Integer startMonth, Integer endYear, Integer endMonth, int position) {
		jdbcTemplate.update(INSERT_STEP, FIRST_TEST_ID + number, type, title, place, detail, startYear, startMonth,
				endYear, endMonth, position);
	}

	/** The three stored steps, sorted by id, with the given row in place of the one of "Store manager". */
	private static List<String> withManagerAs(String row) {
		return List.of(COURSE_ROW, row, SCHOOL_ROW);
	}

	private String put(String id, String body) throws IOException, InterruptedException {
		HttpResponse<String> response = AdminHttp.putJson(port, PATH + id, body, TestJwts.valid(), csrfToken);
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

	/** The rows of the four tables. */
	private String state() {
		return "profile: " + rows(SELECT_PROFILE) + " | bubbles: " + rows(SELECT_BUBBLES) + " | steps: "
				+ rows(SELECT_STEPS) + " | hobbies: " + rows(SELECT_HOBBIES);
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private List<List<Object>> rows(String sql) {
		return jdbcTemplate.queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values())).toList();
	}

}
