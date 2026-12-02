package io.github.corentinferry.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R12 and R13 of slice 9b: the passage into a block is logged by exactly one
 * fixed WARN of LoginAttemptLimiter, and the login scenario logs no
 * credential, CSRF token or client address, even with Spring Security and the
 * application at DEBUG (model: AuthLoggingTest).
 *
 * <p>The scenario stays on POST /api/auth/login: an authenticated GET
 * /api/auth/me makes Spring Security DEBUG write the client address, a LIMITE
 * guarded by SecurityLoggingLevelGuardTest (R19).
 *
 * <p>N = 3 by property; the counter is a singleton of the context, so each
 * test gets a fresh context. The clock is a MutableClock, so that a second
 * block can be reached without waiting. The failure messages name what
 * leaked, never the value itself.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
		"logging.level.org.springframework.security=DEBUG",
		"logging.level.io.github.corentinferry=DEBUG"})
@Import(MutableClockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
@ExtendWith(OutputCaptureExtension.class)
class LoginRateLimitLoggingTest {

	private static final int N = 3;
	private static final int WINDOW_MINUTES = 15;
	/** The simple name survives the abbreviation of the logger name in the console pattern. */
	private static final String LIMITER_LOGGER = "LoginAttemptLimiter";
	/** Fixed text for N = 3 and 15 minutes, the window rendered by Duration.toString. */
	private static final String BLOCK_WARNING = "Login attempts blocked: limit of 3 attempts per PT15M reached";
	/** Fixed witnesses, letters and digits only, so that a quoted prefix still holds the marker. */
	private static final String PASSWORD_MARKER = "loginlimitleakprobe";
	private static final String WITNESS_PASSWORD = PASSWORD_MARKER + "4Tz8Wq1Lm6";
	private static final String USER_MARKER = "loginlimituserprobe";
	private static final String WITNESS_USER = USER_MARKER + "9Rk3Hd5Nc2";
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

	// R12: no submitted credential, admin username, CSRF token or client address in any line.
	@Test
	void blockedLoginScenarioLogsNoCredentialTokenOrAddress(CapturedOutput output) throws Exception {
		Map<String, String> secrets = new LinkedHashMap<>();
		secrets.put("admin password", TestAdminPassword.PASSWORD);
		secrets.put("wrong admin password", WRONG_PASSWORD);
		secrets.put("admin username", TestJwts.ADMIN_USERNAME);
		secrets.put("IPv4 client address", "127.0.0.1");
		secrets.put("IPv6 client address", "0:0:0:0:0:0:0:1");

		for (int failure = 1; failure <= N; failure++) {
			String username = failure % 2 == 1 ? WITNESS_USER : TestJwts.ADMIN_USERNAME;
			assertStatus(401, loginWithRecordedCsrf(secrets, "failure " + failure, username, WITNESS_PASSWORD),
					"failure " + failure);
		}
		// The first refused attempt carries the witnesses: it is the one that enters the block.
		assertStatus(429, loginWithRecordedCsrf(secrets, "first refusal", WITNESS_USER, WITNESS_PASSWORD),
				"first refusal");
		assertStatus(429, loginWithRecordedCsrf(secrets, "wrong password refusal",
				TestJwts.ADMIN_USERNAME, WRONG_PASSWORD), "wrong password refusal");
		assertStatus(429, loginWithRecordedCsrf(secrets, "right password refusal",
				TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD), "right password refusal");

		String captured = output.getAll();
		// One assertAll, so that every absence is evaluated even when a positive witness fails:
		// an assertion that never runs proves nothing.
		List<Executable> checks = new ArrayList<>();
		// Positive witnesses: DEBUG is really captured, and so is the WARN, so the absences mean something.
		checks.add(() -> assertTrue(captured.contains("Securing POST /api/auth/login"), "Spring Security DEBUG not captured"));
		checks.add(() -> assertTrue(limiterWarnings(captured) > 0, "no WARN of " + LIMITER_LOGGER + " captured"));
		checks.add(() -> assertEquals(0, linesContaining(captured, PASSWORD_MARKER), "lines quoting the witness password"));
		checks.add(() -> assertEquals(0, linesContaining(captured, USER_MARKER), "lines quoting the witness username"));
		secrets.forEach((name, value) -> checks.add(() ->
				assertEquals(0, linesContaining(captured, value), "lines holding the " + name)));
		assertAll(checks);
	}

	// R13: no WARN while failures are only counted, one at the first refusal, none for the refusals that follow.
	@Test
	void oneWarningWhenAttemptsBecomeBlocked(CapturedOutput output) throws Exception {
		failNTimes();
		assertEquals(0, limiterWarnings(output.getAll()), "WARN after N failures, before any refusal");

		assertStatus(429, adminLogin(WRONG_PASSWORD), "first refusal");
		assertEquals(1, limiterWarnings(output.getAll()), "WARN after the first refusal");

		for (int refusal = 2; refusal <= 5; refusal++) {
			assertStatus(429, adminLogin(TestAdminPassword.PASSWORD), "refusal " + refusal);
		}
		assertEquals(1, limiterWarnings(output.getAll()), "WARN after 5 refusals of the same block");
		assertEquals(List.of(BLOCK_WARNING), limiterWarningMessages(output.getAll()), "text of the WARN");
	}

	// R13: a success that takes the N-th place is no block, so no WARN; the block that follows has its WARN.
	@Test
	void noWarningWithoutABlock(CapturedOutput output) throws Exception {
		for (int failure = 1; failure < N; failure++) {
			assertStatus(401, adminLogin(WRONG_PASSWORD), "failure " + failure + " before the success");
		}
		assertStatus(204, adminLogin(TestAdminPassword.PASSWORD), "success on the N-th place");
		for (int failure = 1; failure < N; failure++) {
			assertStatus(401, adminLogin(WRONG_PASSWORD), "failure " + failure + " after the success");
		}
		assertEquals(0, limiterWarnings(output.getAll()), "WARN without any refusal");

		assertStatus(401, adminLogin(WRONG_PASSWORD), "failure N after the success");
		assertStatus(429, adminLogin(WRONG_PASSWORD), "first refusal");
		assertEquals(1, limiterWarnings(output.getAll()), "WARN after the first refusal");
	}

	// R13: each block has its own WARN; a block in a new window is a new passage.
	@Test
	void eachNewBlockHasItsOwnWarning(CapturedOutput output) throws Exception {
		failNTimes();
		assertStatus(429, adminLogin(WRONG_PASSWORD), "first block, refusal 1");
		assertStatus(429, adminLogin(WRONG_PASSWORD), "first block, refusal 2");
		assertEquals(1, limiterWarnings(output.getAll()), "WARN after the first block");

		clock.advance(Duration.ofMinutes(WINDOW_MINUTES));
		failNTimes();
		assertEquals(1, limiterWarnings(output.getAll()), "WARN after N failures of the new window");

		assertStatus(429, adminLogin(WRONG_PASSWORD), "second block, refusal 1");
		assertStatus(429, adminLogin(WRONG_PASSWORD), "second block, refusal 2");
		assertEquals(2, limiterWarnings(output.getAll()), "WARN after the second block");
	}

	private HttpResponse<String> loginWithRecordedCsrf(Map<String, String> secrets, String step,
			String username, String password) throws Exception {
		String token = http.csrfToken();
		secrets.put("CSRF token of the " + step, token);
		return http.post(AuthHttp.LOGIN, AuthHttp.JSON, AuthHttp.loginJson(username, password), token, token);
	}

	private void failNTimes() throws Exception {
		for (int failure = 1; failure <= N; failure++) {
			assertStatus(401, adminLogin(WRONG_PASSWORD), "failure " + failure + " of " + N);
		}
	}

	private HttpResponse<String> adminLogin(String password) throws Exception {
		return http.login(AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, password));
	}

	private static long limiterWarnings(String captured) {
		return captured.lines()
				.filter(line -> line.contains(" WARN ") && line.contains(LIMITER_LOGGER))
				.count();
	}

	/** The message of each WARN of the limiter: what follows the " : " after the logger name. */
	private static List<String> limiterWarningMessages(String captured) {
		return captured.lines()
				.filter(line -> line.contains(" WARN ") && line.contains(LIMITER_LOGGER))
				.map(line -> line.substring(line.indexOf(" : ", line.indexOf(LIMITER_LOGGER)) + " : ".length()))
				.toList();
	}

	private static long linesContaining(String captured, String value) {
		return captured.lines().filter(line -> line.contains(value)).count();
	}

	private static void assertStatus(int expected, HttpResponse<String> response, String step) {
		assertEquals(expected, response.statusCode(), step + ", body: " + response.body());
	}
}
