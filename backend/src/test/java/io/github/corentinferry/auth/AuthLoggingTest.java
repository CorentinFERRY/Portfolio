package io.github.corentinferry.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R19: no password, JWT or cookie value reaches the logs, even with Spring
 * Security and the application at DEBUG, and even for requests that fail:
 * wrong password, missing CSRF, unreadable body, oversized password.
 *
 * <p>Spring MVC stays at its configured level: at DEBUG it logs the parser
 * message of an unreadable body, which quotes its content. That LIMITE is
 * characterized by {@link WebDebugLoggingLimitTest} and guarded by
 * {@link io.github.corentinferry.config.WebLoggingLevelGuardTest}.
 *
 * <p>The failure messages name what leaked, never the value itself.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
		"logging.level.org.springframework.security=DEBUG",
		"logging.level.io.github.corentinferry=DEBUG"})
@Import(FixedClockConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class AuthLoggingTest {

	private static final String WRONG_PASSWORD = TestAdminPassword.PASSWORD + "-wrong";
	private static final String JWT_PREFIX = "eyJ";
	/**
	 * Starts the fixed witness password of the unreadable body. A parser may
	 * quote only a prefix of an unquoted token: the random password can hold a
	 * "-" that ends the token, so searching it whole would miss the leak.
	 */
	private static final String WITNESS_MARKER = "authlogleakprobe";
	/** Letters and digits only, so a parser reads it as one token. */
	private static final String WITNESS_PASSWORD = WITNESS_MARKER + "7Qm2Xv9Kp4";
	/** Fixed witness of an unknown username, letters and digits only, never random. */
	private static final String UNKNOWN_USER_MARKER = "authloguserprobe";
	private static final String UNKNOWN_USER = UNKNOWN_USER_MARKER + "5Bn8Jc3Vx1";

	@LocalServerPort
	private int port;

	@DynamicPropertySource
	static void credentials(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
		TestAdminPassword.registerHash(registry);
	}

	@Test
	void authFlowLogsNoPasswordJwtOrCookieValue(CapturedOutput output) throws Exception {
		AuthHttp http = new AuthHttp(port);
		Map<String, String> secrets = new LinkedHashMap<>();
		secrets.put("admin password", TestAdminPassword.PASSWORD);
		secrets.put("wrong password", WRONG_PASSWORD);

		String loginCsrf = http.csrfToken();
		secrets.put("CSRF token of the login", loginCsrf);
		HttpResponse<String> login = http.post(AuthHttp.LOGIN, AuthHttp.JSON,
				AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD), loginCsrf, loginCsrf);
		assertEquals(204, login.statusCode(), "precondition, login body: " + login.body());
		String jwt = AuthHttp.setCookie(login, AuthCookies.AUTH_COOKIE_NAME)
				.map(AuthHttp::cookieValue)
				.orElseThrow(() -> new AssertionError("precondition, no auth cookie"));
		secrets.put("auth cookie value", jwt);

		assertStatus(200, http.getWithAuthCookie(AuthHttp.ME, jwt));

		String logoutCsrf = http.csrfToken();
		secrets.put("CSRF token of the logout", logoutCsrf);
		assertStatus(204, http.postWithCookies(AuthHttp.LOGOUT, logoutCsrf,
				AuthHttp.cookie(AuthCookies.AUTH_COOKIE_NAME, jwt),
				AuthHttp.cookie(AuthCookies.CSRF_COOKIE_NAME, logoutCsrf)));

		assertStatus(401, http.login(AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, WRONG_PASSWORD)));
		assertStatus(403, http.post(AuthHttp.LOGIN, AuthHttp.JSON,
				AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD), null, null));
		// An unquoted token: a JSON parser that quotes the offending token in its
		// error message would put the password, or a prefix of it, in that message.
		assertStatus(400, http.postWithCsrf(AuthHttp.LOGIN, AuthHttp.JSON,
				"{\"username\":\"" + TestJwts.ADMIN_USERNAME + "\",\"password\":x" + WITNESS_PASSWORD + "}"));
		assertStatus(401, http.login(AuthHttp.loginJson(TestJwts.ADMIN_USERNAME,
				TestAdminPassword.PASSWORD + "x".repeat(72))));

		String captured = output.getAll();
		// Positive witnesses: Spring Security DEBUG is really captured, so the
		// absences below mean something.
		assertAll(
				() -> assertTrue(captured.contains("Securing POST /api/auth/login"), "Spring Security DEBUG not captured"),
				() -> assertTrue(captured.contains("Securing POST /api/auth/logout"), "logout DEBUG not captured"));
		assertAll(secrets.entrySet().stream().map(secret -> () ->
				assertFalse(captured.contains(secret.getValue()), secret.getKey() + " found in the output")));
		assertFalse(captured.contains(JWT_PREFIX), "a JWT-like value (" + JWT_PREFIX + ") found in the output");
		assertEquals(0, captured.lines().filter(line -> line.contains(WITNESS_MARKER)).count(),
				"lines quoting the witness password of the unreadable body");
	}

	/**
	 * At DEBUG, Spring Security's DaoAuthenticationProvider quotes the username
	 * it fails to find, and a submitted username may be a password typed in the
	 * wrong field. Searched by its marker, so that a quoted part is found too.
	 */
	@Test
	void unknownUsernameNeverReachesTheLogs(CapturedOutput output) throws Exception {
		AuthHttp http = new AuthHttp(port);

		assertStatus(401, http.login(AuthHttp.loginJson(UNKNOWN_USER, WRONG_PASSWORD)));

		String captured = output.getAll();
		assertAll(
				() -> assertTrue(captured.contains("Securing POST /api/auth/login"), "Spring Security DEBUG not captured"),
				() -> assertEquals(0, captured.lines().filter(line -> line.contains(UNKNOWN_USER_MARKER)).count(),
						"lines quoting the witness unknown username"));
	}

	private static void assertStatus(int expected, HttpResponse<String> response) {
		assertEquals(expected, response.statusCode(), "precondition, body: " + response.body());
	}
}
