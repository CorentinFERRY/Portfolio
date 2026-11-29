package io.github.corentinferry.auth;

import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.selection.RepositorySelectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * Non-regression guard: the CSRF cookie is written on demand. Among safe
 * requests, GET /api/auth/csrf alone sets it; a configuration that loads the
 * token on every request would set it on every response for no reason.
 *
 * <p>Characterized: a POST refused for a missing CSRF token also sets one, a
 * fresh token that CsrfFilter generates while looking for the expected one.
 * It reveals nothing and carries the same attributes.
 *
 * <p>The positive witness, GET /api/auth/csrf setting exactly one CSRF
 * cookie, is in {@link CsrfCookieTest}.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class CsrfCookieScopeTest {

	private static final String CSRF_COOKIE_NAME = "__Host-XSRF-TOKEN";

	@Autowired
	private MockMvc mockMvc;

	@LocalServerPort
	private int port;

	@MockitoBean
	private RepositorySelectionService selectionService;

	@MockitoBean
	private GithubApiClient githubApiClient;

	@BeforeEach
	void emptySelection() {
		when(selectionService.list()).thenReturn(List.of());
	}

	static Stream<Arguments> responsesWithoutCsrfCookie() {
		return Stream.of(
				Arguments.of("/api/projects", 200),
				Arguments.of("/api/auth/me", 401),
				Arguments.of("/api/unknown", 403));
	}

	@ParameterizedTest(name = "GET {0} -> {1}")
	@MethodSource("responsesWithoutCsrfCookie")
	void responseSetsNoCsrfCookie(String path, int expectedStatus) throws Exception {
		MockHttpServletResponse response = mockMvc.perform(get(path)).andReturn().getResponse();

		// Precondition: the cookie check is only meaningful on the intended outcome.
		assertEquals(expectedStatus, response.getStatus(), "body: " + response.getContentAsString());
		// Matches both the configured name and Spring's default XSRF-TOKEN.
		List<String> csrfCookies = response.getHeaders(HttpHeaders.SET_COOKIE).stream()
				.filter(setCookie -> setCookie.split(";", 2)[0].contains("XSRF-TOKEN="))
				.toList();
		assertEquals(List.of(), csrfCookies, "only GET /api/auth/csrf may set the CSRF cookie");
	}

	// A real server: Set-Cookie and the body are then what the browser
	// receives, after the container's error dispatch to /error (MockMvc skips
	// it and shows an empty body).
	@ParameterizedTest(name = "POST {0} without CSRF -> 403")
	@ValueSource(strings = {"/api/auth/login", "/api/admin/probe"})
	void postWithoutCsrfIsForbiddenWithAFreshCsrfCookieAndBootErrorBody(String path) throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
				.header(HttpHeaders.CONTENT_TYPE, "application/json")
				.POST(HttpRequest.BodyPublishers.ofString("{}"))
				.build();
		HttpResponse<String> response;
		try (HttpClient client = HttpClient.newHttpClient()) {
			response = client.send(request, HttpResponse.BodyHandlers.ofString());
		}

		assertEquals(403, response.statusCode(), "body: " + response.body());
		assertFreshCsrfCookie(response.headers().allValues(HttpHeaders.SET_COOKIE));
		assertBootErrorBodyWithoutDetails(response.body());
	}

	private static void assertFreshCsrfCookie(List<String> setCookies) {
		assertEquals(1, setCookies.size(), "Set-Cookie headers: " + setCookies);
		String[] parts = setCookies.getFirst().split(";");
		String nameAndValue = parts[0];
		List<String> attributes = Arrays.stream(parts, 1, parts.length)
				.map(part -> part.trim().toLowerCase(Locale.ROOT))
				.toList();
		assertAll(
				() -> assertTrue(nameAndValue.startsWith(CSRF_COOKIE_NAME + "="), "cookie: " + nameAndValue),
				() -> assertFalse(nameAndValue.substring(CSRF_COOKIE_NAME.length() + 1).isBlank(), "empty token"),
				() -> assertTrue(attributes.contains("secure"), "Secure missing: " + attributes),
				() -> assertTrue(attributes.contains("samesite=strict"), "SameSite=Strict missing: " + attributes),
				() -> assertTrue(attributes.contains("path=/"), "Path=/ missing: " + attributes),
				() -> assertTrue(attributes.stream().noneMatch(attribute -> attribute.startsWith("domain")),
						"a __Host- cookie must have no Domain: " + attributes),
				() -> assertFalse(attributes.contains("httponly"), "the frontend must read the token: " + attributes));
	}

	/**
	 * Freezes the body of /error as it is today: breaks if a future setting
	 * adds message, exception, trace or errors to it.
	 */
	private static void assertBootErrorBodyWithoutDetails(String body) {
		Map<?, ?> json = new ObjectMapper().readValue(body, Map.class);
		assertEquals(Set.of("timestamp", "status", "error", "path"), json.keySet(), "body: " + body);
		assertEquals(403, json.get("status"));
		assertEquals("Forbidden", json.get("error"));
	}
}
