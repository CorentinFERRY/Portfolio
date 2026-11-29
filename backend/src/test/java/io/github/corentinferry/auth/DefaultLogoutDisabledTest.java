package io.github.corentinferry.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Spring Security applies logout() by default, which puts a LogoutFilter on
 * POST /logout ahead of authorization: an open route outside the default
 * denial, and a second logout next to POST /api/auth/logout. It must not
 * exist, so POST /logout is denied like any unknown route.
 *
 * <p>A real server: the body is the one of /error after the container's
 * error dispatch, and Location and Set-Cookie are read on the raw response.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class DefaultLogoutDisabledTest {

	private static final String DEFAULT_LOGOUT = "/logout";

	@LocalServerPort
	private int port;

	private AuthHttp http;

	@BeforeEach
	void client() {
		http = new AuthHttp(port);
	}

	// A valid CSRF token gets the request past CsrfFilter, so only the default
	// denial can answer. No Set-Cookie at all: the default logout handlers
	// clear the CSRF cookie, and would clear nothing else.
	@Test
	void defaultLogoutWithValidCsrfIsDeniedLikeAnUnknownRoute() throws Exception {
		String token = http.csrfToken();

		HttpResponse<String> response = http.post(DEFAULT_LOGOUT, null, "", token, token);

		String actual = describe(response);
		assertEquals(403, response.statusCode(), actual);
		assertAll(
				() -> assertEquals(List.of(), response.headers().allValues("Location"), actual),
				() -> assertEquals(List.of(), AuthHttp.setCookies(response, AuthCookies.AUTH_COOKIE_NAME), actual),
				() -> assertEquals(List.of(), response.headers().allValues("Set-Cookie"), actual),
				() -> assertBootErrorBody(response.body()));
	}

	@Test
	void defaultLogoutWithoutCsrfIsForbidden() throws Exception {
		HttpResponse<String> response = http.post(DEFAULT_LOGOUT, null, "", null, null);

		assertEquals(403, response.statusCode(), describe(response));
	}

	private static void assertBootErrorBody(String body) {
		Map<?, ?> json = AuthHttp.json(body);
		assertEquals(Set.of("timestamp", "status", "error", "path"), json.keySet(), "body: " + body);
		assertEquals(403, json.get("status"));
		assertEquals("Forbidden", json.get("error"));
		assertEquals(DEFAULT_LOGOUT, json.get("path"));
	}

	private static String describe(HttpResponse<String> response) {
		return "status " + response.statusCode()
				+ ", Location " + response.headers().allValues("Location")
				+ ", Set-Cookie " + response.headers().allValues("Set-Cookie")
				+ ", body [" + response.body() + "]";
	}
}
