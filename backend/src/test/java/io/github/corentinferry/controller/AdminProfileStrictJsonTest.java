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

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R47 and R48 of slice 11d: the body of PUT /api/admin/home/profile is read
 * with the strict JSON settings, on the real endpoint, over real HTTP.
 *
 * <p>Each refused body has one defect only, the rest of it being the valid
 * body B: otherwise the cause of the refusal would not be known. Every case
 * answers the generic 400 invalid_request, and the stored profile stays as it
 * was, in one assertion over one neutral text: status, Content-Type, body,
 * then the profile row.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AdminProfileStrictJsonTest {

	private static final String PATH = "/api/admin/home/profile";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_LATER', 'From September', 'Nantes', 'Backend developer', 'First line' || CHAR(10) || 'Second line', 'someone@example.com', 'https://www.linkedin.com/in/someone', 'https://github.com/someone', '/cv.pdf', 'Two weeks at school, two weeks at work')";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final String UNCHANGED = "[[1, Someone Example, SEEKING_JOB, AVAILABLE_LATER, From September, Nantes, Backend developer, First line\nSecond line, someone@example.com, https://www.linkedin.com/in/someone, https://github.com/someone, /cv.pdf, Two weeks at school, two weeks at work]]";
	private static final String REFUSED = "400 | application/json | {\"error\":\"invalid_request\"} | profile: " + UNCHANGED;

	/** B, valid: each case below changes one fragment of it. */
	private static final String VALID = """
			{"fullName": "Other Person", "status": "EMPLOYED", "availability": "UNAVAILABLE",
			 "availabilityNote": "Not before March", "location": "Lyon", "title": "Java engineer",
			 "presentation": "Third line\\nFourth line", "email": "other@example.org",
			 "linkedin": "https://www.linkedin.com/in/other-person", "githubUrl": "https://github.com/other-person",
			 "cvLink": "/resume.pdf", "workRhythm": "Full time"}""";
	private static final String UNKNOWN_FIELD =
			changed("\"workRhythm\": \"Full time\"", "\"workRhythm\": \"Full time\", \"extra\": \"x\"");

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
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R47
	@ParameterizedTest(name = "[{index}] {0}")
	@MethodSource("refusedBodies")
	void refuses(String defect, String body) throws Exception {
		assertEquals(REFUSED, outcome(send(body, "application/json")) + " | profile: " + profile());
	}

	// R48: the strict converter reads application/*+json too, so the unknown field is refused there as well.
	@Test
	void readsMergePatchJsonStrictly() throws Exception {
		assertEquals(REFUSED, outcome(send(UNKNOWN_FIELD, "application/merge-patch+json")) + " | profile: " + profile());
	}

	// R48: a valid body, but not sent as JSON.
	@Test
	void refusesTextPlain() throws Exception {
		assertEquals(REFUSED, outcome(send(VALID, "text/plain")) + " | profile: " + profile());
	}

	// R48: a valid body, without Content-Type.
	@Test
	void refusesMissingContentType() throws Exception {
		assertEquals(REFUSED, outcome(send(VALID, null)) + " | profile: " + profile());
	}

	static Stream<Arguments> refusedBodies() {
		return Stream.of(
				Arguments.of("unknown field", UNKNOWN_FIELD),
				Arguments.of("duplicate key",
						changed("\"title\": \"Java engineer\"", "\"title\": \"Java engineer\", \"title\": \"Other title\"")),
				Arguments.of("number for an enum", changed("\"status\": \"EMPLOYED\"", "\"status\": 3")),
				Arguments.of("unknown enum", changed("\"status\": \"EMPLOYED\"", "\"status\": \"RETIRED\"")),
				Arguments.of("enum in lower case", changed("\"status\": \"EMPLOYED\"", "\"status\": \"employed\"")),
				Arguments.of("empty text for an enum", changed("\"status\": \"EMPLOYED\"", "\"status\": \"\"")),
				Arguments.of("number for a text", changed("\"location\": \"Lyon\"", "\"location\": 69")),
				Arguments.of("empty body", ""),
				Arguments.of("null", "null"),
				Arguments.of("array", "[]"));
	}

	/** B with one fragment replaced; a fragment that is not in B stops the class before any case runs. */
	private static String changed(String fragment, String replacement) {
		if (!VALID.contains(fragment)) {
			throw new IllegalStateException("fragment not in the valid body: " + fragment);
		}
		return VALID.replace(fragment, replacement);
	}

	private HttpResponse<String> send(String body, String contentType) throws IOException, InterruptedException {
		return AdminHttp.put(port, PATH, body, contentType, TestJwts.valid(), csrfToken);
	}

	private static String outcome(HttpResponse<String> response) {
		String contentType = response.headers().firstValue("Content-Type").orElse("none");
		return response.statusCode() + " | " + contentType + " | " + response.body();
	}

	private String profile() {
		return jdbcTemplate.queryForList(SELECT_PROFILE).stream().map(row -> new ArrayList<>(row.values())).toList()
				.toString();
	}

}
