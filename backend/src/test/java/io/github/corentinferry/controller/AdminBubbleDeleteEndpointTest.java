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
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R76 to R78 of slice 11d, and R83 and R84 for the deletion: DELETE
 * /api/admin/home/bubbles/{id} removes one bubble and closes the ranks of its
 * group, whose positions become 0 to n-1 in the same order, or refuses and
 * changes nothing.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. The positions
 * of TOOL follow each other but not the ids. The two other groups have gaps
 * on purpose, so that a renumbering that reached them would be seen.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminBubbleDeleteEndpointTest {

	private static final String PATH = "/api/admin/home/bubbles/";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final String MAVEN = "9000000102";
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

	private static final String RIGOROUS_ROW = "9000000101 QUALITY 2 Rigorous rigorous";
	private static final String MAVEN_ROW = "9000000102 TOOL 1 Maven maven";
	private static final String GIT_ROW = "9000000103 TOOL 0 Git git";
	private static final String DOCKER_ROW = "9000000104 TOOL 2 Docker docker";
	private static final String CURIOUS_ROW = "9000000105 QUALITY 5 Curious curious";
	private static final String JAVA_ROW = "9000000106 LANGUAGE 4 Java java";
	private static final List<String> STORED =
			List.of(RIGOROUS_ROW, MAVEN_ROW, GIT_ROW, DOCKER_ROW, CURIOUS_ROW, JAVA_ROW);
	private static final List<String> WITHOUT_MAVEN =
			List.of(RIGOROUS_ROW, GIT_ROW, "9000000104 TOOL 1 Docker docker", CURIOUS_ROW, JAVA_ROW);
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	private static final String OTHERS = "steps: [[231, EDUCATION, Developer course, Campus, Eight months, 2022, 10, 2023, 6, 0]] | hobbies: [[331, Reading, Mostly novels, 0]]";
	private static final String DELETED = "204 | none | ";
	private static final String INVALID_REQUEST = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String UNAVAILABLE = "503 | application/json | {\"error\":\"profile_unavailable\"}";
	private static final String NOT_FOUND = "404 | application/json | {\"error\":\"bubble_not_found\"}";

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
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R78: the others close the ranks, and the groups with gaps keep them.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("deletions")
	void deletesAndRenumbers(String name, String id, List<String> remaining) throws Exception {
		assertEquals(DELETED + " | " + state(PROFILE, remaining), delete(id) + " | " + state());
	}

	// R78: 0 to n-1 whatever the positions were, in the order of the positions and not of the ids.
	@Test
	void renumbersAGroupWithGaps() throws Exception {
		insertBubble(301, "FRAMEWORK", "Vue", "vue", 7);
		insertBubble(302, "FRAMEWORK", "Spring", "spring", 2);
		insertBubble(303, "FRAMEWORK", "JUnit", "junit", 4);
		insertBubble(304, "FRAMEWORK", "Pinia", "pinia", 9);
		List<String> expected = new ArrayList<>(STORED);
		expected.add("9000000301 FRAMEWORK 1 Vue vue");
		expected.add("9000000302 FRAMEWORK 0 Spring spring");
		expected.add("9000000304 FRAMEWORK 2 Pinia pinia");

		assertEquals(DELETED + " | " + state(PROFILE, expected), delete("9000000303") + " | " + state());
	}

	// R76: only the exact writing of a positive long is an id; the last value has 20 digits.
	@ParameterizedTest(name = "[{index}] {0}")
	@ValueSource(strings = {"0", "007", "-1", "+1", "abc", "1.5", "9223372036854775808", "10000000000000000000"})
	void refusesInvalidId(String id) throws Exception {
		assertEquals(INVALID_REQUEST + " | " + state(PROFILE, STORED), delete(id) + " | " + state());
	}

	// R76
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"absent, 9000000999", "largest long, 9223372036854775807"})
	void refusesUnknownId(String name, String id) throws Exception {
		assertEquals(NOT_FOUND + " | " + state(PROFILE, STORED), delete(id) + " | " + state());
	}

	// R77: the absence of the profile is answered before the unknown id.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"stored id, 9000000102", "absent id, 9000000999"})
	void answersUnavailableFirst(String name, String id) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, STORED), delete(id) + " | " + state());
	}

	// R77
	@Test
	void refusesInvalidIdBeforeTheProfileCheck() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED), delete("abc") + " | " + state());
	}

	// R83: right after the DELETE, neither the public read nor the admin read shows the bubble.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String answer = delete(MAVEN);

		assertEquals(DELETED + " | public: 200 [{\"group\":\"QUALITY\",\"labels\":[\"Rigorous\",\"Curious\"]},{\"group\":\"OTHER_HOBBY\",\"labels\":[]},{\"group\":\"LANGUAGE\",\"labels\":[\"Java\"]},{\"group\":\"FRAMEWORK\",\"labels\":[]},{\"group\":\"TOOL\",\"labels\":[\"Git\",\"Docker\"]}]"
				+ " | admin: 200 [{\"group\":\"QUALITY\",\"bubbles\":[{\"id\":9000000101,\"label\":\"Rigorous\"},{\"id\":9000000105,\"label\":\"Curious\"}]},{\"group\":\"OTHER_HOBBY\",\"bubbles\":[]},{\"group\":\"LANGUAGE\",\"bubbles\":[{\"id\":9000000106,\"label\":\"Java\"}]},{\"group\":\"FRAMEWORK\",\"bubbles\":[]},{\"group\":\"TOOL\",\"bubbles\":[{\"id\":9000000103,\"label\":\"Git\"},{\"id\":9000000104,\"label\":\"Docker\"}]}]"
				+ " | " + state(PROFILE, WITHOUT_MAVEN),
				answer + " | public: " + bubbleGroupsOf(get("/api/home", false)) + " | admin: "
						+ bubbleGroupsOf(get("/api/admin/home", true)) + " | " + state());
	}

	/** The deleted bubble, by its place in its group, then the rows that remain, sorted by id. */
	static Stream<Arguments> deletions() {
		return Stream.of(
				Arguments.of("first", "9000000103", List.of(RIGOROUS_ROW, "9000000102 TOOL 0 Maven maven",
						"9000000104 TOOL 1 Docker docker", CURIOUS_ROW, JAVA_ROW)),
				Arguments.of("middle", MAVEN, WITHOUT_MAVEN),
				Arguments.of("last", "9000000104",
						List.of(RIGOROUS_ROW, MAVEN_ROW, GIT_ROW, CURIOUS_ROW, JAVA_ROW)),
				Arguments.of("only one of its group", "9000000106",
						List.of(RIGOROUS_ROW, MAVEN_ROW, GIT_ROW, DOCKER_ROW, CURIOUS_ROW)));
	}

	private void insertBubble(int number, String group, String label, String labelKey, int position) {
		jdbcTemplate.update(INSERT_BUBBLE, FIRST_TEST_ID + number, group, label, labelKey, position);
	}

	private String delete(String id) throws IOException, InterruptedException {
		HttpResponse<String> response = AdminHttp.delete(port, PATH + id, TestJwts.valid(), csrfToken);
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
