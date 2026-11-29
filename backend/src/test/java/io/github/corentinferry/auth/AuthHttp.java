package io.github.corentinferry.auth;

import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Talks to a real server the way the browser does: raw Set-Cookie headers,
 * the CSRF cookie echoed in X-XSRF-TOKEN, and the container's error dispatch
 * included, which MockMvc skips.
 */
final class AuthHttp {

	static final String LOGIN = "/api/auth/login";
	static final String CSRF = "/api/auth/csrf";
	static final String ME = "/api/auth/me";
	static final String CSRF_HEADER = "X-XSRF-TOKEN";
	static final String JSON = "application/json";

	private static final ObjectMapper MAPPER = new ObjectMapper();

	private final int port;

	AuthHttp(int port) {
		this.port = port;
	}

	/** Fetches a fresh CSRF token from GET /api/auth/csrf. */
	String csrfToken() throws IOException, InterruptedException {
		HttpResponse<String> response = send(HttpRequest.newBuilder(uri(CSRF)).GET());
		return setCookie(response, AuthCookies.CSRF_COOKIE_NAME)
				.map(AuthHttp::cookieValue)
				.orElseThrow(() -> new AssertionError("no CSRF cookie from " + CSRF + ": " + response.headers()));
	}

	/** Login as the frontend does it: fresh CSRF token in the cookie and in the header. */
	HttpResponse<String> login(String jsonBody) throws IOException, InterruptedException {
		return postWithCsrf(LOGIN, JSON, jsonBody);
	}

	/** A POST carrying a fresh, valid CSRF token, so that only the body is under test. */
	HttpResponse<String> postWithCsrf(String path, String contentType, String body)
			throws IOException, InterruptedException {
		String token = csrfToken();
		return post(path, contentType, body, token, token);
	}

	/**
	 * A POST with full control over the CSRF parts; a null cookie, header or
	 * content type is not sent.
	 */
	HttpResponse<String> post(String path, String contentType, String body, String csrfCookie, String csrfHeader)
			throws IOException, InterruptedException {
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(path))
				.POST(HttpRequest.BodyPublishers.ofString(body));
		if (contentType != null) {
			request.header("Content-Type", contentType);
		}
		if (csrfCookie != null) {
			request.header("Cookie", AuthCookies.CSRF_COOKIE_NAME + "=" + csrfCookie);
		}
		if (csrfHeader != null) {
			request.header(CSRF_HEADER, csrfHeader);
		}
		return send(request);
	}

	HttpResponse<String> getWithAuthCookie(String path, String token) throws IOException, InterruptedException {
		return send(HttpRequest.newBuilder(uri(path))
				.header("Cookie", AuthCookies.AUTH_COOKIE_NAME + "=" + token)
				.GET());
	}

	/** Serialized by Jackson so that any password character is escaped correctly. */
	static String loginJson(String username, String password) {
		Map<String, String> body = new LinkedHashMap<>();
		body.put("username", username);
		body.put("password", password);
		return MAPPER.writeValueAsString(body);
	}

	/** The Set-Cookie headers that set the named cookie. */
	static List<String> setCookies(HttpResponse<?> response, String name) {
		return response.headers().allValues("Set-Cookie").stream()
				.filter(setCookie -> setCookie.startsWith(name + "="))
				.toList();
	}

	static Optional<String> setCookie(HttpResponse<?> response, String name) {
		return setCookies(response, name).stream().findFirst();
	}

	static String cookieValue(String setCookie) {
		return setCookie.split(";", 2)[0].split("=", 2)[1];
	}

	/** Attributes after name=value, trimmed and lowercased, for exact comparison. */
	static List<String> attributes(String setCookie) {
		String[] parts = setCookie.split(";");
		return Arrays.stream(parts, 1, parts.length)
				.map(part -> part.trim().toLowerCase(Locale.ROOT))
				.toList();
	}

	static Map<?, ?> json(String body) {
		return MAPPER.readValue(body, Map.class);
	}

	private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}
}
