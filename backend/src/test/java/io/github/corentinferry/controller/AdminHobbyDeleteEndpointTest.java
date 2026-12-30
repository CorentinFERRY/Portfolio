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
 * R41 to R43 of slice 11d2 for the DELETE, and R47 and R48: DELETE
 * /api/admin/home/hobbies/{id} removes one main hobby and closes the ranks of
 * the list, whose positions become 0 to n-1 in the same order, or refuses and
 * changes nothing.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. The stored
 * positions have gaps, do not start at 0 and do not follow the ids, so a
 * missing renumbering, or one in the order of the ids, is always seen.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables. A step has the id of each deleted hobby,
 * and another one has an id that no hobby has, so a hobby looked up, deleted or
 * renumbered among the steps shows too.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminHobbyDeleteEndpointTest {

	private static final String PATH = "/api/admin/home/hobbies/";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final String CHESS = "9000000402";
	private static final long FIRST_TEST_ID = 9_000_000_000L;
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'QUALITY', 'Rigorous', 'rigorous', 4)";
	private static final String INSERT_STEPS = "INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (9000000402, 'EDUCATION', 'Developer course', 2022, 4), (9000000403, 'EDUCATION', 'High school', 2012, 6), (9000000409, 'EXPERIENCE', 'Store manager', 2019, 3)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (?, ?, ?, ?)";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final String SELECT_BUBBLES =
			"SELECT id, bubble_group, label, label_key, position FROM home_bubble ORDER BY id";
	private static final String SELECT_STEPS = "SELECT id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position FROM home_step ORDER BY id";
	private static final String SELECT_HOBBIES = "SELECT id, title, description, position FROM home_hobby ORDER BY id";

	/** The rows of the four stored hobbies, before their position. */
	private static final String READING = "[9000000401, Reading, Mostly novels, ";
	private static final String CHESS_ROW = "[9000000402, Chess, Club games, ";
	private static final String COOKING = "[9000000403, Cooking, Weekend meals, ";
	private static final String DRAWING = "[9000000404, Drawing, Ink and pencil, ";
	private static final List<String> STORED =
			List.of(READING + "5]", CHESS_ROW + "3]", COOKING + "1]", DRAWING + "8]");
	private static final List<String> WITHOUT_CHESS = List.of(READING + "1]", COOKING + "0]", DRAWING + "2]");
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	/** No position is the one a renumbering would give, so that one that reached another table would be seen. */
	private static final String BUBBLES = "bubbles: [[131, QUALITY, Rigorous, rigorous, 4]]";
	private static final String STEPS = "steps: [[9000000402, EDUCATION, Developer course, null, null, 2022, null, null, null, 4], [9000000403, EDUCATION, High school, null, null, 2012, null, null, null, 6], [9000000409, EXPERIENCE, Store manager, null, null, 2019, null, null, null, 3]]";
	private static final String DELETED = "204 | none | ";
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
		insertHobby(403, "Cooking", "Weekend meals", 1);
		insertHobby(404, "Drawing", "Ink and pencil", 8);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R43, R48: the others close the ranks, 0 to n-1 whatever the positions were; the step of the same id stays.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("deletions")
	void deletesAndRenumbers(String name, String id, List<String> remaining) throws Exception {
		assertEquals(DELETED + " | " + state(PROFILE, remaining), delete(id) + " | " + state());
	}

	// R41: read like the id of a step, whose test holds the full list of refused writings.
	@ParameterizedTest(name = "[{index}] {0}")
	@ValueSource(strings = {"007", "abc"})
	void refusesInvalidId(String id) throws Exception {
		assertEquals(INVALID_REQUEST + " | " + state(PROFILE, STORED), delete(id) + " | " + state());
	}

	// R41, and R48 for the second case: the id is looked up among the hobbies only.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"absent, 9000000999", "id of a step only, 9000000409"})
	void refusesUnknownId(String name, String id) throws Exception {
		assertEquals(NOT_FOUND + " | " + state(PROFILE, STORED), delete(id) + " | " + state());
	}

	// R42: the absence of the profile is answered before the unknown id.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"stored id, 9000000402", "absent id, 9000000999"})
	void answersUnavailableFirst(String name, String id) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, STORED), delete(id) + " | " + state());
	}

	// R42
	@Test
	void refusesInvalidIdBeforeTheProfileCheck() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED), delete("abc") + " | " + state());
	}

	// R47: right after the DELETE, neither the public read nor the admin read shows the hobby.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String answer = delete(CHESS);

		String cooking = "\"title\":\"Cooking\",\"description\":\"Weekend meals\"}";
		String reading = "\"title\":\"Reading\",\"description\":\"Mostly novels\"}";
		String drawing = "\"title\":\"Drawing\",\"description\":\"Ink and pencil\"}";
		assertEquals(DELETED + " | public: 200 [{" + cooking + ",{" + reading + ",{" + drawing + "]"
				+ " | admin: 200 [{\"id\":9000000403," + cooking + ",{\"id\":9000000401," + reading
				+ ",{\"id\":9000000404," + drawing + "] | " + state(PROFILE, WITHOUT_CHESS),
				answer + " | public: " + hobbiesOf(get("/api/home", false)) + " | admin: "
						+ hobbiesOf(get("/api/admin/home", true)) + " | " + state());
	}

	/** The deleted hobby, by its place in the list, then the rows that remain, sorted by id. */
	static Stream<Arguments> deletions() {
		return Stream.of(
				Arguments.of("first", "9000000403", List.of(READING + "1]", CHESS_ROW + "0]", DRAWING + "2]")),
				Arguments.of("middle", CHESS, WITHOUT_CHESS));
	}

	private void insertHobby(int number, String title, String description, int position) {
		jdbcTemplate.update(INSERT_HOBBY, FIRST_TEST_ID + number, title, description, position);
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
