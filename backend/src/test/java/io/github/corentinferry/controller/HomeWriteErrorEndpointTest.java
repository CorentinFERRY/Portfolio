package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import testsupport.HomeWriteProbeController;
import testsupport.HomeWriteUnmarkedProbeController;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R2 to R7, R9, R10 and R12 of slice 11d: the answer a client gets when a
 * write of the home content is refused. A real server is used, not MockMvc:
 * MockMvc rethrows an exception that no handler takes, while a client gets
 * the error dispatch of the container (R4, R10).
 *
 * <p>Each case is one assertion over one neutral text, status, Content-Type
 * and body together, so that the body is compared exactly and the witness of
 * the probe is masked in any failure message.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import({FixedClockConfig.class, HomeWriteProbeController.class, HomeWriteUnmarkedProbeController.class})
class HomeWriteErrorEndpointTest {

	private static final String INTERNAL_ERROR = "500 | application/json | {\"error\":\"internal_error\"}";
	private static final String DUPLICATE_BUBBLE = "409 | application/json | {\"error\":\"duplicate_bubble\"}";
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(HomeWriteProbeController.WITNESS) + "|" + Pattern.quote(HomeWriteProbeController.MARKER)
					+ "|" + Pattern.quote(HomeWriteProbeController.FRAGMENT),
			Pattern.CASE_INSENSITIVE);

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
		csrfToken = AdminHttp.csrfToken(port);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	@Test
	void contentRuleViolationIsInvalidContent() throws Exception {
		assertEquals("400 | application/json | {\"error\":\"invalid_content\",\"field\":\"bubble.label\",\"rule\":\"too_long\"}",
				outcome(probe("label-too-long")));
	}

	@Test
	void anotherViolationGivesItsOwnFieldAndRule() throws Exception {
		assertEquals(
				"400 | application/json | {\"error\":\"invalid_content\",\"field\":\"hobby.title\",\"rule\":\"line_break\"}",
				outcome(probe("title-line-break")));
	}

	@Test
	void plainIllegalArgumentIsNotInvalidContent() throws Exception {
		HttpResponse<String> response = probe("illegal-argument");

		assertEquals("500, invalid_content: false",
				response.statusCode() + ", invalid_content: " + response.body().contains("invalid_content"));
	}

	@Test
	void duplicateBubbleIsAConflict() throws Exception {
		assertEquals(DUPLICATE_BUBBLE, outcome(probe("duplicate-bubble")));
	}

	@Test
	void duplicateBubbleThroughTheEntityManagerIsAConflict() throws Exception {
		assertEquals(DUPLICATE_BUBBLE, outcome(probe("duplicate-bubble-entity-manager")));
	}

	@Test
	void secondProfileIsAnInternalError() throws Exception {
		assertEquals(INTERNAL_ERROR, outcome(probe("second-profile")));
	}

	@Test
	void valueTooLongIsAnInternalError() throws Exception {
		assertEquals(INTERNAL_ERROR, outcome(probe("value-too-long")));
	}

	@Test
	void badGrammarIsAnInternalError() throws Exception {
		assertEquals(INTERNAL_ERROR, outcome(probe("bad-grammar")));
	}

	@Test
	void emptyResultIsAnInternalError() throws Exception {
		assertEquals(INTERNAL_ERROR, outcome(probe("empty-result")));
	}

	@Test
	void otherPersistenceFailureIsAnInternalError() throws Exception {
		assertEquals(INTERNAL_ERROR, outcome(probe("persistence-bad-grammar")));
	}

	@Test
	void unmarkedControllerKeepsTheDefaultHandling() throws Exception {
		HttpResponse<String> response = post(HomeWriteUnmarkedProbeController.PATH);

		assertEquals("500, internal_error: false",
				response.statusCode() + ", internal_error: " + response.body().contains("internal_error"));
	}

	private static String outcome(HttpResponse<String> response) {
		String contentType = response.headers().firstValue("Content-Type").orElse("none");
		return response.statusCode() + " | " + contentType + " | " + masked(response.body());
	}

	private static String masked(String text) {
		return SECRETS.matcher(String.valueOf(text)).replaceAll("<witness>");
	}

	private HttpResponse<String> probe(String refusal) throws IOException, InterruptedException {
		return post(HomeWriteProbeController.PATH + refusal);
	}

	private HttpResponse<String> post(String path) throws IOException, InterruptedException {
		return AdminHttp.post(port, path, TestJwts.valid(), csrfToken);
	}

}
