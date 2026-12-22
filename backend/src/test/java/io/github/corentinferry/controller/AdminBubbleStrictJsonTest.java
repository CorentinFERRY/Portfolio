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
 * R86 of slice 11d: the three bodies that write the bubbles are read with the
 * strict JSON settings, on the real endpoints, over real HTTP.
 *
 * <p>Each body has one defect only, and one that the mapper of Boot accepts:
 * read by it, every request here would be a successful write. So TOOL holds
 * neither Docker, nor Podman, nor "69", and the order is a complete one. An
 * id sent as a text or as a decimal is covered by AdminBubbleOrderEndpointTest.
 *
 * <p>One assertion over one text: status, Content-Type, body, then the rows of
 * the four tables, which stay as they were.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminBubbleStrictJsonTest {

	private static final String BUBBLES = "/api/admin/home/bubbles";
	private static final String MAVEN = BUBBLES + "/9000000102";
	private static final String TOOL_ORDER = BUBBLES + "/groups/TOOL/order";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLES = "INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (9000000102, 'TOOL', 'Maven', 'maven', 1), (9000000103, 'TOOL', 'Git', 'git', 0), (9000000104, 'TOOL', 'Gradle', 'gradle', 2)";
	private static final String INSERT_STEP = "INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (231, 'EDUCATION', 'Developer course', 2022, 0)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (331, 'Reading', 'Mostly novels', 0)";
	private static final String REFUSED = "400 | application/json | {\"error\":\"invalid_request\"}";
	private static final String UNCHANGED = " | profile: [[1, Someone Example]] | bubbles: [[9000000102, TOOL, 1, Maven, maven], [9000000103, TOOL, 0, Git, git], [9000000104, TOOL, 2, Gradle, gradle]] | steps: [[231, Developer course]] | hobbies: [[331, Reading]]";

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
		jdbcTemplate.update(INSERT_BUBBLES);
		jdbcTemplate.update(INSERT_STEP);
		jdbcTemplate.update(INSERT_HOBBY);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R86
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("refusedBodies")
	void refuses(String defect, String method, String path, String body) throws Exception {
		assertEquals(REFUSED + UNCHANGED, outcome(send(method, path, body)) + state());
	}

	static Stream<Arguments> refusedBodies() {
		return Stream.of(
				Arguments.of("creation, unknown field", "POST", BUBBLES,
						"{\"group\":\"TOOL\",\"label\":\"Docker\",\"extra\":\"x\"}"),
				Arguments.of("creation, duplicate key", "POST", BUBBLES,
						"{\"group\":\"TOOL\",\"label\":\"Docker\",\"label\":\"Podman\"}"),
				// 3 is the ordinal of TOOL.
				Arguments.of("creation, number for an enum", "POST", BUBBLES, "{\"group\":3,\"label\":\"Docker\"}"),
				Arguments.of("creation, number for a text", "POST", BUBBLES, "{\"group\":\"TOOL\",\"label\":69}"),
				Arguments.of("rename, unknown field", "PUT", MAVEN, "{\"label\":\"Docker\",\"extra\":\"x\"}"),
				Arguments.of("rename, duplicate key", "PUT", MAVEN, "{\"label\":\"Docker\",\"label\":\"Podman\"}"),
				Arguments.of("rename, number for a text", "PUT", MAVEN, "{\"label\":69}"),
				Arguments.of("order, unknown field", "PUT", TOOL_ORDER,
						"{\"ids\":[9000000102,9000000104,9000000103],\"extra\":\"x\"}"),
				Arguments.of("order, duplicate key", "PUT", TOOL_ORDER,
						"{\"ids\":[9000000104,9000000102,9000000103],\"ids\":[9000000102,9000000104,9000000103]}"));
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
				+ rows("SELECT id, bubble_group, position, label, label_key FROM home_bubble ORDER BY id") + " | steps: "
				+ rows("SELECT id, title FROM home_step") + " | hobbies: " + rows("SELECT id, title FROM home_hobby");
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private List<List<Object>> rows(String sql) {
		return jdbcTemplate.queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values())).toList();
	}

}
