package io.github.corentinferry.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R1, R3, R7, R14, R15, R18 and the guard G1 of slice 9b: which answers
 * count against the login limit, and what the limit does once reached.
 *
 * <p>The limit is brought back to N = 3 by property, over the 100 of
 * application-test.yml. The counter is a singleton of the context, so each
 * test gets a fresh context. A real server, so that CSRF goes through the
 * same token exchange as in the browser.
 *
 * <p>Each scenario that expects no block ends on a positive witness, the
 * block itself: without it, a login that never blocks would pass.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class LoginRateLimitTest {

	private static final int N = 3;
	private static final String UNKNOWN_USER = "unknown-admin";
	private static final String WRONG_PASSWORD = TestAdminPassword.PASSWORD + "-wrong";

	@LocalServerPort
	private int port;

	private AuthHttp http;

	@DynamicPropertySource
	static void credentialsAndLimit(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
		TestAdminPassword.registerHash(registry);
		registry.add("portfolio.auth.login-limit.max-failures", () -> String.valueOf(N));
	}

	@BeforeEach
	void client() {
		http = new AuthHttp(port);
	}

	// R1: the N-th failure still gets 401, the next attempt gets 429, and so does the one after.
	@Test
	void attemptAfterNFailuresIsRefusedWith429() throws Exception {
		failNTimesAsAdmin();

		assertStatus(429, adminLogin(WRONG_PASSWORD), "attempt N + 1");
		assertStatus(429, adminLogin(WRONG_PASSWORD), "attempt N + 2");
	}

	// R3: during the block, the right password gets 429 and no auth cookie.
	@Test
	void rightPasswordIsRefusedDuringTheBlock() throws Exception {
		failNTimesAsAdmin();

		HttpResponse<String> response = adminLogin(TestAdminPassword.PASSWORD);

		assertStatus(429, response, "right password during the block");
		assertEquals(List.of(), AuthHttp.setCookies(response, AuthCookies.AUTH_COOKIE_NAME), "auth cookie");
	}

	// R7: unknown usernames count exactly like the admin, alone or mixed with admin failures.
	@ParameterizedTest(name = "{0}")
	@MethodSource("failureSequences")
	void unknownUsernamesCountLikeTheAdmin(String description, List<String> usernames) throws Exception {
		for (int attempt = 1; attempt <= usernames.size(); attempt++) {
			assertStatus(401, http.login(AuthHttp.loginJson(usernames.get(attempt - 1), WRONG_PASSWORD)),
					"failure " + attempt + " of " + description);
		}

		assertStatus(429, adminLogin(WRONG_PASSWORD), "attempt after " + description);
	}

	static Stream<Arguments> failureSequences() {
		return Stream.of(
				Arguments.of("N unknown usernames", List.of(UNKNOWN_USER, UNKNOWN_USER, UNKNOWN_USER)),
				Arguments.of("unknown, admin, unknown", List.of(UNKNOWN_USER, TestJwts.ADMIN_USERNAME, UNKNOWN_USER)));
	}

	// R14: a success resets the counter: after it, N new failures fit before the block.
	@Test
	void successResetsTheCounter() throws Exception {
		for (int attempt = 1; attempt <= N - 1; attempt++) {
			assertStatus(401, adminLogin(WRONG_PASSWORD), "failure " + attempt + " before the success");
		}
		assertStatus(204, adminLogin(TestAdminPassword.PASSWORD), "success");

		failNTimesAsAdmin();
		assertStatus(429, adminLogin(WRONG_PASSWORD), "attempt after N failures following the success");
	}

	// R15: a 400 invalid_request takes no attempt.
	@Test
	void unreadableBodiesTakeNoAttempt() throws Exception {
		for (int attempt = 1; attempt <= N + 5; attempt++) {
			assertStatus(400, http.postWithCsrf(AuthHttp.LOGIN, AuthHttp.JSON, "{"), "unreadable body " + attempt);
		}
		assertStatus(204, adminLogin(TestAdminPassword.PASSWORD), "valid login after N + 5 unreadable bodies");

		failNTimesAsAdmin();
		assertStatus(429, adminLogin(WRONG_PASSWORD), "attempt after N failures");
	}

	// R18: a malformed body gets the 401 of a wrong password, and counts like one.
	@ParameterizedTest(name = "{0}")
	@MethodSource("malformedBodies")
	void malformedBodiesCountLikeAWrongPassword(String description, String body) throws Exception {
		for (int attempt = 1; attempt <= N; attempt++) {
			assertStatus(401, http.login(body), description + ", failure " + attempt);
		}

		assertStatus(429, adminLogin(WRONG_PASSWORD), "attempt after N bodies with " + description);
	}

	static Stream<Arguments> malformedBodies() {
		return Stream.of(
				Arguments.of("missing password", "{\"username\":\"" + TestJwts.ADMIN_USERNAME + "\"}"),
				Arguments.of("password over 72 bytes",
						AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, "p".repeat(73))));
	}

	// G1, non-regression: a CSRF refusal never reaches the controller, so it takes no attempt.
	@Test
	void csrfRefusalsTakeNoAttempt() throws Exception {
		String body = AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, WRONG_PASSWORD);
		for (int attempt = 1; attempt <= N + 5; attempt++) {
			assertStatus(403, http.post(AuthHttp.LOGIN, AuthHttp.JSON, body, null, null), "CSRF refusal " + attempt);
		}

		assertStatus(204, adminLogin(TestAdminPassword.PASSWORD), "valid login after N + 5 CSRF refusals");
	}

	private void failNTimesAsAdmin() throws Exception {
		for (int attempt = 1; attempt <= N; attempt++) {
			assertStatus(401, adminLogin(WRONG_PASSWORD), "failure " + attempt + " of " + N);
		}
	}

	private HttpResponse<String> adminLogin(String password) throws Exception {
		return http.login(AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, password));
	}

	private static void assertStatus(int expected, HttpResponse<String> response, String step) {
		assertEquals(expected, response.statusCode(), step + ", body: " + response.body());
	}
}
