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
 * R33 to R38 of slice 11d2, and R47, R48 and R52 for the POST: POST
 * /api/admin/home/hobbies adds one main hobby at the end of the list, or
 * refuses it and changes nothing.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. The rows
 * inserted here have ids above nine billion, far from the ids the database
 * generates, so a row with a smaller id is the created one: it is shown as
 * "new" and comes first.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables, so that a write to another table shows. A
 * step and a hobby share an id. The last step is at position 4, so a hobby
 * placed after the steps instead of the hobbies would be at 5, which no case
 * expects. The bounds 9, 10 and 11 are written out, never read from the
 * production constant.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminHobbyCreateEndpointTest {

	private static final String PATH = "/api/admin/home/hobbies";
	private static final JsonMapper MAPPER = new JsonMapper();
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

	/** The hobbies of every test, sorted by id; the positions do not follow the ids. */
	private static final List<String> STORED = List.of(
			"[9000000401, Reading, Mostly novels, 1]",
			"[9000000402, Chess, Club games, 0]");
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	private static final String BUBBLES = "bubbles: [[131, QUALITY, Rigorous, rigorous, 0]]";
	private static final String STEPS = "steps: [[9000000402, EDUCATION, Developer course, null, null, 2022, null, null, null, 4], [9000000409, EXPERIENCE, Store manager, null, null, 2019, null, null, null, 3]]";

	/** A body the POST accepts, the answer to it after its id, and its row before its position. */
	private static final String VALID = "{\"title\":\"Climbing\",\"description\":\"Indoor and outdoor\"}";
	private static final String VALID_ANSWER = "\"title\":\"Climbing\",\"description\":\"Indoor and outdoor\"}";
	private static final String VALID_ROW = "[new, Climbing, Indoor and outdoor, ";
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
		jdbcTemplate.update(INSERT_STEPS);
		insertHobby(401, "Reading", "Mostly novels", 1);
		insertHobby(402, "Chess", "Club games", 0);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R33: after the two hobbies.
	@Test
	void createsAtTheEnd() throws Exception {
		String outcome = post(VALID);

		assertEquals(created(VALID_ANSWER) + " | " + state(PROFILE, with(VALID_ROW + "2]", STORED)),
				outcome + " | " + state());
	}

	// R33: there may be gaps; the end is after the last position, not at the number of hobbies.
	@Test
	void appendsAfterAGap() throws Exception {
		insertHobby(403, "Cooking", "Weekend meals", 5);

		String outcome = post(VALID);

		assertEquals(created(VALID_ANSWER) + " | " + state(PROFILE, with(VALID_ROW + "6]", STORED,
				"[9000000403, Cooking, Weekend meals, 5]")), outcome + " | " + state());
	}

	// R33: the steps are still there, so their positions must not count.
	@Test
	void createsTheFirst() throws Exception {
		jdbcTemplate.update("DELETE FROM home_hobby");

		String outcome = post(VALID);

		assertEquals(created(VALID_ANSWER) + " | " + state(PROFILE, List.of(VALID_ROW + "0]")),
				outcome + " | " + state());
	}

	// R34: outer spaces, one of them a no-break space, a decomposed accent (e, then
	// U+0301) and a Windows line ending; the answer and the row hold the same texts.
	@Test
	void storesNormalizedTexts() throws Exception {
		String outcome = post("{\"title\":\"\u00a0 Randonne\u0301e \",\"description\":\" One\\r\\nTwo \"}");

		assertEquals(created("\"title\":\"Randonn\u00e9e\",\"description\":\"One\\nTwo\"}") + " | "
				+ state(PROFILE, with("[new, Randonn\u00e9e, One\nTwo, 2]", STORED)), outcome + " | " + state());
	}

	// R35: the field and the rule in the answer, never the value.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("brokenRules")
	void refusesBrokenRule(String name, String body, String field, String rule) throws Exception {
		assertEquals(invalidContent(field, rule) + " | " + state(PROFILE, STORED), post(body) + " | " + state());
	}

	// R36: both texts of the first stored hobby.
	@Test
	void acceptsTheSameHobbyTwice() throws Exception {
		String outcome = post("{\"title\":\"Reading\",\"description\":\"Mostly novels\"}");

		assertEquals(created("\"title\":\"Reading\",\"description\":\"Mostly novels\"}") + " | "
				+ state(PROFILE, with("[new, Reading, Mostly novels, 2]", STORED)), outcome + " | " + state());
	}

	// R37: with 9 hobbies the tenth is accepted; 11 cannot come from the
	// application, but a list that holds too many must not accept one more.
	@ParameterizedTest(name = "[{index}] {0} hobbies")
	@CsvSource({"9, true", "10, false", "11, false"})
	void respectsTheLimit(int count, boolean accepted) throws Exception {
		List<String> before = replaceHobbiesBy(count);

		String outcome = post(VALID);

		assertEquals(accepted
				? created(VALID_ANSWER) + " | " + state(PROFILE, with(VALID_ROW + "9]", before))
				: LIMIT_REACHED + " | " + state(PROFILE, before), outcome + " | " + state());
	}

	// R38: the content is checked before the limit.
	@Test
	void brokenRuleInAFullTable() throws Exception {
		List<String> full = replaceHobbiesBy(10);

		assertEquals(invalidContent("title", "blank") + " | " + state(PROFILE, full),
				post(VALID.replace("Climbing", "  ")) + " | " + state());
	}

	// R38: the absence of the profile is answered before the content and the limit.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"valid, Climbing, 1", "invalid content, '', 1", "full table, Climbing, 10"})
	void answersUnavailableFirst(String name, String title, int count) throws Exception {
		List<String> before = replaceHobbiesBy(count);
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, before),
				post(VALID.replace("Climbing", title)) + " | " + state());
	}

	// R38: an unreadable body is answered before the absence of the profile.
	@Test
	void refusesUnreadableBodyFirst() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED), post("{\"title\":") + " | " + state());
	}

	// R47: right after the POST, the public read and the admin read both show the hobby in its place.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String status = post(VALID).substring(0, 3);

		String chess = "\"title\":\"Chess\",\"description\":\"Club games\"}";
		String reading = "\"title\":\"Reading\",\"description\":\"Mostly novels\"}";
		assertEquals("201 | public: 200 [{" + chess + ",{" + reading + ",{" + VALID_ANSWER + "]"
				+ " | admin: 200 [{\"id\":9000000402," + chess + ",{\"id\":9000000401," + reading + ",{\"id\":"
				+ createdId() + "," + VALID_ANSWER + "] | " + state(PROFILE, with(VALID_ROW + "2]", STORED)),
				status + " | public: " + hobbiesOf(get("/api/home", false)) + " | admin: "
						+ hobbiesOf(get("/api/admin/home", true)) + " | " + state());
	}

	/** The valid body with one value changed or left out. */
	static Stream<Arguments> brokenRules() {
		return Stream.of(
				Arguments.of("title absent", VALID.replace("\"title\":\"Climbing\",", ""), "title", "missing"),
				Arguments.of("title blank", VALID.replace("Climbing", "  "), "title", "blank"),
				Arguments.of("title of 81 characters", VALID.replace("Climbing", "x".repeat(81)), "title", "too_long"),
				Arguments.of("title on two lines", VALID.replace("Climbing", "Clim\\nbing"), "title", "line_break"),
				Arguments.of("description absent", VALID.replace(",\"description\":\"Indoor and outdoor\"", ""),
						"description", "missing"),
				Arguments.of("description blank", VALID.replace("Indoor and outdoor", "  "), "description", "blank"),
				Arguments.of("description of 1001 characters", VALID.replace("Indoor and outdoor", "x".repeat(1001)),
						"description", "too_long"));
	}

	private void insertHobby(int number, String title, String description, int position) {
		jdbcTemplate.update(INSERT_HOBBY, FIRST_TEST_ID + number, title, description, position);
	}

	/** Puts this number of hobbies in place of the stored ones, and returns the rows of the whole table. */
	private List<String> replaceHobbiesBy(int count) {
		jdbcTemplate.update("DELETE FROM home_hobby");
		IntStream.range(0, count).forEach(index -> insertHobby(501 + index, "Hobby " + index, "Text " + index, index));
		return IntStream.range(0, count).mapToObj(index -> "[" + (FIRST_TEST_ID + 501 + index) + ", Hobby " + index
				+ ", Text " + index + ", " + index + "]").toList();
	}

	/** The new row, which has the smallest id, then the rows present before, then the ones of the test. */
	private static List<String> with(String created, List<String> stored, String... others) {
		List<String> rows = new ArrayList<>(List.of(created));
		rows.addAll(stored);
		rows.addAll(List.of(others));
		return rows;
	}

	/** The answer to an accepted POST: the id read back from the table, then the two texts. */
	private String created(String valuesAfterId) {
		return "201 | application/json | {\"id\":" + createdId() + "," + valuesAfterId;
	}

	/** The id of the only row that this class did not insert, or what was found instead. */
	private String createdId() {
		List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM home_hobby WHERE id < ?", Long.class,
				FIRST_TEST_ID);
		return ids.size() == 1 ? ids.getFirst().toString() : "created rows: " + ids;
	}

	private static String invalidContent(String field, String rule) {
		return "400 | application/json | {\"error\":\"invalid_content\",\"field\":\"hobby." + field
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

	/** The status, then the main hobbies of a read, or its whole body when it has none. */
	private static String hobbiesOf(HttpResponse<String> response) {
		String hobbies = response.statusCode() == 200
				? MAPPER.readTree(response.body()).path("mainHobbies").toString() : response.body();
		return response.statusCode() + " " + hobbies;
	}

	private static String state(String profile, List<String> hobbies) {
		return profile + " | " + BUBBLES + " | " + STEPS + " | hobbies: " + hobbies;
	}

	/** The rows of the four tables, the id of a created hobby shown as "new". */
	private String state() {
		List<List<Object>> hobbies = rows(SELECT_HOBBIES);
		hobbies.stream().filter(hobby -> (Long) hobby.getFirst() < FIRST_TEST_ID).forEach(hobby -> hobby.set(0, "new"));
		return "profile: " + rows(SELECT_PROFILE) + " | bubbles: " + rows(SELECT_BUBBLES) + " | steps: "
				+ rows(SELECT_STEPS) + " | hobbies: " + hobbies;
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private List<List<Object>> rows(String sql) {
		return jdbcTemplate.queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values())).toList();
	}

}
