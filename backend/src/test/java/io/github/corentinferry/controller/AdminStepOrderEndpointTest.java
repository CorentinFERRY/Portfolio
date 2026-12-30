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
 * R21 and R22 of slice 11d2, and R23 and R24 for the order: PUT
 * /api/admin/home/order/steps gives all the steps the positions 0 to n-1, in
 * the order of the ids sent, education and experience mixed, or refuses and
 * changes nothing. The list must be the whole timeline: a list made from an
 * outdated page is refused with stale_order.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. The stored
 * order is not the order of the ids, both types alternate in it, and the new
 * order changes every position, so a partial write is seen whatever the step.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminStepOrderEndpointTest {

	private static final String PATH = "/api/admin/home/order/steps";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final long FIRST_TEST_ID = 9_000_000_000L;
	/** The stored order is 203, 202, 201, 204. */
	private static final String NEW_ORDER = "{\"ids\":[9000000202,9000000203,9000000204,9000000201]}";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'QUALITY', 'Rigorous', 'rigorous', 4)";
	private static final String INSERT_STEP = "INSERT INTO home_step (id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (331, 'Reading', 'Mostly novels', 6)";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final String SELECT_BUBBLES =
			"SELECT id, bubble_group, label, label_key, position FROM home_bubble ORDER BY id";
	private static final String SELECT_STEPS = "SELECT id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position FROM home_step ORDER BY id";
	private static final String SELECT_HOBBIES = "SELECT id, title, description, position FROM home_hobby ORDER BY id";

	private static final List<String> STORED = rowsAt(2, 1, 0, 3);
	private static final List<String> REORDERED = rowsAt(3, 0, 1, 2);
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	/** Neither position is 0, so that an order that reached another table would be seen. */
	private static final String BUBBLES = "bubbles: [[131, QUALITY, Rigorous, rigorous, 4]]";
	private static final String HOBBIES = "hobbies: [[331, Reading, Mostly novels, 6]]";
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
		jdbcTemplate.update(INSERT_HOBBY);
		insertStep(201, "EDUCATION", "Developer course", "Campus", "Eight months", 2022, 10, 2023, 6, 2);
		insertStep(202, "EXPERIENCE", "Store manager", "Annecy shop", "Team of six", 2017, 3, 2020, 11, 1);
		insertStep(203, "EDUCATION", "High school", null, null, 2012, null, null, null, 0);
		insertStep(204, "EXPERIENCE", "Assistant", "Lyon shop", "Stock", 2015, 1, 2016, 12, 3);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R21: 0 to n-1 in the order of the list, whatever the types and the stored positions.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("newOrders")
	void ordersTheSteps(String name, List<Integer> storedPositions, String body, List<String> expected)
			throws Exception {
		storePositions(storedPositions);

		assertEquals(ORDERED + " | " + state(PROFILE, expected), order(body) + " | " + state());
	}

	// R21: the order already stored is accepted; it only closes the gaps.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("sameOrders")
	void keepsTheSameOrder(String name, List<Integer> storedPositions, String body, List<String> expected)
			throws Exception {
		storePositions(storedPositions);

		assertEquals(ORDERED + " | " + state(PROFILE, expected), order(body) + " | " + state());
	}

	// R21: no step to order, and none is missing from the list.
	@Test
	void acceptsAnEmptyListForAnEmptyTable() throws Exception {
		jdbcTemplate.update("DELETE FROM home_step");

		assertEquals(ORDERED + " | " + state(PROFILE, List.of()), order("{\"ids\":[]}") + " | " + state());
	}

	// R22: a list that is not exactly the timeline. The known ids come in a new order, so a partial write is seen.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("staleLists")
	void refusesStaleList(String name, List<String> stored, String body) throws Exception {
		if (stored.isEmpty()) {
			jdbcTemplate.update("DELETE FROM home_step");
		}

		assertEquals(STALE + " | " + state(PROFILE, stored), order(body) + " | " + state());
	}

	// R22: one defect per body; without it, each would be the accepted NEW_ORDER.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("malformedLists")
	void refusesMalformedList(String name, String body) throws Exception {
		assertEquals(INVALID_REQUEST + " | " + state(PROFILE, STORED), order(body) + " | " + state());
	}

	// R22: the body is answered before the absence of the profile.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("malformedListsWithoutProfile")
	void refusesMalformedBeforeTheProfileCheck(String name, String body) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED), order(body) + " | " + state());
	}

	// R22: the absence of the profile is answered before the outdated list.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("readableLists")
	void answersUnavailableBeforeStale(String name, String body) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, STORED), order(body) + " | " + state());
	}

	// R23: right after the PUT, the public read and the admin read both show the new order.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String answer = order(NEW_ORDER);

		String manager = "\"type\":\"EXPERIENCE\",\"title\":\"Store manager\",\"place\":\"Annecy shop\",\"detail\":\"Team of six\",\"startYear\":2017,\"startMonth\":3,\"endYear\":2020,\"endMonth\":11}";
		String school = "\"type\":\"EDUCATION\",\"title\":\"High school\",\"place\":null,\"detail\":null,\"startYear\":2012,\"startMonth\":null,\"endYear\":null,\"endMonth\":null}";
		String assistant = "\"type\":\"EXPERIENCE\",\"title\":\"Assistant\",\"place\":\"Lyon shop\",\"detail\":\"Stock\",\"startYear\":2015,\"startMonth\":1,\"endYear\":2016,\"endMonth\":12}";
		String course = "\"type\":\"EDUCATION\",\"title\":\"Developer course\",\"place\":\"Campus\",\"detail\":\"Eight months\",\"startYear\":2022,\"startMonth\":10,\"endYear\":2023,\"endMonth\":6}";
		assertEquals(ORDERED + " | public: 200 [{" + manager + ",{" + school + ",{" + assistant + ",{" + course + "]"
				+ " | admin: 200 [{\"id\":9000000202," + manager + ",{\"id\":9000000203," + school
				+ ",{\"id\":9000000204," + assistant + ",{\"id\":9000000201," + course + "] | "
				+ state(PROFILE, REORDERED),
				answer + " | public: " + stepsOf(get("/api/home", false)) + " | admin: "
						+ stepsOf(get("/api/admin/home", true)) + " | " + state());
	}

	/** The stored positions are those of the steps 201 to 204, like the expected ones. */
	static Stream<Arguments> newOrders() {
		return Stream.of(
				Arguments.of("without gaps", List.of(2, 1, 0, 3), NEW_ORDER, REORDERED),
				Arguments.of("with gaps", List.of(7, 2, 4, 9),
						"{\"ids\":[9000000203,9000000204,9000000201,9000000202]}", rowsAt(2, 3, 0, 1)));
	}

	static Stream<Arguments> sameOrders() {
		return Stream.of(
				Arguments.of("without gaps", List.of(2, 1, 0, 3),
						"{\"ids\":[9000000203,9000000202,9000000201,9000000204]}", STORED),
				Arguments.of("with gaps", List.of(7, 2, 4, 9),
						"{\"ids\":[9000000202,9000000203,9000000201,9000000204]}", rowsAt(2, 0, 1, 3)));
	}

	/** 131 is the id of the stored bubble. */
	static Stream<Arguments> staleLists() {
		return Stream.of(
				Arguments.of("unknown id in place of one", STORED,
						"{\"ids\":[9000000202,9000000203,9000000204,9000000999]}"),
				Arguments.of("unknown id added", STORED,
						"{\"ids\":[9000000202,9000000203,9000000204,9000000201,9000000999]}"),
				Arguments.of("one missing", STORED, "{\"ids\":[9000000202,9000000203,9000000204]}"),
				Arguments.of("id of a bubble in place of one", STORED,
						"{\"ids\":[9000000202,9000000203,9000000204,131]}"),
				Arguments.of("empty list", STORED, "{\"ids\":[]}"),
				Arguments.of("list for an empty table", List.of(), NEW_ORDER));
	}

	/** The text and the decimal would be accepted if they were converted to 9000000202. */
	static Stream<Arguments> malformedLists() {
		return Stream.of(
				Arguments.of("absent", "{}"),
				Arguments.of("null", "{\"ids\":null}"),
				Arguments.of("null element", "{\"ids\":[9000000202,null,9000000203,9000000204,9000000201]}"),
				Arguments.of("text", "{\"ids\":[\"9000000202\",9000000203,9000000204,9000000201]}"),
				Arguments.of("decimal", "{\"ids\":[9000000202.5,9000000203,9000000204,9000000201]}"),
				Arguments.of("zero", "{\"ids\":[9000000202,9000000203,9000000204,9000000201,0]}"),
				Arguments.of("negative", "{\"ids\":[9000000202,9000000203,9000000204,9000000201,-1]}"),
				Arguments.of("twice the same",
						"{\"ids\":[9000000202,9000000203,9000000204,9000000201,9000000201]}"),
				Arguments.of("unreadable", "{\"ids\":[9000000202,9000000203,9000000204,9000000201"));
	}

	static Stream<Arguments> malformedListsWithoutProfile() {
		return Stream.of(
				Arguments.of("absent", "{}"),
				Arguments.of("twice the same",
						"{\"ids\":[9000000202,9000000203,9000000204,9000000201,9000000201]}"),
				Arguments.of("unreadable", "{\"ids\":[9000000202,9000000203,9000000204,9000000201"));
	}

	static Stream<Arguments> readableLists() {
		return Stream.of(Arguments.of("whole timeline", NEW_ORDER),
				Arguments.of("one missing", "{\"ids\":[9000000202,9000000203,9000000204]}"));
	}

	private void insertStep(int number, String type, String title, String place, String detail, Integer startYear,
			Integer startMonth, Integer endYear, Integer endMonth, int position) {
		jdbcTemplate.update(INSERT_STEP, FIRST_TEST_ID + number, type, title, place, detail, startYear, startMonth,
				endYear, endMonth, position);
	}

	/** Gives the steps 201, 202, 203 and 204 these positions, in this order. */
	private void storePositions(List<Integer> positions) {
		for (int index = 0; index < positions.size(); index++) {
			jdbcTemplate.update("UPDATE home_step SET position = ? WHERE id = ?", positions.get(index),
					FIRST_TEST_ID + 201 + index);
		}
	}

	/** The rows of the four steps, sorted by id, at these positions. */
	private static List<String> rowsAt(int course, int manager, int school, int assistant) {
		return List.of(
				"[9000000201, EDUCATION, Developer course, Campus, Eight months, 2022, 10, 2023, 6, " + course + "]",
				"[9000000202, EXPERIENCE, Store manager, Annecy shop, Team of six, 2017, 3, 2020, 11, " + manager + "]",
				"[9000000203, EDUCATION, High school, null, null, 2012, null, null, null, " + school + "]",
				"[9000000204, EXPERIENCE, Assistant, Lyon shop, Stock, 2015, 1, 2016, 12, " + assistant + "]");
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
