package io.github.corentinferry.auth;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R13, R14 and the issued token: a valid login answers 204 with the auth
 * cookie and nothing in the body; a failed login looks the same whether the
 * username is unknown or the password is wrong.
 *
 * <p>A real server: SameSite is checked on the raw Set-Cookie header, which
 * MockMvc does not render, and a failure goes through the container's error
 * handling as in production.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class LoginEndpointTest {

	private static final String INVALID_CREDENTIALS_BODY = "{\"error\":\"invalid_credentials\"}";
	private static final int DEFAULT_TTL_SECONDS = 30 * 60;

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

	// R13
	@Test
	void validLoginAnswersNoContentWithoutTokenInBody() throws Exception {
		HttpResponse<String> response = validLogin();

		assertEquals(204, response.statusCode(), "body: " + response.body());
		assertEquals("", response.body());
	}

	// R13: every attribute on the raw header. The request is plain HTTP, so
	// Secure must be forced, not copied from the request.
	@Test
	void validLoginSetsOneAuthCookieWithEveryAttribute() throws Exception {
		List<String> authCookies = AuthHttp.setCookies(validLogin(), AuthCookies.AUTH_COOKIE_NAME);

		assertEquals(1, authCookies.size(), "auth Set-Cookie headers: " + authCookies);
		assertAuthCookieAttributes(authCookies.getFirst(), DEFAULT_TTL_SECONDS);
	}

	// ADR 0012: iat is not required at verification, so issuance must set it.
	// Exactly these four claims: nothing else leaks into a cookie the browser keeps.
	@Test
	void issuedTokenIsHs256SignedWithTheApplicationSecretAndCarriesIatExpSubIss() throws Exception {
		SignedJWT jwt = SignedJWT.parse(issuedToken(validLogin()));
		JWTClaimsSet claims = jwt.getJWTClaimsSet();

		assertAll(
				() -> assertEquals(JWSAlgorithm.HS256, jwt.getHeader().getAlgorithm()),
				() -> assertTrue(TestJwts.signedWithApplicationSecret(jwt), "signature"),
				() -> assertEquals(Set.of("iat", "exp", "sub", "iss"), claims.getClaims().keySet()),
				() -> assertEquals(TestJwts.ISSUER, claims.getIssuer()),
				() -> assertEquals(TestJwts.ADMIN_USERNAME, claims.getSubject()),
				() -> assertEquals(TestJwts.NOW, claims.getIssueTime().toInstant()),
				() -> assertEquals(TestJwts.NOW.plusSeconds(DEFAULT_TTL_SECONDS), claims.getExpirationTime().toInstant()));
	}

	// End to end: the cookie the login sets is the one GET /api/auth/me accepts.
	@Test
	void cookieFromLoginAuthenticatesMe() throws Exception {
		HttpResponse<String> me = http.getWithAuthCookie(AuthHttp.ME, issuedToken(validLogin()));

		assertEquals(200, me.statusCode(), "body: " + me.body());
		assertEquals(Map.of("username", TestJwts.ADMIN_USERNAME), AuthHttp.json(me.body()));
	}

	// R14: same status, body and headers (Date aside, it is the clock), no
	// auth cookie, no WWW-Authenticate.
	@Test
	void unknownUserAndWrongPasswordGetTheSameGenericAnswer() throws Exception {
		HttpResponse<String> unknownUser = http.login(AuthHttp.loginJson("unknown-admin", TestAdminPassword.PASSWORD));
		HttpResponse<String> wrongPassword = http.login(
				AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD + "-wrong"));

		for (HttpResponse<String> response : List.of(unknownUser, wrongPassword)) {
			assertAll(
					() -> assertEquals(401, response.statusCode(), "body: " + response.body()),
					() -> assertEquals(INVALID_CREDENTIALS_BODY, response.body()),
					() -> assertEquals(List.of(), response.headers().allValues("WWW-Authenticate")),
					() -> assertEquals(List.of(), AuthHttp.setCookies(response, AuthCookies.AUTH_COOKIE_NAME)));
		}
		assertEquals(headersWithoutDate(unknownUser), headersWithoutDate(wrongPassword));
	}

	/** The TTL comes from configuration: Max-Age and exp follow it. */
	@Nested
	@TestPropertySource(properties = "portfolio.auth.token-ttl-minutes=7")
	class ConfiguredTtl {

		private static final int TTL_SECONDS = 7 * 60;

		@Test
		void maxAgeAndExpFollowTheConfiguredTtl() throws Exception {
			HttpResponse<String> response = validLogin();
			String authCookie = AuthHttp.setCookie(response, AuthCookies.AUTH_COOKIE_NAME)
					.orElseThrow(() -> new AssertionError("no auth cookie: " + response.headers()));

			assertAuthCookieAttributes(authCookie, TTL_SECONDS);
			assertEquals(TestJwts.NOW.plusSeconds(TTL_SECONDS),
					SignedJWT.parse(AuthHttp.cookieValue(authCookie)).getJWTClaimsSet().getExpirationTime().toInstant());
		}
	}

	private HttpResponse<String> validLogin() throws Exception {
		return http.login(AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD));
	}

	private static String issuedToken(HttpResponse<String> response) {
		return AuthHttp.setCookie(response, AuthCookies.AUTH_COOKIE_NAME)
				.map(AuthHttp::cookieValue)
				.orElseThrow(() -> new AssertionError("no auth cookie, status " + response.statusCode()
						+ ", body: " + response.body()));
	}

	private static void assertAuthCookieAttributes(String setCookie, int maxAgeSeconds) {
		List<String> attributes = AuthHttp.attributes(setCookie);
		assertAll(
				() -> assertFalse(AuthHttp.cookieValue(setCookie).isBlank(), "empty token"),
				() -> assertTrue(attributes.contains("httponly"), "HttpOnly missing: " + attributes),
				() -> assertTrue(attributes.contains("secure"), "Secure missing: " + attributes),
				() -> assertTrue(attributes.contains("samesite=strict"), "SameSite=Strict missing: " + attributes),
				() -> assertTrue(attributes.contains("path=/"), "Path=/ missing: " + attributes),
				() -> assertTrue(attributes.contains("max-age=" + maxAgeSeconds), "Max-Age missing: " + attributes),
				() -> assertTrue(attributes.stream().noneMatch(attribute -> attribute.startsWith("domain")),
						"a __Host- cookie must have no Domain: " + attributes));
	}

	private static Map<String, List<String>> headersWithoutDate(HttpResponse<String> response) {
		Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
		headers.putAll(response.headers().map());
		headers.remove("date");
		return headers;
	}
}
