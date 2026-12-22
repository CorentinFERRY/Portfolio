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
 * R66 to R71 of slice 11d, and R83 and R84 for the POST: POST
 * /api/admin/home/bubbles adds one bubble at the end of its group, or refuses
 * it and changes nothing.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. The rows
 * inserted here have ids above nine billion, far from the ids the database
 * generates, so a row with a smaller id is the created one: it is shown as
 * "new" and comes first.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables. The bounds 19, 20 and 21 are written out,
 * never read from the production constant.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminBubbleCreateEndpointTest {

	private static final String PATH = "/api/admin/home/bubbles";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final long FIRST_TEST_ID = 9_000_000_000L;
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (?, ?, ?, ?, ?)";
	private static final String INSERT_STEP = "INSERT INTO home_step (id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position) VALUES (231, 'EDUCATION', 'Developer course', 'Campus', 'Eight months', 2022, 10, 2023, 6, 0)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (331, 'Reading', 'Mostly novels', 0)";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final String SELECT_BUBBLES =
			"SELECT id, bubble_group, position, label, label_key FROM home_bubble ORDER BY id";
	private static final String SELECT_STEPS = "SELECT id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position FROM home_step ORDER BY id";
	private static final String SELECT_HOBBIES = "SELECT id, title, description, position FROM home_hobby ORDER BY id";

	/** The bubbles of every test, sorted by id; in TOOL the positions do not follow the ids. */
	private static final List<String> STORED = List.of("9000000101 QUALITY 0 Rigorous rigorous",
			"9000000102 TOOL 1 Maven maven", "9000000103 TOOL 0 Git git");
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	private static final String OTHERS = "steps: [[231, EDUCATION, Developer course, Campus, Eight months, 2022, 10, 2023, 6, 0]] | hobbies: [[331, Reading, Mostly novels, 0]]";
	private static final String INVALID_REQUEST = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String UNAVAILABLE = "503 | application/json | {\"error\":\"profile_unavailable\"}";
	private static final String DUPLICATE = "409 | application/json | {\"error\":\"duplicate_bubble\"}";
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
		jdbcTemplate.update(INSERT_STEP);
		jdbcTemplate.update(INSERT_HOBBY);
		insertBubble(101, "QUALITY", "Rigorous", "rigorous", 0);
		insertBubble(102, "TOOL", "Maven", "maven", 1);
		insertBubble(103, "TOOL", "Git", "git", 0);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R66: after the two bubbles of the group, whatever the other groups hold.
	@Test
	void createsAtTheEnd() throws Exception {
		String outcome = post("{\"group\":\"TOOL\",\"label\":\"Docker\"}");

		assertEquals(created("Docker") + " | " + state(PROFILE, with("new TOOL 2 Docker docker", STORED)),
				outcome + " | " + state());
	}

	// R66: a group may have gaps; the end is after the last position, not at the number of bubbles.
	@Test
	void appendsAfterAGap() throws Exception {
		insertBubble(201, "LANGUAGE", "Java", "java", 4);
		insertBubble(202, "LANGUAGE", "SQL", "sql", 0);

		String outcome = post("{\"group\":\"LANGUAGE\",\"label\":\"Python\"}");

		assertEquals(created("Python") + " | " + state(PROFILE, with("new LANGUAGE 5 Python python", STORED,
				"9000000201 LANGUAGE 4 Java java", "9000000202 LANGUAGE 0 SQL sql")), outcome + " | " + state());
	}

	@Test
	void createsTheFirst() throws Exception {
		String outcome = post("{\"group\":\"FRAMEWORK\",\"label\":\"Vue\"}");

		assertEquals(created("Vue") + " | " + state(PROFILE, with("new FRAMEWORK 0 Vue vue", STORED)),
				outcome + " | " + state());
	}

	// R67: outer spaces, one of them a no-break space, and a decomposed accent (e, then U+0301).
	@Test
	void storesNormalizedLabel() throws Exception {
		String outcome = post("{\"group\":\"OTHER_HOBBY\",\"label\":\"\u00a0 Randonne\u0301e \"}");

		assertEquals(created("Randonn\u00e9e") + " | "
				+ state(PROFILE, with("new OTHER_HOBBY 0 Randonn\u00e9e randonn\u00e9e", STORED)),
				outcome + " | " + state());
	}

	// R68: the field and the rule in the answer, never the value; a missing group included.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("brokenRules")
	void refusesBrokenRule(String name, String body, String field, String rule) throws Exception {
		assertEquals(invalidContent(field, rule) + " | " + state(PROFILE, STORED), post(body) + " | " + state());
	}

	// R69
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"Git", "GIT"})
	void refusesDuplicate(String label) throws Exception {
		assertEquals(DUPLICATE + " | " + state(PROFILE, STORED),
				post("{\"group\":\"TOOL\",\"label\":\"" + label + "\"}") + " | " + state());
	}

	// R69 and R71: the duplicate is answered before the limit.
	@Test
	void duplicateInAFullGroupIsADuplicate() throws Exception {
		List<String> full = insertFrameworks(20);

		assertEquals(DUPLICATE + " | " + state(PROFILE, full),
				post("{\"group\":\"FRAMEWORK\",\"label\":\"LABEL 7\"}") + " | " + state());
	}

	@Test
	void acceptsTheSameLabelInAnotherGroup() throws Exception {
		String outcome = post("{\"group\":\"FRAMEWORK\",\"label\":\"Git\"}");

		assertEquals(created("Git") + " | " + state(PROFILE, with("new FRAMEWORK 0 Git git", STORED)),
				outcome + " | " + state());
	}

	// R70: with 19 bubbles the twentieth is accepted; 21 cannot come from the
	// application, but a group that holds too many must not accept one more.
	@ParameterizedTest(name = "[{index}] {0} bubbles")
	@CsvSource({"19, true", "20, false", "21, false"})
	void respectsTheLimit(int count, boolean accepted) throws Exception {
		List<String> before = insertFrameworks(count);

		String outcome = post("{\"group\":\"FRAMEWORK\",\"label\":\"Vue\"}");

		assertEquals(accepted
				? created("Vue") + " | " + state(PROFILE, with("new FRAMEWORK 19 Vue vue", before))
				: LIMIT_REACHED + " | " + state(PROFILE, before), outcome + " | " + state());
	}

	@Test
	void fullGroupDoesNotBlockTheOthers() throws Exception {
		List<String> before = insertFrameworks(20);

		String outcome = post("{\"group\":\"TOOL\",\"label\":\"Docker\"}");

		assertEquals(created("Docker") + " | " + state(PROFILE, with("new TOOL 2 Docker docker", before)),
				outcome + " | " + state());
	}

	// R71: the content is checked before the limit.
	@Test
	void brokenRuleInAFullGroupIsABrokenRule() throws Exception {
		List<String> full = insertFrameworks(20);

		assertEquals(invalidContent("label", "blank") + " | " + state(PROFILE, full),
				post("{\"group\":\"FRAMEWORK\",\"label\":\"  \"}") + " | " + state());
	}

	// R71: the absence of the profile is answered before the content and the duplicate.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"valid, Docker", "invalid content, ''", "duplicate, Git"})
	void answersUnavailableFirst(String name, String label) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, STORED),
				post("{\"group\":\"TOOL\",\"label\":\"" + label + "\"}") + " | " + state());
	}

	// R71: an unreadable body is answered before the absence of the profile.
	@Test
	void refusesUnreadableBodyBeforeTheProfileCheck() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED),
				post("{\"group\":\"TOOL\",\"label\":") + " | " + state());
	}

	// R83: right after the POST, the public read and the admin read both show the bubble in its place.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String status = post("{\"group\":\"TOOL\",\"label\":\"Docker\"}").substring(0, 3);

		assertEquals("201 | public: 200 [{\"group\":\"QUALITY\",\"labels\":[\"Rigorous\"]},{\"group\":\"OTHER_HOBBY\",\"labels\":[]},{\"group\":\"LANGUAGE\",\"labels\":[]},{\"group\":\"FRAMEWORK\",\"labels\":[]},{\"group\":\"TOOL\",\"labels\":[\"Git\",\"Maven\",\"Docker\"]}]"
				+ " | admin: 200 [{\"group\":\"QUALITY\",\"bubbles\":[{\"id\":9000000101,\"label\":\"Rigorous\"}]},{\"group\":\"OTHER_HOBBY\",\"bubbles\":[]},{\"group\":\"LANGUAGE\",\"bubbles\":[]},{\"group\":\"FRAMEWORK\",\"bubbles\":[]},{\"group\":\"TOOL\",\"bubbles\":[{\"id\":9000000103,\"label\":\"Git\"},{\"id\":9000000102,\"label\":\"Maven\"},{\"id\":"
				+ createdId() + ",\"label\":\"Docker\"}]}]",
				status + " | public: " + bubbleGroupsOf(get("/api/home", false)) + " | admin: "
						+ bubbleGroupsOf(get("/api/admin/home", true)));
	}

	static Stream<Arguments> brokenRules() {
		return Stream.of(
				Arguments.of("group absent", "{\"label\":\"Docker\"}", "group", "missing"),
				Arguments.of("group null", "{\"group\":null,\"label\":\"Docker\"}", "group", "missing"),
				Arguments.of("label absent", "{\"group\":\"TOOL\"}", "label", "missing"),
				Arguments.of("label null", "{\"group\":\"TOOL\",\"label\":null}", "label", "missing"),
				Arguments.of("label blank", "{\"group\":\"TOOL\",\"label\":\"  \"}", "label", "blank"),
				Arguments.of("label of 41 characters", "{\"group\":\"TOOL\",\"label\":\"" + "x".repeat(41) + "\"}",
						"label", "too_long"),
				Arguments.of("label on two lines", "{\"group\":\"TOOL\",\"label\":\"Do\\ncker\"}", "label",
						"line_break"));
	}

	private void insertBubble(int number, String group, String label, String labelKey, int position) {
		jdbcTemplate.update(INSERT_BUBBLE, FIRST_TEST_ID + number, group, label, labelKey, position);
	}

	/** Fills FRAMEWORK, empty until then, and returns the rows of the whole table. */
	private List<String> insertFrameworks(int count) {
		IntStream.range(0, count).forEach(index -> insertBubble(301 + index, "FRAMEWORK", "Label " + index,
				"label " + index, index));
		List<String> rows = new ArrayList<>(STORED);
		IntStream.range(0, count).forEach(index -> rows.add(
				(FIRST_TEST_ID + 301 + index) + " FRAMEWORK " + index + " Label " + index + " label " + index));
		return rows;
	}

	/** The new row, which has the smallest id, then the rows present before, then the ones of the test. */
	private static List<String> with(String created, List<String> stored, String... others) {
		List<String> rows = new ArrayList<>(List.of(created));
		rows.addAll(stored);
		rows.addAll(List.of(others));
		return rows;
	}

	/** The answer to an accepted POST, with the id read back from the table and nothing else than the label. */
	private String created(String label) {
		return "201 | application/json | {\"id\":" + createdId() + ",\"label\":\"" + label + "\"}";
	}

	/** The id of the only row that this class did not insert, or what was found instead. */
	private String createdId() {
		List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM home_bubble WHERE id < ?", Long.class,
				FIRST_TEST_ID);
		return ids.size() == 1 ? ids.getFirst().toString() : "created rows: " + ids;
	}

	private static String invalidContent(String field, String rule) {
		return "400 | application/json | {\"error\":\"invalid_content\",\"field\":\"bubble." + field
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

	/** The status, then the bubble groups of a read, or its whole body when it has none. */
	private static String bubbleGroupsOf(HttpResponse<String> response) {
		String groups = response.statusCode() == 200
				? MAPPER.readTree(response.body()).path("bubbleGroups").toString() : response.body();
		return response.statusCode() + " " + groups;
	}

	private static String state(String profile, List<String> bubbles) {
		return profile + " | bubbles: " + bubbles + " | " + OTHERS;
	}

	/** The rows of the four tables, the id of a created bubble shown as "new". */
	private String state() {
		List<String> bubbles = jdbcTemplate.query(SELECT_BUBBLES, (row, index) ->
				(row.getLong("id") < FIRST_TEST_ID ? "new" : row.getString("id")) + " " + row.getString("bubble_group")
						+ " " + row.getInt("position") + " " + row.getString("label") + " " + row.getString("label_key"));
		return "profile: " + rows(SELECT_PROFILE) + " | bubbles: " + bubbles + " | steps: " + rows(SELECT_STEPS)
				+ " | hobbies: " + rows(SELECT_HOBBIES);
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private List<List<Object>> rows(String sql) {
		return jdbcTemplate.queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values())).toList();
	}

}
