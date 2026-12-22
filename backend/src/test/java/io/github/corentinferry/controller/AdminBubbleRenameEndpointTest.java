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
 * R72 to R77 of slice 11d, and R83 and R84 for the rename: PUT
 * /api/admin/home/bubbles/{id} replaces the label of one bubble, which keeps
 * its id, its group and its place, or refuses it and changes nothing.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. The renamed
 * bubble, "Maven", is neither the first nor the last of its group, and the
 * positions follow neither the ids nor each other, so a bubble that moved is
 * always seen.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminBubbleRenameEndpointTest {

	private static final String PATH = "/api/admin/home/bubbles/";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final String MAVEN = "9000000102";
	private static final String UNKNOWN = "9000000999";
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

	private static final String QUALITY_ROW = "9000000101 QUALITY 0 Rigorous rigorous";
	private static final String MAVEN_ROW = "9000000102 TOOL 3 Maven maven";
	private static final String GIT_ROW = "9000000103 TOOL 0 Git git";
	private static final String DOCKER_ROW = "9000000104 TOOL 5 Docker docker";
	private static final List<String> STORED = withMavenAs(MAVEN_ROW);
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	private static final String OTHERS = "steps: [[231, EDUCATION, Developer course, Campus, Eight months, 2022, 10, 2023, 6, 0]] | hobbies: [[331, Reading, Mostly novels, 0]]";
	private static final String RENAMED = "204 | none | ";
	private static final String INVALID_REQUEST = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String UNAVAILABLE = "503 | application/json | {\"error\":\"profile_unavailable\"}";
	private static final String NOT_FOUND = "404 | application/json | {\"error\":\"bubble_not_found\"}";
	private static final String DUPLICATE = "409 | application/json | {\"error\":\"duplicate_bubble\"}";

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
		insertBubble(102, "TOOL", "Maven", "maven", 3);
		insertBubble(103, "TOOL", "Git", "git", 0);
		insertBubble(104, "TOOL", "Docker", "docker", 5);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R72: the label and its key only.
	@Test
	void renamesInPlace() throws Exception {
		assertEquals(RENAMED + " | " + state(PROFILE, withMavenAs("9000000102 TOOL 3 Gradle gradle")),
				rename(MAVEN, "Gradle") + " | " + state());
	}

	// R72: outer spaces, one of them a no-break space, and a decomposed accent (E, then U+0301).
	@Test
	void storesNormalizedLabel() throws Exception {
		assertEquals(RENAMED + " | " + state(PROFILE, withMavenAs("9000000102 TOOL 3 \u00c9diteur \u00e9diteur")),
				rename(MAVEN, "\u00a0 E\u0301diteur ") + " | " + state());
	}

	// R72: a rename adds no bubble, so the limit of 20 does not apply.
	@Test
	void renamesInAFullGroup() throws Exception {
		List<String> expected = new ArrayList<>(STORED);
		for (int index = 0; index < 20; index++) {
			insertBubble(301 + index, "FRAMEWORK", "Label " + index, "label " + index, index);
			String label = index == 10 ? "Vue vue" : "Label " + index + " label " + index;
			expected.add((FIRST_TEST_ID + 301 + index) + " FRAMEWORK " + index + " " + label);
		}

		assertEquals(RENAMED + " | " + state(PROFILE, expected), rename("9000000311", "Vue") + " | " + state());
	}

	// R73: the key does not change, and the bubble is not its own duplicate.
	@Test
	void acceptsACaseChangeOfItsOwnLabel() throws Exception {
		assertEquals(RENAMED + " | " + state(PROFILE, withMavenAs("9000000102 TOOL 3 MAVEN maven")),
				rename(MAVEN, "MAVEN") + " | " + state());
	}

	// R73
	@Test
	void acceptsTheSameLabel() throws Exception {
		assertEquals(RENAMED + " | " + state(PROFILE, STORED), rename(MAVEN, "Maven") + " | " + state());
	}

	// R74: a bubble placed before, and one placed after.
	@ParameterizedTest(name = "[{index}] {0}")
	@ValueSource(strings = {"Git", "DOCKER"})
	void refusesDuplicateOfAnother(String label) throws Exception {
		assertEquals(DUPLICATE + " | " + state(PROFILE, STORED), rename(MAVEN, label) + " | " + state());
	}

	// R74
	@Test
	void acceptsALabelOfAnotherGroup() throws Exception {
		assertEquals(RENAMED + " | " + state(PROFILE, withMavenAs("9000000102 TOOL 3 Rigorous rigorous")),
				rename(MAVEN, "Rigorous") + " | " + state());
	}

	// R75: the field and the rule in the answer, never the value.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("brokenRules")
	void refusesBrokenRule(String name, String body, String rule) throws Exception {
		assertEquals("400 | application/json | {\"error\":\"invalid_content\",\"field\":\"bubble.label\",\"rule\":\""
				+ rule + "\"} | " + state(PROFILE, STORED), put(MAVEN, body) + " | " + state());
	}

	// R76: only the exact writing of a positive long is an id; the last value has 20 digits.
	@ParameterizedTest(name = "[{index}] {0}")
	@ValueSource(strings = {"0", "007", "-1", "+1", "abc", "1.5", "9223372036854775808", "10000000000000000000"})
	void refusesInvalidId(String id) throws Exception {
		assertEquals(INVALID_REQUEST + " | " + state(PROFILE, STORED), rename(id, "Gradle") + " | " + state());
	}

	// R76, and R77 for the third case: the id is looked up before the content is checked.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"absent, 9000000999, Gradle", "largest long, 9223372036854775807, Gradle",
			"absent and invalid content, 9000000999, ''"})
	void refusesUnknownId(String name, String id, String label) throws Exception {
		assertEquals(NOT_FOUND + " | " + state(PROFILE, STORED), rename(id, label) + " | " + state());
	}

	// R77: the absence of the profile is answered before the unknown id, the content and the duplicate.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"valid, 9000000102, Gradle", "absent id, 9000000999, Gradle", "invalid content, 9000000102, ''",
			"duplicate, 9000000102, Git"})
	void answersUnavailableFirst(String name, String id, String label) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, STORED), rename(id, label) + " | " + state());
	}

	// R77
	@Test
	void refusesInvalidIdBeforeTheProfileCheck() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED), rename("abc", "Gradle") + " | " + state());
	}

	// R77: neither the profile nor the bubble exists, and the body is still answered first.
	@Test
	void refusesUnreadableBodyFirst() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED),
				put(UNKNOWN, "{\"label\":") + " | " + state());
	}

	// R83: right after the PUT, the public read and the admin read both show the new label in its place.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String status = rename(MAVEN, "Gradle").substring(0, 3);

		assertEquals("204 | public: 200 [{\"group\":\"QUALITY\",\"labels\":[\"Rigorous\"]},{\"group\":\"OTHER_HOBBY\",\"labels\":[]},{\"group\":\"LANGUAGE\",\"labels\":[]},{\"group\":\"FRAMEWORK\",\"labels\":[]},{\"group\":\"TOOL\",\"labels\":[\"Git\",\"Gradle\",\"Docker\"]}]"
				+ " | admin: 200 [{\"group\":\"QUALITY\",\"bubbles\":[{\"id\":9000000101,\"label\":\"Rigorous\"}]},{\"group\":\"OTHER_HOBBY\",\"bubbles\":[]},{\"group\":\"LANGUAGE\",\"bubbles\":[]},{\"group\":\"FRAMEWORK\",\"bubbles\":[]},{\"group\":\"TOOL\",\"bubbles\":[{\"id\":9000000103,\"label\":\"Git\"},{\"id\":9000000102,\"label\":\"Gradle\"},{\"id\":9000000104,\"label\":\"Docker\"}]}]",
				status + " | public: " + bubbleGroupsOf(get("/api/home", false)) + " | admin: "
						+ bubbleGroupsOf(get("/api/admin/home", true)));
	}

	static Stream<Arguments> brokenRules() {
		return Stream.of(
				Arguments.of("label absent", "{}", "missing"),
				Arguments.of("label null", "{\"label\":null}", "missing"),
				Arguments.of("label blank", "{\"label\":\"  \"}", "blank"),
				Arguments.of("label of 41 characters", "{\"label\":\"" + "x".repeat(41) + "\"}", "too_long"),
				Arguments.of("label on two lines", "{\"label\":\"Gra\\ndle\"}", "line_break"));
	}

	private void insertBubble(int number, String group, String label, String labelKey, int position) {
		jdbcTemplate.update(INSERT_BUBBLE, FIRST_TEST_ID + number, group, label, labelKey, position);
	}

	/** The four stored bubbles, sorted by id, with the given row in place of the one of "Maven". */
	private static List<String> withMavenAs(String row) {
		return List.of(QUALITY_ROW, row, GIT_ROW, DOCKER_ROW);
	}

	private String rename(String id, String label) throws IOException, InterruptedException {
		return put(id, "{\"label\":\"" + label + "\"}");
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
