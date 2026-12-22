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
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R80 to R82 of slice 11d, and R83 and R84 for the order: PUT
 * /api/admin/home/bubbles/groups/{group}/order gives the bubbles of one group
 * the positions 0 to n-1, in the order of the ids sent, or refuses and changes
 * nothing. The list must be the whole group: a list made from an outdated page
 * is refused with stale_order.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. TOOL is stored
 * as Git, Maven, Docker, which is not the order of the ids; QUALITY has gaps,
 * LANGUAGE has one bubble and FRAMEWORK has none.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminBubbleOrderEndpointTest {

	private static final String PATH = "/api/admin/home/bubbles/groups/";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final long FIRST_TEST_ID = 9_000_000_000L;
	/** Maven, Docker, Git: neither the stored order, nor its reverse, nor an order of the ids. */
	private static final String NEW_ORDER = "{\"ids\":[9000000102,9000000104,9000000103]}";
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

	private static final List<String> QUALITY_ROWS = List.of("9000000101 QUALITY 2 Rigorous rigorous",
			"9000000105 QUALITY 5 Curious curious", "9000000107 QUALITY 9 Patient patient");
	private static final List<String> TOOL_ROWS = List.of("9000000102 TOOL 1 Maven maven",
			"9000000103 TOOL 0 Git git", "9000000104 TOOL 2 Docker docker");
	private static final List<String> LANGUAGE_ROWS = List.of("9000000106 LANGUAGE 4 Java java");
	private static final List<String> NEW_TOOL_ROWS = List.of("9000000102 TOOL 0 Maven maven",
			"9000000103 TOOL 2 Git git", "9000000104 TOOL 1 Docker docker");
	private static final List<String> STORED = rowsOf(QUALITY_ROWS, TOOL_ROWS, LANGUAGE_ROWS);
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	private static final String OTHERS = "steps: [[231, EDUCATION, Developer course, Campus, Eight months, 2022, 10, 2023, 6, 0]] | hobbies: [[331, Reading, Mostly novels, 0]]";
	private static final String ORDERED = "204 | none | ";
	private static final String INVALID_REQUEST = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String UNAVAILABLE = "503 | application/json | {\"error\":\"profile_unavailable\"}";
	private static final String STALE = "409 | application/json | {\"error\":\"stale_order\"}";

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
		insertBubble(101, "QUALITY", "Rigorous", "rigorous", 2);
		insertBubble(102, "TOOL", "Maven", "maven", 1);
		insertBubble(103, "TOOL", "Git", "git", 0);
		insertBubble(104, "TOOL", "Docker", "docker", 2);
		insertBubble(105, "QUALITY", "Curious", "curious", 5);
		insertBubble(106, "LANGUAGE", "Java", "java", 4);
		insertBubble(107, "QUALITY", "Patient", "patient", 9);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R80: 0 to n-1 in the order of the list, and the other groups keep their positions, gaps included.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("newOrders")
	void ordersTheGroup(String name, String group, String body, List<String> expected) throws Exception {
		assertEquals(ORDERED + " | " + state(PROFILE, expected), order(group, body) + " | " + state());
	}

	// R80: the order already stored is accepted; it only closes the gaps.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("sameOrders")
	void keepsTheSameOrder(String name, String group, String body, List<String> expected) throws Exception {
		assertEquals(ORDERED + " | " + state(PROFILE, expected), order(group, body) + " | " + state());
	}

	// R80: no bubble to order, and none is missing from the list.
	@Test
	void acceptsAnEmptyListForAnEmptyGroup() throws Exception {
		assertEquals(ORDERED + " | " + state(PROFILE, STORED), order("FRAMEWORK", "{\"ids\":[]}") + " | " + state());
	}

	// R81: a list that is not exactly the group. The known ids come in a new order, so a partial write is seen.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("staleLists")
	void refusesStaleList(String name, String group, String body) throws Exception {
		assertEquals(STALE + " | " + state(PROFILE, STORED), order(group, body) + " | " + state());
	}

	// R82: one defect per body; without it, each would be the accepted NEW_ORDER.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("malformedLists")
	void refusesMalformedList(String name, String body) throws Exception {
		assertEquals(INVALID_REQUEST + " | " + state(PROFILE, STORED), order("TOOL", body) + " | " + state());
	}

	// R82: only the exact code is a group, here with a list that is right for TOOL.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"lower case, tool", "unknown, COOKING", "space after, TOOL%20", "ordinal, 3"})
	void refusesInvalidGroup(String name, String group) throws Exception {
		assertEquals(INVALID_REQUEST + " | " + state(PROFILE, STORED), order(group, NEW_ORDER) + " | " + state());
	}

	// R82: the body is answered before the absence of the profile.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("malformedListsWithoutProfile")
	void refusesMalformedBeforeTheProfileCheck(String name, String body) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED), order("TOOL", body) + " | " + state());
	}

	// R82
	@Test
	void refusesInvalidGroupBeforeTheProfileCheck() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED), order("tool", NEW_ORDER) + " | " + state());
	}

	// R82: the absence of the profile is answered before the outdated list.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("readableLists")
	void answersUnavailableBeforeStale(String name, String body) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, STORED), order("TOOL", body) + " | " + state());
	}

	// R83: right after the PUT, the public read and the admin read both show the new order.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String answer = order("TOOL", NEW_ORDER);

		assertEquals(ORDERED + " | public: 200 [{\"group\":\"QUALITY\",\"labels\":[\"Rigorous\",\"Curious\",\"Patient\"]},{\"group\":\"OTHER_HOBBY\",\"labels\":[]},{\"group\":\"LANGUAGE\",\"labels\":[\"Java\"]},{\"group\":\"FRAMEWORK\",\"labels\":[]},{\"group\":\"TOOL\",\"labels\":[\"Maven\",\"Docker\",\"Git\"]}]"
				+ " | admin: 200 [{\"group\":\"QUALITY\",\"bubbles\":[{\"id\":9000000101,\"label\":\"Rigorous\"},{\"id\":9000000105,\"label\":\"Curious\"},{\"id\":9000000107,\"label\":\"Patient\"}]},{\"group\":\"OTHER_HOBBY\",\"bubbles\":[]},{\"group\":\"LANGUAGE\",\"bubbles\":[{\"id\":9000000106,\"label\":\"Java\"}]},{\"group\":\"FRAMEWORK\",\"bubbles\":[]},{\"group\":\"TOOL\",\"bubbles\":[{\"id\":9000000102,\"label\":\"Maven\"},{\"id\":9000000104,\"label\":\"Docker\"},{\"id\":9000000103,\"label\":\"Git\"}]}]"
				+ " | " + state(PROFILE, rowsOf(QUALITY_ROWS, NEW_TOOL_ROWS, LANGUAGE_ROWS)),
				answer + " | public: " + bubbleGroupsOf(get("/api/home", false)) + " | admin: "
						+ bubbleGroupsOf(get("/api/admin/home", true)) + " | " + state());
	}

	static Stream<Arguments> newOrders() {
		return Stream.of(
				Arguments.of("stored order unlike the ids", "TOOL", NEW_ORDER,
						rowsOf(QUALITY_ROWS, NEW_TOOL_ROWS, LANGUAGE_ROWS)),
				Arguments.of("group with gaps", "QUALITY", "{\"ids\":[9000000107,9000000101,9000000105]}",
						rowsOf(List.of("9000000101 QUALITY 1 Rigorous rigorous", "9000000105 QUALITY 2 Curious curious",
								"9000000107 QUALITY 0 Patient patient"), TOOL_ROWS, LANGUAGE_ROWS)),
				Arguments.of("only one bubble", "LANGUAGE", "{\"ids\":[9000000106]}",
						rowsOf(QUALITY_ROWS, TOOL_ROWS, List.of("9000000106 LANGUAGE 0 Java java"))));
	}

	static Stream<Arguments> sameOrders() {
		return Stream.of(
				Arguments.of("without gaps", "TOOL", "{\"ids\":[9000000103,9000000102,9000000104]}", STORED),
				Arguments.of("with gaps", "QUALITY", "{\"ids\":[9000000101,9000000105,9000000107]}",
						rowsOf(List.of("9000000101 QUALITY 0 Rigorous rigorous", "9000000105 QUALITY 1 Curious curious",
								"9000000107 QUALITY 2 Patient patient"), TOOL_ROWS, LANGUAGE_ROWS)));
	}

	static Stream<Arguments> staleLists() {
		return Stream.of(
				Arguments.of("unknown id in place of one", "TOOL", "{\"ids\":[9000000102,9000000104,9000000999]}"),
				Arguments.of("unknown id added", "TOOL", "{\"ids\":[9000000102,9000000104,9000000103,9000000999]}"),
				Arguments.of("one missing", "TOOL", "{\"ids\":[9000000102,9000000104]}"),
				Arguments.of("other group in place of one", "TOOL", "{\"ids\":[9000000102,9000000104,9000000101]}"),
				Arguments.of("other group added", "TOOL", "{\"ids\":[9000000102,9000000104,9000000103,9000000101]}"),
				Arguments.of("empty list", "TOOL", "{\"ids\":[]}"),
				Arguments.of("list for an empty group", "FRAMEWORK", NEW_ORDER));
	}

	static Stream<Arguments> malformedLists() {
		return Stream.of(
				Arguments.of("absent", "{}"),
				Arguments.of("null", "{\"ids\":null}"),
				Arguments.of("null element", "{\"ids\":[9000000102,null,9000000104,9000000103]}"),
				Arguments.of("text", "{\"ids\":[\"9000000102\",9000000104,9000000103]}"),
				Arguments.of("decimal", "{\"ids\":[9000000102.5,9000000104,9000000103]}"),
				Arguments.of("zero", "{\"ids\":[9000000102,9000000104,9000000103,0]}"),
				Arguments.of("negative", "{\"ids\":[9000000102,9000000104,9000000103,-1]}"),
				Arguments.of("twice the same", "{\"ids\":[9000000102,9000000104,9000000103,9000000103]}"),
				Arguments.of("unreadable", "{\"ids\":[9000000102,9000000104,9000000103"));
	}

	static Stream<Arguments> malformedListsWithoutProfile() {
		return Stream.of(
				Arguments.of("absent", "{}"),
				Arguments.of("twice the same", "{\"ids\":[9000000102,9000000104,9000000103,9000000103]}"),
				Arguments.of("unreadable", "{\"ids\":[9000000102,9000000104,9000000103"));
	}

	static Stream<Arguments> readableLists() {
		return Stream.of(Arguments.of("whole group", NEW_ORDER),
				Arguments.of("one missing", "{\"ids\":[9000000102,9000000104]}"));
	}

	private void insertBubble(int number, String group, String label, String labelKey, int position) {
		jdbcTemplate.update(INSERT_BUBBLE, FIRST_TEST_ID + number, group, label, labelKey, position);
	}

	/** The rows of the three groups that hold bubbles, sorted by id, as they are read back. */
	private static List<String> rowsOf(List<String> quality, List<String> tool, List<String> language) {
		return Stream.of(quality, tool, language).flatMap(List::stream).sorted().toList();
	}

	private String order(String group, String body) throws IOException, InterruptedException {
		HttpResponse<String> response =
				AdminHttp.putJson(port, PATH + group + "/order", body, TestJwts.valid(), csrfToken);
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

	/** The rows of the four tables. */
	private String state() {
		List<String> bubbles = jdbcTemplate.query(SELECT_BUBBLES, (row, index) ->
				row.getString("id") + " " + row.getString("bubble_group") + " " + row.getInt("position") + " "
						+ row.getString("label") + " " + row.getString("label_key"));
		return "profile: " + rows(SELECT_PROFILE) + " | bubbles: " + bubbles + " | steps: " + rows(SELECT_STEPS)
				+ " | hobbies: " + rows(SELECT_HOBBIES);
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private List<List<Object>> rows(String sql) {
		return jdbcTemplate.queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values())).toList();
	}

}
