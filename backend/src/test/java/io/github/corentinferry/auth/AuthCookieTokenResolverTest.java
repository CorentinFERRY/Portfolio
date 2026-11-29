package io.github.corentinferry.auth;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.util.matcher.RequestMatcher;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The resolver is the only place that reads the auth cookie: it must ignore
 * the Authorization header everywhere and ignore the cookie outside the
 * protected paths, where an exception would turn a public request into a 401.
 */
class AuthCookieTokenResolverTest {

	private static final String COOKIE_NAME = "__Host-portfolio_auth";
	private static final RequestMatcher PROTECTED = request -> request.getRequestURI().startsWith("/protected");

	private final AuthCookieTokenResolver resolver = new AuthCookieTokenResolver(PROTECTED);

	@Test
	void protectedPathReturnsTheCookieValue() {
		MockHttpServletRequest request = request("/protected");
		request.setCookies(new Cookie(COOKIE_NAME, "token-value"));

		assertEquals("token-value", resolver.resolve(request));
	}

	@Test
	void protectedPathWithoutCookieReturnsNull() {
		assertNull(resolver.resolve(request("/protected")));
	}

	@Test
	void protectedPathIgnoresOtherCookies() {
		MockHttpServletRequest request = request("/protected");
		request.setCookies(new Cookie("portfolio_auth", "token-value"), new Cookie("other", "x"));

		assertNull(resolver.resolve(request));
	}

	@Test
	void protectedPathWithEmptyCookieReturnsNull() {
		MockHttpServletRequest request = request("/protected");
		request.setCookies(new Cookie(COOKIE_NAME, ""));

		assertNull(resolver.resolve(request));
	}

	@Test
	void protectedPathIgnoresTheBearerHeader() {
		MockHttpServletRequest request = request("/protected");
		request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer header-token");

		assertNull(resolver.resolve(request));
	}

	@Test
	void protectedPathWithDuplicateCookieIsRejected() {
		MockHttpServletRequest request = request("/protected");
		request.setCookies(new Cookie(COOKIE_NAME, "first"), new Cookie(COOKIE_NAME, "second"));

		assertThrows(OAuth2AuthenticationException.class, () -> resolver.resolve(request));
	}

	@Test
	void publicPathIgnoresTheCookie() {
		MockHttpServletRequest request = request("/public");
		request.setCookies(new Cookie(COOKIE_NAME, "token-value"));

		assertNull(resolver.resolve(request));
	}

	// An exception here would reach the entry point and answer 401 on a public path.
	@Test
	void publicPathWithDuplicateCookieReturnsNullWithoutException() {
		MockHttpServletRequest request = request("/public");
		request.setCookies(new Cookie(COOKIE_NAME, "first"), new Cookie(COOKIE_NAME, "second"));

		assertNull(assertDoesNotThrow(() -> resolver.resolve(request)));
	}

	private static MockHttpServletRequest request(String uri) {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
		request.setRequestURI(uri);
		return request;
	}
}
