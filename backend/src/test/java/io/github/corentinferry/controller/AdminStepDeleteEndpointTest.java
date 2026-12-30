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
 * R17 to R19 of slice 11d2 for the DELETE, and R23 and R24: DELETE
 * /api/admin/home/steps/{id} removes one step and closes the ranks of the
 * timeline, whose positions become 0 to n-1 in the same order, or refuses and
 * changes nothing.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it. The stored
 * positions follow each other but not the ids, and education and experience
 * alternate, so that a renumbering of one type only would be seen whatever the
 * deleted step.
 *
 * <p>Each case is one assertion over one text: status, Content-Type, body,
 * then the rows of the four tables.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminStepDeleteEndpointTest {

	private static final String PATH = "/api/admin/home/steps/";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final String MANAGER = "9000000202";
	private static final long FIRST_TEST_ID = 9_000_000_000L;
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

	/** The rows of the four stored steps, before their position. */
	private static final String COURSE =
			"[9000000201, EDUCATION, Developer course, Campus, Eight months, 2022, 10, 2023, 6, ";
	private static final String STORE_MANAGER =
			"[9000000202, EXPERIENCE, Store manager, Annecy shop, Team of six, 2017, 3, 2020, 11, ";
	private static final String SCHOOL = "[9000000203, EDUCATION, High school, null, null, 2012, null, null, null, ";
	private static final String ASSISTANT =
			"[9000000204, EXPERIENCE, Assistant, Lyon shop, Stock, 2015, 1, 2016, 12, ";
	private static final List<String> STORED =
			List.of(COURSE + "2]", STORE_MANAGER + "1]", SCHOOL + "0]", ASSISTANT + "3]");
	private static final List<String> WITHOUT_MANAGER = List.of(COURSE + "1]", SCHOOL + "0]", ASSISTANT + "2]");
	private static final String PROFILE = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]";
	private static final String NO_PROFILE = "profile: []";
	/** Neither position is 0, so that a renumbering that reached another table would be seen. */
	private static final String BUBBLES = "bubbles: [[131, QUALITY, Rigorous, rigorous, 4]]";
	private static final String HOBBIES = "hobbies: [[331, Reading, Mostly novels, 6]]";
	private static final String DELETED = "204 | none | ";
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

	// R19: the others close the ranks, whatever their types.
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("deletions")
	void deletesAndRenumbers(String name, String id, List<String> remaining) throws Exception {
		assertEquals(DELETED + " | " + state(PROFILE, remaining), delete(id) + " | " + state());
	}

	// R19
	@Test
	void deletesTheOnlyOne() throws Exception {
		jdbcTemplate.update("DELETE FROM home_step");
		insertStep(301, "EDUCATION", "Degree", null, null, 2015, null, null, null, 4);

		assertEquals(DELETED + " | " + state(PROFILE, List.of()), delete("9000000301") + " | " + state());
	}

	// R19: 0 to n-1 whatever the positions were, in the order of the positions and not of the ids.
	@Test
	void renumbersWithGaps() throws Exception {
		jdbcTemplate.update("DELETE FROM home_step");
		insertStep(301, "EDUCATION", "Degree", null, null, 2015, null, null, null, 7);
		insertStep(302, "EXPERIENCE", "Trainee", null, null, 2016, null, null, null, 2);
		insertStep(303, "EXPERIENCE", "Tester", null, null, 2017, null, null, null, 4);
		insertStep(304, "EDUCATION", "Master", null, null, 2018, null, null, null, 9);

		assertEquals(DELETED + " | " + state(PROFILE, List.of(
				"[9000000301, EDUCATION, Degree, null, null, 2015, null, null, null, 1]",
				"[9000000302, EXPERIENCE, Trainee, null, null, 2016, null, null, null, 0]",
				"[9000000304, EDUCATION, Master, null, null, 2018, null, null, null, 2]")),
				delete("9000000303") + " | " + state());
	}

	// R17: only the exact writing of a positive long is an id; the last value has 20 digits.
	@ParameterizedTest(name = "[{index}] {0}")
	@ValueSource(strings = {"0", "007", "-1", "+1", "abc", "1.5", "9223372036854775808", "10000000000000000000"})
	void refusesInvalidId(String id) throws Exception {
		assertEquals(INVALID_REQUEST + " | " + state(PROFILE, STORED), delete(id) + " | " + state());
	}

	// R17
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"absent, 9000000999", "largest long, 9223372036854775807"})
	void refusesUnknownId(String name, String id) throws Exception {
		assertEquals(NOT_FOUND + " | " + state(PROFILE, STORED), delete(id) + " | " + state());
	}

	// R18: the absence of the profile is answered before the unknown id.
	@ParameterizedTest(name = "[{index}] {0}")
	@CsvSource({"stored id, 9000000202", "absent id, 9000000999"})
	void answersUnavailableFirst(String name, String id) throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(UNAVAILABLE + " | " + state(NO_PROFILE, STORED), delete(id) + " | " + state());
	}

	// R18
	@Test
	void refusesInvalidIdBeforeTheProfileCheck() throws Exception {
		jdbcTemplate.update("DELETE FROM home_profile");

		assertEquals(INVALID_REQUEST + " | " + state(NO_PROFILE, STORED), delete("abc") + " | " + state());
	}

	// R23: right after the DELETE, neither the public read nor the admin read shows the step.
	@Test
	void bothReadsShowTheChange() throws Exception {
		String answer = delete(MANAGER);

		String school = "\"type\":\"EDUCATION\",\"title\":\"High school\",\"place\":null,\"detail\":null,\"startYear\":2012,\"startMonth\":null,\"endYear\":null,\"endMonth\":null}";
		String course = "\"type\":\"EDUCATION\",\"title\":\"Developer course\",\"place\":\"Campus\",\"detail\":\"Eight months\",\"startYear\":2022,\"startMonth\":10,\"endYear\":2023,\"endMonth\":6}";
		String assistant = "\"type\":\"EXPERIENCE\",\"title\":\"Assistant\",\"place\":\"Lyon shop\",\"detail\":\"Stock\",\"startYear\":2015,\"startMonth\":1,\"endYear\":2016,\"endMonth\":12}";
		assertEquals(DELETED + " | public: 200 [{" + school + ",{" + course + ",{" + assistant + "]"
				+ " | admin: 200 [{\"id\":9000000203," + school + ",{\"id\":9000000201," + course
				+ ",{\"id\":9000000204," + assistant + "] | " + state(PROFILE, WITHOUT_MANAGER),
				answer + " | public: " + stepsOf(get("/api/home", false)) + " | admin: "
						+ stepsOf(get("/api/admin/home", true)) + " | " + state());
	}

	/** The deleted step, by its place in the timeline, then the rows that remain, sorted by id. */
	static Stream<Arguments> deletions() {
		return Stream.of(
				Arguments.of("first", "9000000203", List.of(COURSE + "1]", STORE_MANAGER + "0]", ASSISTANT + "2]")),
				Arguments.of("middle", MANAGER, WITHOUT_MANAGER),
				Arguments.of("last", "9000000204", List.of(COURSE + "2]", STORE_MANAGER + "1]", SCHOOL + "0]")));
	}

	private void insertStep(int number, String type, String title, String place, String detail, Integer startYear,
			Integer startMonth, Integer endYear, Integer endMonth, int position) {
		jdbcTemplate.update(INSERT_STEP, FIRST_TEST_ID + number, type, title, place, detail, startYear, startMonth,
				endYear, endMonth, position);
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
