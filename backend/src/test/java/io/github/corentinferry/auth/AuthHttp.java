package io.github.corentinferry.auth;

import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Talks to a real server the way the browser does: raw Set-Cookie headers,
 * the CSRF cookie echoed in X-XSRF-TOKEN, and the container's error dispatch
 * included, which MockMvc skips.
 */
final class AuthHttp {

	static final String LOGIN = "/api/auth/login";
	static final String CSRF = "/api/auth/csrf";
	static final String ME = "/api/auth/me";
	static final String LOGOUT = "/api/auth/logout";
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

	/** The whole response of GET /api/auth/csrf. */
	HttpResponse<String> csrfResponse() throws IOException, InterruptedException {
		return send(HttpRequest.newBuilder(uri(CSRF)).GET());
	}

	/** The raw Set-Cookie header of a fresh CSRF cookie, attributes included. */
	String csrfSetCookie() throws IOException, InterruptedException {
		HttpResponse<String> response = send(HttpRequest.newBuilder(uri(CSRF)).GET());
		return setCookie(response, AuthCookies.CSRF_COOKIE_NAME)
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

	/**
	 * A POST without body or content type that sends exactly the given cookies,
	 * as a browser jar would, and the given CSRF header; a null header is not
	 * sent, and no cookie means no Cookie header.
	 */
	HttpResponse<String> postWithCookies(String path, String csrfHeader, String... cookies)
			throws IOException, InterruptedException {
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).POST(HttpRequest.BodyPublishers.noBody());
		if (cookies.length > 0) {
			request.header("Cookie", String.join("; ", cookies));
		}
		if (csrfHeader != null) {
			request.header(CSRF_HEADER, csrfHeader);
		}
		return send(request);
	}

	HttpResponse<String> get(String path, String... cookies) throws IOException, InterruptedException {
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).GET();
		if (cookies.length > 0) {
			request.header("Cookie", String.join("; ", cookies));
		}
		return send(request);
	}

	/** One name=value pair of a Cookie request header. */
	static String cookie(String name, String value) {
		return name + "=" + value;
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

	/**
	 * Attributes without Max-Age and Expires, the only ones a clearing cookie
	 * may change: the browser deletes a cookie only when name, Path and Domain
	 * match, and a __Host- cookie it would reject is not deleted at all.
	 */
	static Set<String> attributesWithoutLifetime(String setCookie) {
		return attributes(setCookie).stream()
				.filter(attribute -> !attribute.startsWith("max-age=") && !attribute.startsWith("expires="))
				.collect(Collectors.toSet());
	}

	/** The Expires attribute, if any, as an instant. */
	static Optional<Instant> expires(String setCookie) {
		String[] parts = setCookie.split(";");
		return Arrays.stream(parts, 1, parts.length)
				.map(String::trim)
				.filter(part -> part.toLowerCase(Locale.ROOT).startsWith("expires="))
				.findFirst()
				.map(part -> Instant.from(DateTimeFormatter.RFC_1123_DATE_TIME.parse(part.substring("expires=".length()))));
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
