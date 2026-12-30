package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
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
 * R45 and R46 of slice 11d2, and R47 and R48 for the order: PUT
 * /api/admin/home/order/hobbies gives all the main hobbies the positions 0 to
 * n-1, in the order of the ids sent, or refuses and changes nothing. The list
 * must be the whole list of hobbies: one made from an outdated page is refused
 * with stale_order.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. The stored
 * positions have gaps, the new order is neither the stored one nor the one of
 * the ids, and it changes every position, so a partial write is seen whatever
 * the hobby.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables. The four steps have exactly the ids of the
 * four hobbies: an order applied to the steps would find every id and answer
 * 204, so only the rows can show it. The full list of unusable and outdated
 * lists is held by the test of the order of the steps, which shares the body
 * and the renumbering.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminHobbyOrderEndpointTest {

	private static final String PATH = "/api/admin/home/order/hobbies";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final long FIRST_TEST_ID = 9_000_000_000L;
	/** The stored order is 403, 402, 401, 404. */
	private static final String NEW_ORDER = "{\"ids\":[9000000402,9000000404,9000000403,9000000401]}";
	private static final String TWICE_THE_SAME =
			"{\"ids\":[9000000402,9000000404,9000000403,9000000401,9000000401]}";
	private static final String ONE_MISSING = "{\"ids\":[9000000402,9000000404,9000000403]}";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'QUALITY', 'Rigorous', 'rigorous', 4)";
	private static final String INSERT_STEPS = "INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (9000000401, 'EDUCATION', 'Developer course', 2022, 7), (9000000402, 'EXPERIENCE', 'Store manager', 2017, 5), (9000000403, 'EDUCATION', 'High school', 2012, 9), (9000000404, 'EXPERIENCE', 'Assistant', 2015, 6)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (?, ?, ?, ?)";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final String SELECT_BUBBLES =
			"SELECT id, bubble_group, label, label_key, position FROM home_bubble ORDER BY id";
	private static final String SELECT_STEPS = "SELECT id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position FROM home_step ORDER BY id";
	private static final String SELECT_HOBBIES = "SELECT id, title, description, position FROM home_hobby ORDER BY id";

	private static final List<String> STORED = rowsAt(5, 3, 1, 8);
	private static final List<String> REORDERED = rowsAt(3, 0, 2, 1);
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	/** No position is between 0 and 3, so that an order that reached another table would be seen. */
	private static final String BUBBLES = "bubbles: [[131, QUALITY, Rigorous, rigorous, 4]]";
	private static final String STEPS = "steps: [[9000000401, EDUCATION, Developer course, null, null, 2022, null, null, null, 7], [9000000402, EXPERIENCE, Store manager, null, null, 2017, null, null, null, 5], [9000000403, EDUCATION, High school, null, null, 2012, null, null, null, 9], [9000000404, EXPERIENCE, Assistant, null, null, 2015, null, null, null, 6]]";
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

	// R45, R48: 0 to n-1 in the order of the list, whatever the stored positions; the steps of the same ids stay.
	@Test
	void ordersTheHobbies() throws Exception {
		String answer = order(NEW_ORDER);

		assertEquals(ORDERED + " | " + state(PROFILE, REORDERED), answer + " | " + state());
	}

	// R46: one defect per body; without it, each would be the accepted NEW_ORDER.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("malformedLists")
	void refusesMalformedList(String name, String body) throws Exception {
		assertEquals(INVALID_REQUEST + " | " + state(PROFILE, STORED), order(body) + " | " + state());
	}

	// R46: the body is answered before the absence of the profile.
	@Test
	void refusesMalformedBeforeTheProfileCheck() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED), order(TWICE_THE_SAME) + " | " + state());
	}

	// R46: the absence of the profile is answered before the outdated list.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("readableLists")
	void answersUnavailableBeforeStale(String name, String body) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, STORED), order(body) + " | " + state());
	}

	// R46: a list that is not exactly the hobbies. The known ids come in a new order, so a partial write is seen.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("staleLists")
	void refusesStaleList(String name, String body) throws Exception {
		assertEquals(STALE + " | " + state(PROFILE, STORED), order(body) + " | " + state());
	}

	// R47: right after the PUT, the public read and the admin read both show the new order.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String answer = order(NEW_ORDER);

		String chess = "\"title\":\"Chess\",\"description\":\"Club games\"}";
		String drawing = "\"title\":\"Drawing\",\"description\":\"Ink and pencil\"}";
		String cooking = "\"title\":\"Cooking\",\"description\":\"Weekend meals\"}";
		String reading = "\"title\":\"Reading\",\"description\":\"Mostly novels\"}";
		assertEquals(ORDERED + " | public: 200 [{" + chess + ",{" + drawing + ",{" + cooking + ",{" + reading + "]"
				+ " | admin: 200 [{\"id\":9000000402," + chess + ",{\"id\":9000000404," + drawing
				+ ",{\"id\":9000000403," + cooking + ",{\"id\":9000000401," + reading + "] | "
				+ state(PROFILE, REORDERED),
				answer + " | public: " + hobbiesOf(get("/api/home", false)) + " | admin: "
						+ hobbiesOf(get("/api/admin/home", true)) + " | " + state());
	}

	/** The text would be accepted if it were converted to 9000000402. */
	static Stream<Arguments> malformedLists() {
		return Stream.of(Arguments.of("twice the same", TWICE_THE_SAME),
				Arguments.of("text", "{\"ids\":[\"9000000402\",9000000404,9000000403,9000000401]}"));
	}

	static Stream<Arguments> readableLists() {
		return Stream.of(Arguments.of("whole list", NEW_ORDER), Arguments.of("one missing", ONE_MISSING));
	}

	static Stream<Arguments> staleLists() {
		return Stream.of(
				Arguments.of("unknown id in place of one",
						"{\"ids\":[9000000402,9000000404,9000000403,9000000999]}"),
				Arguments.of("one missing", ONE_MISSING));
	}

	private void insertHobby(int number, String title, String description, int position) {
		jdbcTemplate.update(INSERT_HOBBY, FIRST_TEST_ID + number, title, description, position);
	}

	/** The rows of the four hobbies, sorted by id, at these positions. */
	private static List<String> rowsAt(int reading, int chess, int cooking, int drawing) {
		return List.of("[9000000401, Reading, Mostly novels, " + reading + "]",
				"[9000000402, Chess, Club games, " + chess + "]",
				"[9000000403, Cooking, Weekend meals, " + cooking + "]",
				"[9000000404, Drawing, Ink and pencil, " + drawing + "]");
	}

	private String order(String body) throws IOException, InterruptedException {
		HttpResponse<String> response = AdminHttp.putJson(port, PATH, body, TestJwts.valid(), csrfToken);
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
