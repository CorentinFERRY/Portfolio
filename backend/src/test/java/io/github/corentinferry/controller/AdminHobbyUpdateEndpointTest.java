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
 * R39 to R42 of slice 11d2 for the PUT, and R47 and R48: PUT
 * /api/admin/home/hobbies/{id} replaces both texts of one main hobby, which
 * keeps its id and its place, or refuses them and changes nothing.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. The updated
 * hobby, "Chess", is neither the first nor the last of the list, and the
 * positions follow neither the ids nor each other, so a hobby that moved is
 * always seen. Neither of its texts is the one of the valid body, so a text
 * that was not replaced is seen too.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables, so that a write to another hobby or to
 * another table shows. A step has the id of "Chess", and another one has an id
 * that no hobby has, so a hobby looked up among the steps shows too.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminHobbyUpdateEndpointTest {

	private static final String PATH = "/api/admin/home/hobbies/";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final String CHESS = "9000000402";
	private static final String UNKNOWN = "9000000999";
	private static final long FIRST_TEST_ID = 9_000_000_000L;
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'QUALITY', 'Rigorous', 'rigorous', 0)";
	private static final String INSERT_STEPS = "INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (9000000402, 'EDUCATION', 'Developer course', 2022, 4), (9000000409, 'EXPERIENCE', 'Store manager', 2019, 3)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (?, ?, ?, ?)";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final String SELECT_BUBBLES =
			"SELECT id, bubble_group, label, label_key, position FROM home_bubble ORDER BY id";
	private static final String SELECT_STEPS = "SELECT id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position FROM home_step ORDER BY id";
	private static final String SELECT_HOBBIES = "SELECT id, title, description, position FROM home_hobby ORDER BY id";

	private static final List<String> STORED = withChessAs("Chess, Club games");
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	private static final String BUBBLES = "bubbles: [[131, QUALITY, Rigorous, rigorous, 0]]";
	private static final String STEPS = "steps: [[9000000402, EDUCATION, Developer course, null, null, 2022, null, null, null, 4], [9000000409, EXPERIENCE, Store manager, null, null, 2019, null, null, null, 3]]";

	/** A body the PUT accepts, and the texts of its row, between the id and the position. */
	private static final String VALID = "{\"title\":\"Climbing\",\"description\":\"Indoor and outdoor\"}";
	private static final String VALID_TEXTS = "Climbing, Indoor and outdoor";
	private static final String UPDATED = "204 | none | ";
	private static final String INVALID_REQUEST = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String UNAVAILABLE = "503 | application/json | {\"error\":\"profile_unavailable\"}";
	private static final String NOT_FOUND = "404 | application/json | {\"error\":\"hobby_not_found\"}";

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
		jdbcTemplate.update(INSERT_STEPS);
		insertHobby(401, "Reading", "Mostly novels", 5);
		insertHobby(402, "Chess", "Club games", 3);
		insertHobby(403, "Cooking", "Weekend meals", 0);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R39: both texts; the id, the position and the other hobbies stay.
	@Test
	void replacesBothTexts() throws Exception {
		String outcome = put(CHESS, VALID);

		assertEquals(UPDATED + " | " + state(PROFILE, withChessAs(VALID_TEXTS)), outcome + " | " + state());
	}

	// R39: outer spaces, one of them a no-break space, a decomposed accent (e, then
	// U+0301) and a Windows line ending.
	@Test
	void storesNormalizedTexts() throws Exception {
		String outcome = put(CHESS, "{\"title\":\"\u00a0 Randonne\u0301e \",\"description\":\" One\\r\\nTwo \"}");

		assertEquals(UPDATED + " | " + state(PROFILE, withChessAs("Randonn\u00e9e, One\nTwo")),
				outcome + " | " + state());
	}

	// R39: an update adds no hobby, so the limit of 10 does not apply. No step has
	// the id of the updated hobby here.
	@Test
	void updatesInAFullTable() throws Exception {
		jdbcTemplate.update("DELETE FROM home_hobby");
		IntStream.range(0, 10).forEach(index -> insertHobby(501 + index, "Hobby " + index, "Text " + index, index));

		String outcome = put("9000000506", VALID);

		List<String> expected = IntStream.range(0, 10).mapToObj(index -> "[" + (FIRST_TEST_ID + 501 + index) + ", "
				+ (index == 5 ? VALID_TEXTS : "Hobby " + index + ", Text " + index) + ", " + index + "]").toList();
		assertEquals(UPDATED + " | " + state(PROFILE, expected), outcome + " | " + state());
	}

	// R39: no duplicate rule; both texts of "Reading".
	@Test
	void acceptsTheTextsOfAnother() throws Exception {
		String outcome = put(CHESS, "{\"title\":\"Reading\",\"description\":\"Mostly novels\"}");

		assertEquals(UPDATED + " | " + state(PROFILE, withChessAs("Reading, Mostly novels")),
				outcome + " | " + state());
	}

	// R40: the field and the rule in the answer, never the value. An absent text is refused, never kept.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("brokenRules")
	void refusesBrokenRule(String name, String body, String field, String rule) throws Exception {
		assertEquals("400 | application/json | {\"error\":\"invalid_content\",\"field\":\"hobby." + field
				+ "\",\"rule\":\"" + rule + "\"} | " + state(PROFILE, STORED), put(CHESS, body) + " | " + state());
	}

	// R41: read like the id of a step, whose test holds the full list of refused writings.
	@ParameterizedTest(name = "[{index}] {0}")
	@ValueSource(strings = {"007", "abc"})
	void refusesInvalidId(String id) throws Exception {
		assertEquals(INVALID_REQUEST + " | " + state(PROFILE, STORED), put(id, VALID) + " | " + state());
	}

	// R41, R48 for the second case, and R42 for the third: the id is looked up
	// among the hobbies only, and before the content is checked.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"absent, 9000000999, Climbing", "id of a step only, 9000000409, Climbing",
			"absent and invalid content, 9000000999, ''"})
	void refusesUnknownId(String name, String id, String title) throws Exception {
		assertEquals(NOT_FOUND + " | " + state(PROFILE, STORED), put(id, validWithTitle(title)) + " | " + state());
	}

	// R42: the absence of the profile is answered before the unknown id and the content.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"valid, 9000000402, Climbing", "absent id, 9000000999, Climbing", "invalid content, 9000000402, ''"})
	void answersUnavailableFirst(String name, String id, String title) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, STORED),
				put(id, validWithTitle(title)) + " | " + state());
	}

	// R42
	@Test
	void refusesInvalidIdBeforeTheProfileCheck() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED), put("abc", VALID) + " | " + state());
	}

	// R42: neither the profile nor the hobby exists, and the body is still answered first.
	@Test
	void refusesUnreadableBodyFirst() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED),
				put(UNKNOWN, "{\"title\":") + " | " + state());
	}

	// R47: right after the PUT, the public read and the admin read both show the new texts in their place.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String status = put(CHESS, VALID).substring(0, 3);

		String cooking = "\"title\":\"Cooking\",\"description\":\"Weekend meals\"}";
		String updated = "\"title\":\"Climbing\",\"description\":\"Indoor and outdoor\"}";
		String reading = "\"title\":\"Reading\",\"description\":\"Mostly novels\"}";
		assertEquals("204 | public: 200 [{" + cooking + ",{" + updated + ",{" + reading + "]"
				+ " | admin: 200 [{\"id\":9000000403," + cooking + ",{\"id\":9000000402," + updated
				+ ",{\"id\":9000000401," + reading + "] | " + state(PROFILE, withChessAs(VALID_TEXTS)),
				status + " | public: " + hobbiesOf(get("/api/home", false)) + " | admin: "
						+ hobbiesOf(get("/api/admin/home", true)) + " | " + state());
	}

	/** The valid body with one text changed or left out. */
	static Stream<Arguments> brokenRules() {
		return Stream.of(
				Arguments.of("title absent", VALID.replace("\"title\":\"Climbing\",", ""), "title", "missing"),
				Arguments.of("title of 81 characters", validWithTitle("x".repeat(81)), "title", "too_long"),
				Arguments.of("description absent", VALID.replace(",\"description\":\"Indoor and outdoor\"", ""),
						"description", "missing"),
				Arguments.of("description of 1001 characters", VALID.replace("Indoor and outdoor", "x".repeat(1001)),
						"description", "too_long"));
	}

	private static String validWithTitle(String title) {
		return VALID.replace("Climbing", title);
	}

	private void insertHobby(int number, String title, String description, int position) {
		jdbcTemplate.update(INSERT_HOBBY, FIRST_TEST_ID + number, title, description, position);
	}

	/** The rows of the three stored hobbies, sorted by id, with the given texts in place of the ones of "Chess". */
	private static List<String> withChessAs(String texts) {
		return List.of("[9000000401, Reading, Mostly novels, 5]", "[9000000402, " + texts + ", 3]",
				"[9000000403, Cooking, Weekend meals, 0]");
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

	/** The status, then the main hobbies of a read, or its whole body when it has none. */
	private static String hobbiesOf(HttpResponse<String> response) {
		String hobbies = response.statusCode() == 200
				? MAPPER.readTree(response.body()).path("mainHobbies").toString() : response.body();
		return response.statusCode() + " " + hobbies;
	}

	private static String state(String profile, List<String> hobbies) {
		return profile + " | " + BUBBLES + " | " + STEPS + " | hobbies: " + hobbies;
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
