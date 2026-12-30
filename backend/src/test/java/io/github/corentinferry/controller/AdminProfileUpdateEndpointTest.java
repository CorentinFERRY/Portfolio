package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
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
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R42 to R46, R49, R51 and R52 of slice 11d: PUT /api/admin/home/profile
 * replaces the whole profile, or refuses it and changes nothing.
 *
 * <p>A real server, and no test transaction: each request commits or rolls
 * back on its own, and the rows are read back by JDBC after it, as another
 * client would read them. Every row is inserted by JDBC with fixed values: the
 * stored profile A, a bubble, a step and a main hobby. The body B gives each
 * of the 12 values another value than A, and no two of its values are equal,
 * so a value stored in the column of another is seen.
 *
 * <p>Each case is one assertion over one neutral text: status, Content-Type,
 * body, then the rows. For a refusal the text holds the profile and the other
 * tables, so that "unchanged" is always evaluated, whatever the status.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminProfileUpdateEndpointTest {

	private static final String PATH = "/api/admin/home/profile";
	private static final JsonMapper MAPPER = new JsonMapper();
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_LATER', 'From September', 'Nantes', 'Backend developer', 'First line' || CHAR(10) || 'Second line', 'someone@example.com', 'https://www.linkedin.com/in/someone', 'https://github.com/someone', '/cv.pdf', 'Two weeks at school, two weeks at work')";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'QUALITY', 'Rigorous', 'rigorous', 0)";
	private static final String INSERT_STEP = "INSERT INTO home_step (id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position) VALUES (231, 'EDUCATION', 'Developer course', 'Campus', 'Eight months', 2022, 10, 2023, 6, 0)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (331, 'Reading', 'Mostly novels', 0)";
	private static final String SELECT_BUBBLES =
			"SELECT id, bubble_group, label, label_key, position FROM home_bubble ORDER BY id";
	private static final String SELECT_STEPS = "SELECT id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position FROM home_step ORDER BY id";
	private static final String SELECT_HOBBIES = "SELECT id, title, description, position FROM home_hobby ORDER BY id";

	/** The columns of the profile, in the order of SELECT_PROFILE, the id first. */
	private static final List<String> COLUMNS = List.of("id", "fullName", "status", "availability",
			"availabilityNote", "location", "title", "presentation", "email", "linkedin", "githubUrl", "cvLink",
			"workRhythm");

	private static final List<Object> STORED = Arrays.asList(1, "Someone Example", "SEEKING_JOB", "AVAILABLE_LATER",
			"From September", "Nantes", "Backend developer", "First line\nSecond line", "someone@example.com",
			"https://www.linkedin.com/in/someone", "https://github.com/someone", "/cv.pdf",
			"Two weeks at school, two weeks at work");
	private static final List<Object> UPDATED = Arrays.asList(1, "Other Person", "EMPLOYED", "UNAVAILABLE",
			"Not before March", "Lyon", "Java engineer", "Third line\nFourth line", "other@example.org",
			"https://www.linkedin.com/in/other-person", "https://github.com/other-person", "/resume.pdf", "Full time");
	private static final String UPDATED_JSON = "{\"fullName\":\"Other Person\",\"status\":\"EMPLOYED\",\"availability\":\"UNAVAILABLE\",\"availabilityNote\":\"Not before March\",\"location\":\"Lyon\",\"title\":\"Java engineer\",\"presentation\":\"Third line\\nFourth line\",\"email\":\"other@example.org\",\"linkedin\":\"https://www.linkedin.com/in/other-person\",\"githubUrl\":\"https://github.com/other-person\",\"cvLink\":\"/resume.pdf\",\"workRhythm\":\"Full time\"}";
	private static final String OTHERS = "bubbles: [[131, QUALITY, Rigorous, rigorous, 0]] | steps: [[231, EDUCATION, Developer course, Campus, Eight months, 2022, 10, 2023, 6, 0]] | hobbies: [[331, Reading, Mostly novels, 0]]";
	private static final String UNCHANGED = "profile: " + List.of(STORED) + " | " + OTHERS;
	private static final String NO_PROFILE = "profile: [] | " + OTHERS;
	private static final String ACCEPTED = "204 | none | ";
	private static final String UNAVAILABLE = "503 | application/json | {\"error\":\"profile_unavailable\"}";
	private static final String INVALID_REQUEST = "400 | application/json | {\"error\":\"invalid_request\"}";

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
		jdbcTemplate.update(INSERT_BUBBLE);
		jdbcTemplate.update(INSERT_STEP);
		jdbcTemplate.update(INSERT_HOBBY);
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R42: each value read back in its own column; the id stays 1, one row only.
	@Test
	void updatesEveryFieldInItsPlace() throws Exception {
		jdbcTemplate.update(INSERT_PROFILE);

		assertEquals(ACCEPTED + " | profile: " + List.of(UPDATED), outcome(put(updated())) + " | profile: " + profile());
	}

	// R43: the rules of the constructor strip the edges, NFC the text and unify the line ends.
	@Test
	void storesNormalizedValues() throws Exception {
		jdbcTemplate.update(INSERT_PROFILE);
		Map<String, Object> body = updated();
		body.put("fullName", "\u00a0 Zoe\u0301 Martin ");
		body.put("availabilityNote", "  Apre\u0300s mars  ");
		body.put("location", " Saint-E\u0301tienne ");
		body.put("title", "\u2007De\u0301veloppeur Java\u202f");
		body.put("presentation", "  Premie\u0300re ligne\r\nSeconde ligne  ");
		body.put("email", "  other@example.org  ");
		body.put("linkedin", " https://www.linkedin.com/in/other-person ");
		body.put("githubUrl", " https://github.com/other-person ");
		body.put("cvLink", " /resume.pdf ");
		body.put("workRhythm", " Temps plein\u00a0");
		List<Object> normalized = Arrays.asList(1, "Zo\u00e9 Martin", "EMPLOYED", "UNAVAILABLE", "Apr\u00e8s mars",
				"Saint-\u00c9tienne", "D\u00e9veloppeur Java", "Premi\u00e8re ligne\nSeconde ligne", "other@example.org",
				"https://www.linkedin.com/in/other-person", "https://github.com/other-person", "/resume.pdf",
				"Temps plein");

		assertEquals(ACCEPTED + " | profile: " + List.of(normalized), outcome(put(body)) + " | profile: " + profile());
	}

	// R44: an optional value null or left out clears the old one.
	@ParameterizedTest(name = "[{index}] {0} {1}")
	@MethodSource("optionalFields")
	void clearsOptional(String field, String form) throws Exception {
		jdbcTemplate.update(INSERT_PROFILE);
		List<Object> expected = new ArrayList<>(UPDATED);
		expected.set(COLUMNS.indexOf(field), null);

		assertEquals(ACCEPTED + " | profile: " + List.of(expected),
				outcome(put(without(field, form))) + " | profile: " + profile());
	}

	// R45: a required value null or left out, the two enums included.
	@ParameterizedTest(name = "[{index}] {0} {1}")
	@MethodSource("requiredFields")
	void refusesMissingRequired(String field, String form) throws Exception {
		jdbcTemplate.update(INSERT_PROFILE);

		assertEquals(invalidContent(field, "missing") + " | " + UNCHANGED,
				outcome(put(without(field, form))) + " | " + state());
	}

	// R46: one broken rule per body, the field and the rule in the answer, never the value.
	@ParameterizedTest(name = "[{index}] {0} {2}")
	@MethodSource("brokenRules")
	void refusesBrokenRule(String field, String value, String rule) throws Exception {
		jdbcTemplate.update(INSERT_PROFILE);
		Map<String, Object> body = updated();
		body.put(field, value);

		assertEquals(invalidContent(field, rule) + " | " + UNCHANGED, outcome(put(body)) + " | " + state());
	}

	// R51: a write of the profile touches no other table, accepted or refused.
	@ParameterizedTest(name = "[{index}] {0}")
	@ValueSource(strings = {"accepted", "refused"})
	void leavesTheOtherTablesUnchanged(String kind) throws Exception {
		jdbcTemplate.update(INSERT_PROFILE);
		Map<String, Object> body = updated();
		String expected = ACCEPTED;
		if (kind.equals("refused")) {
			body.put("email", "other.example.org");
			expected = invalidContent("email", "email");
		}

		assertEquals(expected + " | " + OTHERS, outcome(put(body)) + " | " + others());
	}

	// R49: without a profile a valid body is refused, and no profile row is created.
	@Test
	void answersUnavailableWithAValidBody() throws Exception {
		assertEquals(UNAVAILABLE + " | " + NO_PROFILE, outcome(put(updated())) + " | " + state());
	}

	// R49: the absence of the profile is answered before the content rules.
	@Test
	void answersUnavailableBeforeTheContentRules() throws Exception {
		Map<String, Object> body = updated();
		body.put("email", "other.example.org");

		assertEquals(UNAVAILABLE + " | " + NO_PROFILE, outcome(put(body)) + " | " + state());
	}

	// R49: an unreadable body is answered before the absence of the profile.
	@Test
	void refusesUnreadableBodyBeforeTheProfileCheck() throws Exception {
		assertEquals(INVALID_REQUEST + " | " + NO_PROFILE,
				outcome(AdminHttp.putJson(port, PATH, "{\"fullName\":", TestJwts.valid(), csrfToken)) + " | " + state());
	}

	// R52: right after the PUT, the public read and the admin read both show B.
	@Test
	void bothReadsShowTheUpdate() throws Exception {
		jdbcTemplate.update(INSERT_PROFILE);

		int status = put(updated()).statusCode();

		assertEquals("204 | public: 200 " + UPDATED_JSON + " | admin: 200 " + UPDATED_JSON,
				status + " | public: " + profileOf(get("/api/home", false)) + " | admin: "
						+ profileOf(get("/api/admin/home", true)));
	}

	static Stream<Arguments> optionalFields() {
		return Stream.of("availabilityNote", "linkedin", "githubUrl", "cvLink", "workRhythm")
				.flatMap(field -> Stream.of(Arguments.of(field, "null"), Arguments.of(field, "absent")));
	}

	static Stream<Arguments> requiredFields() {
		return Stream.of("fullName", "status", "availability", "location", "title", "presentation", "email")
				.flatMap(field -> Stream.of(Arguments.of(field, "null"), Arguments.of(field, "absent")));
	}

	static Stream<Arguments> brokenRules() {
		return Stream.of(
				Arguments.of("fullName", "x".repeat(81), "too_long"),
				Arguments.of("location", "Lyon\nCentre", "line_break"),
				Arguments.of("title", "   ", "blank"),
				Arguments.of("presentation", "p".repeat(2001), "too_long"),
				Arguments.of("email", "other.example.org", "email"),
				Arguments.of("linkedin", "https://example.com/in/other-person", "linkedin_host"),
				Arguments.of("githubUrl", "https://gitlab.com/other-person", "github_host"),
				Arguments.of("cvLink", "/files/../resume.pdf", "relative_path"),
				Arguments.of("availabilityNote", "Not before\nMarch", "line_break"),
				Arguments.of("workRhythm", "w".repeat(201), "too_long"));
	}

	/** The 12 values of B, in a new map that a case may change. */
	private static Map<String, Object> updated() {
		Map<String, Object> body = new LinkedHashMap<>();
		for (int column = 1; column < COLUMNS.size(); column++) {
			body.put(COLUMNS.get(column), UPDATED.get(column));
		}
		return body;
	}

	/** B with one field null, or left out of the body. */
	private static Map<String, Object> without(String field, String form) {
		Map<String, Object> body = updated();
		if (form.equals("absent")) {
			body.remove(field);
		}
		else {
			body.put(field, null);
		}
		return body;
	}

	private static String invalidContent(String field, String rule) {
		return "400 | application/json | {\"error\":\"invalid_content\",\"field\":\"profile." + field + "\",\"rule\":\""
				+ rule + "\"}";
	}

	private HttpResponse<String> put(Map<String, Object> body) throws IOException, InterruptedException {
		return AdminHttp.putJson(port, PATH, MAPPER.writeValueAsString(body), TestJwts.valid(), csrfToken);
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

	/** The status, then the profile of a read, or its whole body when it has none. */
	private static String profileOf(HttpResponse<String> response) {
		String profile = response.statusCode() == 200 ? MAPPER.readTree(response.body()).path("profile").toString()
				: response.body();
		return response.statusCode() + " " + profile;
	}

	private static String outcome(HttpResponse<String> response) {
		String contentType = response.headers().firstValue("Content-Type").orElse("none");
		return response.statusCode() + " | " + contentType + " | " + response.body();
	}

	private String state() {
		return "profile: " + profile() + " | " + others();
	}

	private String profile() {
		return rows(SELECT_PROFILE).toString();
	}

	private String others() {
		return "bubbles: " + rows(SELECT_BUBBLES) + " | steps: " + rows(SELECT_STEPS) + " | hobbies: "
				+ rows(SELECT_HOBBIES);
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private List<List<Object>> rows(String sql) {
		return jdbcTemplate.queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values())).toList();
	}

}
