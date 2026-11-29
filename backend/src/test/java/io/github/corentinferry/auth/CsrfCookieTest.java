package io.github.corentinferry.auth;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R11: GET /api/auth/csrf gives the frontend, before any login, the CSRF
 * cookie it must echo in a header. The cookie is readable by JavaScript (that
 * is how the token reaches the header), and every attribute is checked on the
 * raw Set-Cookie header, the only thing the browser sees.
 *
 * <p>A real server, not MockMvc: with Servlet 6 the repository sets SameSite
 * as a cookie attribute, which MockHttpServletResponse does not render.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class CsrfCookieTest {

	private static final String CSRF = "/api/auth/csrf";
	private static final String CSRF_COOKIE_NAME = "__Host-XSRF-TOKEN";

	@LocalServerPort
	private int port;

	@Test
	void csrfEndpointAnswersNoContent() throws Exception {
		HttpResponse<String> response = getCsrf();

		assertEquals(204, response.statusCode());
		assertEquals("", response.body());
	}

	@Test
	void csrfEndpointSetsExactlyOneCookieWithANonEmptyToken() throws Exception {
		List<String> setCookies = getCsrf().headers().allValues(HttpHeaders.SET_COOKIE);

		assertEquals(1, setCookies.size(), "Set-Cookie headers: " + setCookies);
		String nameAndValue = setCookies.getFirst().split(";", 2)[0];
		assertTrue(nameAndValue.startsWith(CSRF_COOKIE_NAME + "="), "cookie: " + nameAndValue);
		assertFalse(nameAndValue.substring(CSRF_COOKIE_NAME.length() + 1).isBlank(), "empty token");
	}

	// The request is plain HTTP on purpose: Secure must be forced, not copied
	// from request.isSecure(), or a proxy terminating TLS would drop it.
	@Test
	void csrfCookieIsReadableSecureStrictOnRootPathWithoutDomain() throws Exception {
		List<String> attributes = attributesOf(getCsrf().headers().firstValue(HttpHeaders.SET_COOKIE).orElse(null));

		assertAll(
				() -> assertFalse(attributes.contains("httponly"),
						"the frontend must read the token: " + attributes),
				() -> assertTrue(attributes.contains("secure"), "Secure missing: " + attributes),
				() -> assertTrue(attributes.contains("samesite=strict"), "SameSite=Strict missing: " + attributes),
				() -> assertTrue(attributes.contains("path=/"), "Path=/ missing: " + attributes),
				() -> assertTrue(attributes.stream().noneMatch(attribute -> attribute.startsWith("domain")),
						"a __Host- cookie must have no Domain: " + attributes));
	}

	private HttpResponse<String> getCsrf() throws Exception {
		HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + CSRF)).GET().build();
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request, HttpResponse.BodyHandlers.ofString());
		}
	}

	/** Attributes after name=value, trimmed and lowercased, for exact comparison. */
	private static List<String> attributesOf(String setCookie) {
		assertTrue(setCookie != null, "no Set-Cookie header");
		String[] parts = setCookie.split(";");
		return Arrays.stream(parts, 1, parts.length)
				.map(part -> part.trim().toLowerCase(Locale.ROOT))
				.toList();
	}
}
