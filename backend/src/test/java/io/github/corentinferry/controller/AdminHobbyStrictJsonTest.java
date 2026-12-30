package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R49 of slice 11d2: the bodies that write the main hobbies are read with the
 * strict JSON settings, on the real endpoints, over real HTTP.
 *
 * <p>Each body has one defect only, and one that the mapper of Boot accepts:
 * read by it, every request here would be a successful write, answered 201 or
 * 204. So the converted text is a valid one, and the order is a complete one.
 * An id sent as a text is covered by AdminHobbyOrderEndpointTest.
 *
 * <p>One assertion over one text: status, Content-Type, body, then the rows of
 * the four tables, which stay as they were. A step has the id of the updated
 * hobby.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminHobbyStrictJsonTest {

	private static final String HOBBIES = "/api/admin/home/hobbies";
	private static final String CHESS = HOBBIES + "/9000000402";
	private static final String ORDER = "/api/admin/home/order/hobbies";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'TOOL', 'Git', 'git', 0)";
	private static final String INSERT_STEP =
			"INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (9000000402, 'EXPERIENCE', 'Store manager', 2017, 4)";
	private static final String INSERT_HOBBIES = "INSERT INTO home_hobby (id, title, description, position) VALUES (9000000402, 'Chess', 'Club games', 1), (9000000403, 'Cooking', 'Weekend meals', 0)";
	private static final String REFUSED = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String UNCHANGED = " | profile: [[1, Someone Example]] | bubbles: [[131, Git]] | steps: [[9000000402, EXPERIENCE, Store manager, 2017, 4]] | hobbies: [[9000000402, Chess, Club games, 1], [9000000403, Cooking, Weekend meals, 0]]";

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
		jdbcTemplate.update(INSERT_STEP);
		jdbcTemplate.update(INSERT_HOBBIES);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R49
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("refusedBodies")
	void refuses(String defect, String method, String path, String body) throws Exception {
		assertEquals(REFUSED + UNCHANGED, outcome(send(method, path, body)) + state());
	}

	static Stream<Arguments> refusedBodies() {
		return Stream.of(
				Arguments.of("creation, unknown field", "POST", HOBBIES,
						"{\"title\":\"Drawing\",\"description\":\"Ink and pencil\",\"extra\":\"x\"}"),
				Arguments.of("creation, duplicate key", "POST", HOBBIES,
						"{\"title\":\"Drawing\",\"title\":\"Painting\",\"description\":\"Ink and pencil\"}"),
				Arguments.of("creation, number for a text", "POST", HOBBIES,
						"{\"title\":69,\"description\":\"Ink and pencil\"}"),
				Arguments.of("update, unknown field", "PUT", CHESS,
						"{\"title\":\"Drawing\",\"description\":\"Ink and pencil\",\"extra\":\"x\"}"),
				Arguments.of("order, unknown field", "PUT", ORDER,
						"{\"ids\":[9000000402,9000000403],\"extra\":\"x\"}"),
				Arguments.of("order, duplicate key", "PUT", ORDER,
						"{\"ids\":[9000000403,9000000402],\"ids\":[9000000402,9000000403]}"));
	}

	private HttpResponse<String> send(String method, String path, String body)
			throws IOException, InterruptedException {
		return method.equals("POST") ? AdminHttp.postJson(port, path, body, TestJwts.valid(), csrfToken)
				: AdminHttp.putJson(port, path, body, TestJwts.valid(), csrfToken);
	}

	private static String outcome(HttpResponse<String> response) {
		return response.statusCode() + " | " + response.headers().firstValue("Content-Type").orElse("none") + " | "
				+ response.body();
	}

	/** The rows of the four tables. */
	private String state() {
		return " | profile: " + rows("SELECT id, full_name FROM home_profile") + " | bubbles: "
				+ rows("SELECT id, label FROM home_bubble") + " | steps: "
				+ rows("SELECT id, step_type, title, start_year, position FROM home_step ORDER BY id")
				+ " | hobbies: " + rows("SELECT id, title, description, position FROM home_hobby ORDER BY id");
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private List<List<Object>> rows(String sql) {
		return jdbcTemplate.queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values())).toList();
	}

}
