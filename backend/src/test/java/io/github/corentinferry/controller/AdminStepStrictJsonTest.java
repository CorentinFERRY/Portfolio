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
 * R25 of slice 11d2: the bodies that write the steps are read with the strict
 * JSON settings, on the real endpoints, over real HTTP.
 *
 * <p>Each body has one defect only, and one that the mapper of Boot accepts:
 * read by it, every request here would be a successful write. So the converted
 * values are valid ones, and the order is a complete one. An id sent as a text
 * or as a decimal is covered by AdminStepOrderEndpointTest.
 *
 * <p>One assertion over one text: status, Content-Type, body, then the rows of
 * the four tables, which stay as they were.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminStepStrictJsonTest {

	private static final String STEPS = "/api/admin/home/steps";
	private static final String MANAGER = STEPS + "/9000000202";
	private static final String ORDER = "/api/admin/home/order/steps";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'TOOL', 'Git', 'git', 0)";
	private static final String INSERT_STEPS = "INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (9000000202, 'EXPERIENCE', 'Store manager', 2017, 1), (9000000203, 'EDUCATION', 'High school', 2012, 0)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (331, 'Reading', 'Mostly novels', 0)";
	private static final String REFUSED = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String UNCHANGED = " | profile: [[1, Someone Example]] | bubbles: [[131, Git]] | steps: [[9000000202, EXPERIENCE, Store manager, null, null, 2017, null, null, null, 1], [9000000203, EDUCATION, High school, null, null, 2012, null, null, null, 0]] | hobbies: [[331, Reading]]";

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
		jdbcTemplate.update(INSERT_HOBBY);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R25
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("refusedBodies")
	void refuses(String defect, String method, String path, String body) throws Exception {
		assertEquals(REFUSED + UNCHANGED, outcome(send(method, path, body)) + state());
	}

	static Stream<Arguments> refusedBodies() {
		return Stream.of(
				Arguments.of("creation, unknown field", "POST", STEPS,
						"{\"type\":\"EDUCATION\",\"title\":\"Course\",\"startYear\":2022,\"extra\":\"x\"}"),
				Arguments.of("creation, duplicate key", "POST", STEPS,
						"{\"type\":\"EDUCATION\",\"title\":\"Course\",\"title\":\"Degree\",\"startYear\":2022}"),
				// 0 is the ordinal of a step type.
				Arguments.of("creation, number for an enum", "POST", STEPS,
						"{\"type\":0,\"title\":\"Course\",\"startYear\":2022}"),
				Arguments.of("creation, number for a text", "POST", STEPS,
						"{\"type\":\"EDUCATION\",\"title\":69,\"startYear\":2022}"),
				Arguments.of("creation, text for a number", "POST", STEPS,
						"{\"type\":\"EDUCATION\",\"title\":\"Course\",\"startYear\":\"2022\"}"),
				Arguments.of("creation, decimal for an integer", "POST", STEPS,
						"{\"type\":\"EDUCATION\",\"title\":\"Course\",\"startYear\":2022.5}"),
				Arguments.of("update, unknown field", "PUT", MANAGER,
						"{\"type\":\"EDUCATION\",\"title\":\"Course\",\"startYear\":2022,\"extra\":\"x\"}"),
				Arguments.of("update, duplicate key", "PUT", MANAGER,
						"{\"type\":\"EDUCATION\",\"title\":\"Course\",\"title\":\"Degree\",\"startYear\":2022}"),
				Arguments.of("update, number for a text", "PUT", MANAGER,
						"{\"type\":\"EDUCATION\",\"title\":69,\"startYear\":2022}"),
				Arguments.of("order, unknown field", "PUT", ORDER,
						"{\"ids\":[9000000202,9000000203],\"extra\":\"x\"}"),
				Arguments.of("order, duplicate key", "PUT", ORDER,
						"{\"ids\":[9000000203,9000000202],\"ids\":[9000000202,9000000203]}"));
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
				+ rows("SELECT id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position FROM home_step ORDER BY id")
				+ " | hobbies: " + rows("SELECT id, title FROM home_hobby");
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private List<List<Object>> rows(String sql) {
		return jdbcTemplate.queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values())).toList();
	}

}
