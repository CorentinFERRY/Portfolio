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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R12: the login is protected by CSRF although it is public. Without the
 * check, a foreign page could log the browser in as the admin (login CSRF).
 *
 * <p>The negative cases already pass while the route is denied by default;
 * the positive witness, with valid credentials and a valid token, is what
 * shows that the 403 comes from CSRF and not from the route. Every negative
 * case sends valid credentials, so that a 403 cannot come from them.
 *
 * <p>A real server: the token travels as the browser carries it, from the
 * raw Set-Cookie of GET /api/auth/csrf to the cookie and header of the login.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class LoginCsrfTest {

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

	// Positive witness: GET /api/auth/csrf, then the token in cookie and header.
	@Test
	void loginWithTheTokenFromCsrfEndpointInCookieAndHeaderSucceeds() throws Exception {
		String token = http.csrfToken();

		HttpResponse<String> response = http.post(AuthHttp.LOGIN, AuthHttp.JSON, validCredentials(), token, token);

		assertEquals(204, response.statusCode(), "body: " + response.body());
	}

	@Test
	void loginWithoutCookieOrHeaderIsForbidden() throws Exception {
		assertForbiddenWithoutAuthCookie(http.post(AuthHttp.LOGIN, AuthHttp.JSON, validCredentials(), null, null));
	}

	@Test
	void loginWithCookieButNoHeaderIsForbidden() throws Exception {
		String token = http.csrfToken();

		assertForbiddenWithoutAuthCookie(http.post(AuthHttp.LOGIN, AuthHttp.JSON, validCredentials(), token, null));
	}

	// The header alone proves nothing: a cross-site attacker can set a header
	// value of its choice, not the cookie of this site.
	@Test
	void loginWithHeaderButNoCookieIsForbidden() throws Exception {
		String token = http.csrfToken();

		assertForbiddenWithoutAuthCookie(http.post(AuthHttp.LOGIN, AuthHttp.JSON, validCredentials(), null, token));
	}

	@Test
	void loginWithHeaderDifferentFromCookieIsForbidden() throws Exception {
		String cookie = http.csrfToken();
		String otherToken = http.csrfToken();

		assertForbiddenWithoutAuthCookie(
				http.post(AuthHttp.LOGIN, AuthHttp.JSON, validCredentials(), cookie, otherToken));
	}

	// Q2: the CSRF check runs before the body is read, so a broken body
	// without a token is a 403, never the 400 of an unreadable body.
	@Test
	void unreadableJsonWithoutCsrfIsForbiddenNotBadRequest() throws Exception {
		assertForbiddenWithoutAuthCookie(http.post(AuthHttp.LOGIN, AuthHttp.JSON, "{not json", null, null));
	}

	private static String validCredentials() {
		return AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD);
	}

	private static void assertForbiddenWithoutAuthCookie(HttpResponse<String> response) {
		assertAll(
				() -> assertEquals(403, response.statusCode(), "body: " + response.body()),
				() -> assertEquals(List.of(), AuthHttp.setCookies(response, AuthCookies.AUTH_COOKIE_NAME)));
	}
}
