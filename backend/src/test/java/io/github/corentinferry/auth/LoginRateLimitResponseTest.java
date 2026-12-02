package io.github.corentinferry.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R4, R6 and R17 of slice 9b: the 429 is generic, says nothing about the
 * state of the counter, and touches no cookie.
 *
 * <p>The window is set to 7 minutes, not the default 15, so that a
 * Retry-After of 420 can only come from the configuration. The clock is a
 * MutableClock, so that R6 can compare two blocked answers 10 seconds apart
 * without waiting. A real server, for the raw Set-Cookie headers.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(MutableClockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class LoginRateLimitResponseTest {

	private static final int N = 3;
	private static final int WINDOW_MINUTES = 7;
	private static final String TOO_MANY_ATTEMPTS_BODY = "{\"error\":\"too_many_attempts\"}";
	private static final String WRONG_PASSWORD = TestAdminPassword.PASSWORD + "-wrong";

	@LocalServerPort
	private int port;

	@Autowired
	private MutableClock clock;

	private AuthHttp http;

	@DynamicPropertySource
	static void credentialsAndLimit(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
		TestAdminPassword.registerHash(registry);
		registry.add("portfolio.auth.login-limit.max-failures", () -> String.valueOf(N));
		registry.add("portfolio.auth.login-limit.window-minutes", () -> String.valueOf(WINDOW_MINUTES));
	}

	@BeforeEach
	void client() {
		http = new AuthHttp(port);
	}

	// R4: the 429 is exact, and the same for an unknown user, a wrong and a right password.
	@Test
	void blockedAnswerIsGenericAndTheSameForEveryCredential() throws Exception {
		failNTimes();

		HttpResponse<String> unknownUser = http.login(AuthHttp.loginJson("unknown-admin", WRONG_PASSWORD));
		HttpResponse<String> wrongPassword = adminLogin(WRONG_PASSWORD);
		HttpResponse<String> rightPassword = adminLogin(TestAdminPassword.PASSWORD);

		assertGeneric429(unknownUser, "unknown user");
		assertGeneric429(wrongPassword, "wrong password");
		assertGeneric429(rightPassword, "right password");
		assertEquals(headersWithoutDate(unknownUser), headersWithoutDate(wrongPassword), "unknown user vs wrong password");
		assertEquals(headersWithoutDate(unknownUser), headersWithoutDate(rightPassword), "unknown user vs right password");
	}

	// R6: the last counted failure looks like the first one, and no header counts down.
	@Test
	void countedFailuresDoNotRevealTheCounter() throws Exception {
		HttpResponse<String> first = adminLogin(WRONG_PASSWORD);
		for (int attempt = 2; attempt < N; attempt++) {
			adminLogin(WRONG_PASSWORD);
		}
		HttpResponse<String> last = adminLogin(WRONG_PASSWORD);

		assertEquals(401, first.statusCode(), "first failure, body: " + first.body());
		assertEquals(401, last.statusCode(), "failure N, body: " + last.body());
		assertEquals(headersWithoutDate(first), headersWithoutDate(last), "headers of failures 1 and N");
		assertTrue(headersWithoutDate(last).keySet().stream()
						.noneMatch(name -> name.toLowerCase(Locale.ROOT).startsWith("x-ratelimit")),
				"rate limit headers: " + last.headers().map().keySet());
		// Positive witness: failure N was indeed the last one before the block.
		assertEquals(429, adminLogin(WRONG_PASSWORD).statusCode(), "attempt N + 1");
	}

	// R6: two blocked answers 10 seconds apart are identical, Retry-After included.
	@Test
	void blockedAnswersDoNotCountDown() throws Exception {
		failNTimes();

		HttpResponse<String> before = adminLogin(WRONG_PASSWORD);
		clock.advance(Duration.ofSeconds(10));
		HttpResponse<String> after = adminLogin(WRONG_PASSWORD);

		assertGeneric429(before, "first blocked answer");
		assertGeneric429(after, "blocked answer 10 s later");
		assertEquals(headersWithoutDate(before), headersWithoutDate(after), "headers 10 s apart");
	}

	// R17: the 429 neither rotates the CSRF token nor touches the auth cookie.
	@Test
	void blockedAnswerTouchesNoCookie() throws Exception {
		failNTimes();

		HttpResponse<String> response = adminLogin(TestAdminPassword.PASSWORD);

		assertEquals(429, response.statusCode(), "body: " + response.body());
		assertAll(
				() -> assertEquals(List.of(), AuthHttp.setCookies(response, AuthCookies.CSRF_COOKIE_NAME), "CSRF cookie"),
				() -> assertEquals(List.of(), AuthHttp.setCookies(response, AuthCookies.AUTH_COOKIE_NAME), "auth cookie"));
	}

	private void assertGeneric429(HttpResponse<String> response, String label) {
		assertEquals(429, response.statusCode(), label + ", body: " + response.body());
		assertAll(label,
				() -> assertEquals(TOO_MANY_ATTEMPTS_BODY, response.body(), "body"),
				() -> assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith(AuthHttp.JSON),
						"Content-Type: " + response.headers().allValues("Content-Type")),
				() -> assertEquals(List.of(String.valueOf(WINDOW_MINUTES * 60)),
						response.headers().allValues("Retry-After"), "Retry-After"),
				() -> assertEquals(List.of(), response.headers().allValues("WWW-Authenticate"), "WWW-Authenticate"),
				() -> assertEquals(List.of(), response.headers().allValues("Set-Cookie"), "Set-Cookie"));
	}

	private void failNTimes() throws Exception {
		for (int attempt = 1; attempt <= N; attempt++) {
			HttpResponse<String> response = adminLogin(WRONG_PASSWORD);
			assertEquals(401, response.statusCode(), "failure " + attempt + " of " + N + ", body: " + response.body());
		}
	}

	private HttpResponse<String> adminLogin(String password) throws Exception {
		return http.login(AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, password));
	}

	/** Every header but Date, the only one allowed to differ between two answers. */
	private static Map<String, List<String>> headersWithoutDate(HttpResponse<?> response) {
		Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		headers.putAll(response.headers().map());
		headers.remove("Date");
		return headers;
	}
}
