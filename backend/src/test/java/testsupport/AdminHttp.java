package testsupport;

import io.github.corentinferry.auth.AuthCookies;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * Real HTTP calls to an admin route of a running server: the auth cookie, and
 * the CSRF token read from GET /api/auth/csrf, sent as a cookie and as a
 * header, as the dashboard does.
 */
public final class AdminHttp {

	private static final String CSRF = "/api/auth/csrf";
	private static final String CSRF_HEADER = "X-XSRF-TOKEN";

	private AdminHttp() {
	}

	public static String csrfToken(int port) throws IOException, InterruptedException {
		HttpResponse<String> response = send(HttpRequest.newBuilder(uri(port, CSRF)).GET());
		String prefix = AuthCookies.CSRF_COOKIE_NAME + "=";
		return response.headers().allValues("Set-Cookie").stream()
				.filter(setCookie -> setCookie.startsWith(prefix))
				.map(setCookie -> setCookie.split(";", 2)[0].substring(prefix.length()))
				.findFirst()
				.orElseThrow(() -> new AssertionError("precondition, no CSRF cookie from " + CSRF
						+ ", status " + response.statusCode()));
	}

	/** A POST without a body, as the admin whose token is given. */
	public static HttpResponse<String> post(int port, String path, String authToken, String csrfToken)
			throws IOException, InterruptedException {
		return send(asAdmin(HttpRequest.newBuilder(uri(port, path))
				.POST(HttpRequest.BodyPublishers.noBody()), authToken, csrfToken));
	}

	/** A POST of a JSON body, sent as is, as the admin whose token is given. */
	public static HttpResponse<String> postJson(int port, String path, String json, String authToken,
			String csrfToken) throws IOException, InterruptedException {
		return send(asAdmin(HttpRequest.newBuilder(uri(port, path))
				.POST(HttpRequest.BodyPublishers.ofString(json))
				.header("Content-Type", "application/json"), authToken, csrfToken));
	}

	private static HttpRequest.Builder asAdmin(HttpRequest.Builder request, String authToken, String csrfToken) {
		return request
				.header("Cookie", AuthCookies.AUTH_COOKIE_NAME + "=" + authToken + "; "
						+ AuthCookies.CSRF_COOKIE_NAME + "=" + csrfToken)
				.header(CSRF_HEADER, csrfToken);
	}

	private static HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}
	}

	private static URI uri(int port, String path) {
		return URI.create("http://localhost:" + port + path);
	}

	/** A PUT of a JSON body, sent as is, as the admin whose token is given. */
	public static HttpResponse<String> putJson(int port, String path, String json, String authToken,
			String csrfToken) throws IOException, InterruptedException {
		return put(port, path, json, "application/json", authToken, csrfToken);
	}

	/** A PUT of a body sent as is, with the given Content-Type, or with none when it is null. */
	public static HttpResponse<String> put(int port, String path, String body, String contentType, String authToken,
			String csrfToken) throws IOException, InterruptedException {
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(port, path))
				.PUT(HttpRequest.BodyPublishers.ofString(body));
		if (contentType != null) {
			request.header("Content-Type", contentType);
		}
		return send(asAdmin(request, authToken, csrfToken));
	}

	/** A DELETE without a body, as the admin whose token is given. */
	public static HttpResponse<String> delete(int port, String path, String authToken, String csrfToken)
			throws IOException, InterruptedException {
		return send(asAdmin(HttpRequest.newBuilder(uri(port, path)).DELETE(), authToken, csrfToken));
	}

}
