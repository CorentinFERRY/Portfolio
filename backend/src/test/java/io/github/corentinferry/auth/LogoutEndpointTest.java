package io.github.corentinferry.auth;

import com.nimbusds.jwt.JWTClaimsSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R17: POST /api/auth/logout with a valid CSRF token answers 204 and clears
 * the auth cookie, whatever cookie the browser holds; without a valid CSRF
 * token it is refused and the cookie is left alone.
 *
 * <p>A real server: Max-Age=0 and SameSite are read on the raw Set-Cookie
 * header. The clearing cookie is compared with the cookie a real login
 * issued, because the browser deletes a cookie only when name, Path and
 * Domain match, and rejects a __Host- cookie without Secure or with a Domain.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class LogoutEndpointTest {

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

	// L1
	@Test
	void logoutWithCsrfAnswersNoContentWithEmptyBody() throws Exception {
		HttpResponse<String> response = logoutWithCsrf(authCookie(issuedAuthSetCookie()));

		assertEquals(204, response.statusCode(), "body: " + response.body());
		assertEquals("", response.body());
	}

	// L2: same name, same attributes as the issued cookie, empty value, Max-Age=0.
	@Test
	void logoutClearsTheAuthCookieWithTheAttributesOfTheIssuedCookie() throws Exception {
		String issued = issuedAuthSetCookie();

		HttpResponse<String> response = logoutWithCsrf(authCookie(issued));

		assertEquals(204, response.statusCode(), "body: " + response.body());
		String cleared = singleAuthSetCookie(response);
		assertEquals(AuthHttp.attributesWithoutLifetime(issued), AuthHttp.attributesWithoutLifetime(cleared),
				"issued: " + issued + " / cleared: " + cleared);
		assertClearingAuthCookie(cleared);
	}

	// L3: idempotent, the browser may hold no cookie any more.
	@Test
	void logoutWithoutAuthCookieStillAnswersNoContentAndClearsTheCookie() throws Exception {
		HttpResponse<String> response = logoutWithCsrf();

		assertEquals(204, response.statusCode(), "body: " + response.body());
		assertClearingAuthCookie(singleAuthSetCookie(response));
	}

	static Stream<Arguments> unusableAuthCookies() {
		JWTClaimsSet expired = TestJwts.validClaims()
				.issueTime(Date.from(TestJwts.NOW.minusSeconds(120)))
				.expirationTime(Date.from(TestJwts.NOW.minusSeconds(60)))
				.build();
		return Stream.of(
				Arguments.of("forged payload", TestJwts.tamperedPayload(
						TestJwts.validClaims().subject("someone-else").build())),
				Arguments.of("expired", TestJwts.hs256(expired)),
				Arguments.of("signed with another key", TestJwts.hs256WithAnotherKey(TestJwts.validClaims().build())),
				Arguments.of("not a jwt", "not-a-jwt"));
	}

	// L4: logout reads no token, so an unusable cookie cannot turn it into a 401
	// and leave the browser stuck with that cookie.
	@ParameterizedTest(name = "{0}")
	@MethodSource("unusableAuthCookies")
	void logoutWithUnusableAuthCookieAnswersNoContentAndClearsIt(String description, String token)
			throws Exception {
		HttpResponse<String> response = logoutWithCsrf(AuthHttp.cookie(AuthCookies.AUTH_COOKIE_NAME, token));

		assertEquals(204, response.statusCode(), "body: " + response.body());
		assertClearingAuthCookie(singleAuthSetCookie(response));
	}

	// L5: logout CSRF would let a foreign page log the admin out.
	@Test
	void logoutWithoutCsrfCookieOrHeaderIsForbidden() throws Exception {
		String auth = authCookie(issuedAuthSetCookie());

		assertForbiddenWithoutClearing(http.postWithCookies(AuthHttp.LOGOUT, null, auth));
	}

	@Test
	void logoutWithCsrfCookieButNoHeaderIsForbidden() throws Exception {
		String auth = authCookie(issuedAuthSetCookie());
		String token = http.csrfToken();

		assertForbiddenWithoutClearing(http.postWithCookies(AuthHttp.LOGOUT, null, auth, csrfCookie(token)));
	}

	@Test
	void logoutWithCsrfHeaderButNoCookieIsForbidden() throws Exception {
		String auth = authCookie(issuedAuthSetCookie());
		String token = http.csrfToken();

		assertForbiddenWithoutClearing(http.postWithCookies(AuthHttp.LOGOUT, token, auth));
	}

	@Test
	void logoutWithCsrfHeaderDifferentFromCookieIsForbidden() throws Exception {
		String auth = authCookie(issuedAuthSetCookie());
		String cookieToken = http.csrfToken();
		String headerToken = http.csrfToken();

		assertForbiddenWithoutClearing(
				http.postWithCookies(AuthHttp.LOGOUT, headerToken, auth, csrfCookie(cookieToken)));
	}

	// L6: GET is not checked by CSRF; the 403 comes from the default denial,
	// since only POST is permitted.
	@Test
	void getLogoutIsDeniedByDefault() throws Exception {
		String auth = authCookie(issuedAuthSetCookie());

		assertForbiddenWithoutClearing(http.get(AuthHttp.LOGOUT, auth));
	}

	// Characterization, LIMITE c of ADR 0012: no revocation list, so the token
	// stays valid until exp after a logout. Breaks on purpose if revocation lands.
	@Test
	void replayedAuthCookieStillAuthenticatesMeAfterLogout() throws Exception {
		String token = AuthHttp.cookieValue(issuedAuthSetCookie());
		HttpResponse<String> logout = logoutWithCsrf(AuthHttp.cookie(AuthCookies.AUTH_COOKIE_NAME, token));
		assertEquals(204, logout.statusCode(), "precondition, logout body: " + logout.body());

		HttpResponse<String> me = http.getWithAuthCookie(AuthHttp.ME, token);

		assertEquals(200, me.statusCode(), "body: " + me.body());
		assertEquals(Map.of("username", TestJwts.ADMIN_USERNAME), AuthHttp.json(me.body()));
	}

	private String issuedAuthSetCookie() throws Exception {
		HttpResponse<String> login = http.login(AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD));
		return AuthHttp.setCookie(login, AuthCookies.AUTH_COOKIE_NAME)
				.orElseThrow(() -> new AssertionError("precondition, no auth cookie from login, status "
						+ login.statusCode() + ", body: " + login.body()));
	}

	/** A logout carrying a fresh, valid CSRF token in cookie and header, plus the given cookies. */
	private HttpResponse<String> logoutWithCsrf(String... otherCookies) throws Exception {
		String token = http.csrfToken();
		String[] cookies = Stream.concat(Stream.of(otherCookies), Stream.of(csrfCookie(token))).toArray(String[]::new);
		return http.postWithCookies(AuthHttp.LOGOUT, token, cookies);
	}

	private static String authCookie(String setCookie) {
		return AuthHttp.cookie(AuthCookies.AUTH_COOKIE_NAME, AuthHttp.cookieValue(setCookie));
	}

	private static String csrfCookie(String token) {
		return AuthHttp.cookie(AuthCookies.CSRF_COOKIE_NAME, token);
	}

	private static String singleAuthSetCookie(HttpResponse<String> response) {
		List<String> authCookies = AuthHttp.setCookies(response, AuthCookies.AUTH_COOKIE_NAME);
		assertEquals(1, authCookies.size(), "auth Set-Cookie headers: " + authCookies);
		return authCookies.getFirst();
	}

	/**
	 * Absolute checks on top of the comparison with the issued cookie, which
	 * would not see a drift common to both cookies.
	 */
	private static void assertClearingAuthCookie(String setCookie) {
		List<String> attributes = AuthHttp.attributes(setCookie);
		assertAll(
				() -> assertTrue(setCookie.startsWith(AuthCookies.AUTH_COOKIE_NAME + "="), "name: " + setCookie),
				() -> assertEquals("", AuthHttp.cookieValue(setCookie), "the cleared cookie must be empty"),
				() -> assertTrue(attributes.contains("max-age=0"), "Max-Age=0 missing: " + attributes),
				() -> AuthHttp.expires(setCookie).ifPresent(expires -> assertFalse(expires.isAfter(Instant.now()),
						"Expires must not be in the future: " + expires)),
				() -> assertTrue(attributes.contains("httponly"), "HttpOnly missing: " + attributes),
				() -> assertTrue(attributes.contains("secure"), "Secure missing: " + attributes),
				() -> assertTrue(attributes.contains("samesite=strict"), "SameSite=Strict missing: " + attributes),
				() -> assertTrue(attributes.contains("path=/"), "Path=/ missing: " + attributes),
				() -> assertTrue(attributes.stream().noneMatch(attribute -> attribute.startsWith("domain")),
						"a __Host- cookie must have no Domain: " + attributes));
	}

	private static void assertForbiddenWithoutClearing(HttpResponse<String> response) {
		assertAll(
				() -> assertEquals(403, response.statusCode(), "body: " + response.body()),
				() -> assertEquals(List.of(), AuthHttp.setCookies(response, AuthCookies.AUTH_COOKIE_NAME),
						"a refused logout must not touch the auth cookie"));
	}
}
