package io.github.corentinferry.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R18: a successful login and a logout clear the CSRF cookie, so the browser
 * drops the token it held and the frontend fetches a new one from
 * GET /api/auth/csrf.
 *
 * <p>The repository keeps no state: the server only compares the cookie with
 * the header. The tests therefore model the browser jar by hand (the JDK
 * CookieManager sends no Secure cookie over http://localhost), and C5 freezes
 * the resulting limit.
 *
 * <p>A real server: Max-Age=0 and SameSite are read on the raw Set-Cookie
 * header.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class CsrfRotationTest {

	@LocalServerPort
	private int port;

	private AuthHttp http;

	@DynamicPropertySource
	static void credentials(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
		TestAdminPassword.registerHash(registry);
	}

	@BeforeEach
	void client() {
		http = new AuthHttp(port);
	}

	// C1
	@Test
	void successfulLoginClearsTheCsrfCookieWithItsIssuedAttributes() throws Exception {
		String issued = http.csrfSetCookie();
		String token = AuthHttp.cookieValue(issued);

		HttpResponse<String> login = login(token, token);

		assertEquals(204, login.statusCode(), "body: " + login.body());
		assertClearsTheIssuedCsrfCookie(login, issued);
	}

	// C2
	@Test
	void logoutClearsTheCsrfCookieWithItsIssuedAttributes() throws Exception {
		String issued = http.csrfSetCookie();
		String token = AuthHttp.cookieValue(issued);

		HttpResponse<String> logout = http.postWithCookies(AuthHttp.LOGOUT, token, csrfCookie(token));

		assertEquals(204, logout.statusCode(), "body: " + logout.body());
		assertClearsTheIssuedCsrfCookie(logout, issued);
	}

	// C3: the decided scenario, login, new token, logout with the new token.
	@Test
	void afterLoginTheFrontendFetchesANewTokenAndLogsOutWithIt() throws Exception {
		String oldToken = http.csrfToken();
		HttpResponse<String> login = login(oldToken, oldToken);
		assertEquals(204, login.statusCode(), "precondition, login body: " + login.body());
		String auth = authCookie(login);

		String newToken = http.csrfToken();
		HttpResponse<String> logout = http.postWithCookies(AuthHttp.LOGOUT, newToken, auth, csrfCookie(newToken));

		assertNotEquals(oldToken, newToken);
		assertEquals(204, logout.statusCode(), "body: " + logout.body());
	}

	// C4: the jar holds the new cookie, a stale script sends the old header.
	@Test
	void oldTokenInHeaderWithTheNewCookieIsForbidden() throws Exception {
		String oldToken = http.csrfToken();
		HttpResponse<String> login = login(oldToken, oldToken);
		assertEquals(204, login.statusCode(), "precondition, login body: " + login.body());
		String auth = authCookie(login);
		String newToken = http.csrfToken();

		HttpResponse<String> logout = http.postWithCookies(AuthHttp.LOGOUT, oldToken, auth, csrfCookie(newToken));

		assertForbiddenWithoutClearing(logout);
	}

	// C4b: right after the login the jar holds no CSRF cookie at all.
	@Test
	void oldTokenInHeaderWithoutCookieAfterLoginIsForbidden() throws Exception {
		String oldToken = http.csrfToken();
		HttpResponse<String> login = login(oldToken, oldToken);
		assertEquals(204, login.statusCode(), "precondition, login body: " + login.body());
		assertClearsTheCsrfCookie(login);

		HttpResponse<String> logout = http.postWithCookies(AuthHttp.LOGOUT, oldToken, authCookie(login));

		assertForbiddenWithoutClearing(logout);
	}

	// C5, characterization, LIMITE of ADR 0012: stateless double-submit. A
	// client that ignores the clearing cookie and sends the old pair is still
	// accepted. A foreign site cannot read the cookie, so it cannot do this.
	@Test
	void oldCookieAndOldHeaderAreStillAcceptedAfterRotation() throws Exception {
		String oldToken = http.csrfToken();
		HttpResponse<String> login = login(oldToken, oldToken);
		assertEquals(204, login.statusCode(), "precondition, login body: " + login.body());
		assertClearsTheCsrfCookie(login);

		HttpResponse<String> logout = http.postWithCookies(AuthHttp.LOGOUT, oldToken, csrfCookie(oldToken));

		assertEquals(204, logout.statusCode(), "body: " + logout.body());
	}

	// C6 (Q2): a failed login changes nothing, so the token is kept and the
	// frontend can retry without fetching a new one.
	@Test
	void failedLoginDoesNotTouchTheCsrfCookie() throws Exception {
		String token = http.csrfToken();

		HttpResponse<String> login = http.post(AuthHttp.LOGIN, AuthHttp.JSON,
				AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD + "-wrong"), token, token);

		assertEquals(401, login.statusCode(), "body: " + login.body());
		assertEquals(List.of(), AuthHttp.setCookies(login, AuthCookies.CSRF_COOKIE_NAME));
	}

	private HttpResponse<String> login(String csrfCookie, String csrfHeader) throws Exception {
		return http.post(AuthHttp.LOGIN, AuthHttp.JSON,
				AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD), csrfCookie, csrfHeader);
	}

	private static String authCookie(HttpResponse<String> login) {
		String setCookie = AuthHttp.setCookie(login, AuthCookies.AUTH_COOKIE_NAME)
				.orElseThrow(() -> new AssertionError("precondition, no auth cookie: " + login.headers()));
		return AuthHttp.cookie(AuthCookies.AUTH_COOKIE_NAME, AuthHttp.cookieValue(setCookie));
	}

	private static String csrfCookie(String token) {
		return AuthHttp.cookie(AuthCookies.CSRF_COOKIE_NAME, token);
	}

	/** One clearing CSRF cookie whose attributes are those of the issued one. */
	private static void assertClearsTheIssuedCsrfCookie(HttpResponse<String> response, String issued) {
		String cleared = assertClearsTheCsrfCookie(response);
		assertEquals(AuthHttp.attributesWithoutLifetime(issued), AuthHttp.attributesWithoutLifetime(cleared),
				"issued: " + issued + " / cleared: " + cleared);
	}

	/**
	 * Exactly one CSRF Set-Cookie: with two, the state of the browser would
	 * depend on their order. Absolute checks on top of the comparison with the
	 * issued cookie, which would not see a drift common to both.
	 *
	 * <p>The repository writes the cookie through the container, which renders
	 * a deletion as an Expires in the past without Max-Age (observed on the
	 * default logout). Unlike the auth cookie, Max-Age=0 is therefore not
	 * required; a positive Max-Age would keep the cookie, so none is allowed.
	 */
	private static String assertClearsTheCsrfCookie(HttpResponse<String> response) {
		List<String> csrfCookies = AuthHttp.setCookies(response, AuthCookies.CSRF_COOKIE_NAME);
		assertEquals(1, csrfCookies.size(), "CSRF Set-Cookie headers: " + csrfCookies);
		String setCookie = csrfCookies.getFirst();
		List<String> attributes = AuthHttp.attributes(setCookie);
		Optional<Instant> expires = AuthHttp.expires(setCookie);
		assertAll(
				() -> assertEquals("", AuthHttp.cookieValue(setCookie), "the cleared cookie must be empty"),
				() -> assertTrue(expires.isPresent(), "Expires missing: " + attributes),
				() -> expires.ifPresent(instant -> assertTrue(instant.isBefore(Instant.now()),
						"Expires must be in the past: " + instant)),
				() -> assertTrue(attributes.stream()
								.filter(attribute -> attribute.startsWith("max-age="))
								.allMatch(attribute -> Long.parseLong(attribute.substring("max-age=".length())) <= 0),
						"no positive Max-Age allowed: " + attributes),
				() -> assertTrue(attributes.contains("secure"), "Secure missing: " + attributes),
				() -> assertTrue(attributes.contains("samesite=strict"), "SameSite=Strict missing: " + attributes),
				() -> assertTrue(attributes.contains("path=/"), "Path=/ missing: " + attributes),
				() -> assertTrue(attributes.stream().noneMatch(attribute -> attribute.startsWith("domain")),
						"a __Host- cookie must have no Domain: " + attributes),
				() -> assertFalse(attributes.contains("httponly"), "the frontend must read the token: " + attributes));
		return setCookie;
	}

	private static void assertForbiddenWithoutClearing(HttpResponse<String> response) {
		assertAll(
				() -> assertEquals(403, response.statusCode(), "body: " + response.body()),
				() -> assertEquals(List.of(), AuthHttp.setCookies(response, AuthCookies.AUTH_COOKIE_NAME),
						"a refused logout must not touch the auth cookie"));
	}
}
