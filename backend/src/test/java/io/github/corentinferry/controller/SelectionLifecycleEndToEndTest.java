package io.github.corentinferry.controller;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import io.github.corentinferry.auth.AuthCookies;
import io.github.corentinferry.auth.TestAdminPassword;
import io.github.corentinferry.auth.TestJwts;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R47 and R48: a change of the selection reaches the public list at once,
 * through the real stack. A real server, a real login, the CSRF token echoed
 * as the browser does, and the real cached GitHub client in front of a
 * simulated GitHub.
 *
 * <p>Row 7 is selected from the start, so that the public list is never
 * empty and every GET goes through the cached GitHub list: an empty selection
 * returns [] without asking for it. GitHub is called once for the whole run,
 * so the cache holds only the GitHub list, never the filtered result, and a
 * PUT or a DELETE needs no eviction to be visible (R48).
 *
 * <p>GitHub calls are counted, not verified with WireMock's own check: its
 * failure message lists the requests, token header included.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class SelectionLifecycleEndToEndTest {

	private static final String REPOS_PATH = "/users/testowner/repos";
	private static final String PROJECTS = "/api/projects";
	private static final String SELECTION = "/api/admin/repositories/42/selection";
	private static final String LOGIN = "/api/auth/login";
	private static final String CSRF = "/api/auth/csrf";
	private static final String CSRF_HEADER = "X-XSRF-TOKEN";
	private static final String ADMIN_USERNAME = "test-admin";
	private static final long ALWAYS_SELECTED_ID = 7L;
	private static final long CHANGED_ID = 42L;
	/** 7 pushed after 42, so that the public order is [7, 42]. */
	private static final String GITHUB_BODY = "["
			+ repositoryJson(ALWAYS_SELECTED_ID, "kept", "2026-03-01T00:00:00Z") + ","
			+ repositoryJson(CHANGED_ID, "changed", "2026-02-01T00:00:00Z") + "]";
	private static final WireMockServer SERVER = new WireMockServer(wireMockConfig().dynamicPort());
	private static final ObjectMapper MAPPER = new ObjectMapper();

	static {
		SERVER.start();
	}

	@LocalServerPort
	private int port;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@DynamicPropertySource
	static void configure(DynamicPropertyRegistry registry) {
		registry.add("github.api-base-url", () -> "http://localhost:" + SERVER.port());
		registry.add("github.owner", () -> "testowner");
		registry.add("github.token", () -> "test-token");
		registry.add("github.cache-ttl-ms", () -> "300000");
		registry.add("github.cache-maximum-size", () -> "100");
		TestJwts.registerSecret(registry);
		TestAdminPassword.registerHash(registry);
	}

	@AfterAll
	static void stopServer() {
		SERVER.stop();
	}

	@BeforeEach
	void onlyRowSevenSelected() {
		SERVER.resetAll();
		SERVER.stubFor(WireMock.get(urlPathEqualTo(REPOS_PATH))
				.willReturn(aResponse().withStatus(200)
						.withHeader("Content-Type", "application/json")
						.withBody(GITHUB_BODY)));
		jdbcTemplate.update("DELETE FROM repository_selection");
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", ALWAYS_SELECTED_ID);
	}

	@Test
	void selectionChangesReachThePublicListThroughTheCache() throws Exception {
		String authCookie = login();
		String csrfToken = csrfToken();
		String adminCookies = authCookie + "; " + AuthCookies.CSRF_COOKIE_NAME + "=" + csrfToken;

		assertEquals(List.of(ALWAYS_SELECTED_ID), publicIds(), "public list before the PUT");
		assertEquals(1, githubCalls(), "the first public GET fills the cache");

		assertStatus(204, send(write("PUT", adminCookies, csrfToken)), "PUT");
		assertEquals(List.of(ALWAYS_SELECTED_ID, CHANGED_ID), publicIds(), "public list after the PUT");

		assertStatus(204, send(write("DELETE", adminCookies, csrfToken)), "DELETE");
		assertEquals(List.of(ALWAYS_SELECTED_ID), publicIds(), "public list after the DELETE");

		assertEquals(1, githubCalls(), "GitHub calls over the whole run: the cached list served every request");
	}

	/** The auth cookie, as name=value, from a real login with the CSRF token in the cookie and the header. */
	private String login() throws IOException, InterruptedException {
		String token = csrfToken();
		String body = MAPPER.writeValueAsString(Map.of(
				"username", ADMIN_USERNAME, "password", TestAdminPassword.PASSWORD));
		HttpResponse<String> response = send(HttpRequest.newBuilder(uri(LOGIN))
				.POST(HttpRequest.BodyPublishers.ofString(body))
				.header("Content-Type", "application/json")
				.header("Cookie", AuthCookies.CSRF_COOKIE_NAME + "=" + token)
				.header(CSRF_HEADER, token));
		assertStatus(204, response, "login");
		return setCookie(response, AuthCookies.AUTH_COOKIE_NAME);
	}

	/** A fresh CSRF token, as the frontend fetches it after the login. */
	private String csrfToken() throws IOException, InterruptedException {
		HttpResponse<String> response = send(HttpRequest.newBuilder(uri(CSRF)).GET());
		String cookie = setCookie(response, AuthCookies.CSRF_COOKIE_NAME);
		return cookie.substring(cookie.indexOf('=') + 1);
	}

	private HttpRequest.Builder write(String method, String cookies, String csrfToken) {
		return HttpRequest.newBuilder(uri(SELECTION))
				.method(method, HttpRequest.BodyPublishers.noBody())
				.header("Cookie", cookies)
				.header(CSRF_HEADER, csrfToken);
	}

	private List<Long> publicIds() throws IOException, InterruptedException {
		HttpResponse<String> response = send(HttpRequest.newBuilder(uri(PROJECTS)).GET());
		assertStatus(200, response, "GET " + PROJECTS);
		List<Long> ids = new ArrayList<>();
		for (JsonNode project : MAPPER.readTree(response.body())) {
			ids.add(project.get("id").asLong());
		}
		return ids;
	}

	private static int githubCalls() {
		return SERVER.findAll(getRequestedFor(urlPathEqualTo(REPOS_PATH))).size();
	}

	private static void assertStatus(int expected, HttpResponse<String> response, String step) {
		assertEquals(expected, response.statusCode(), () -> step + ", response body: " + response.body());
	}

	/** The name=value pair of a Set-Cookie header, without its attributes. */
	private static String setCookie(HttpResponse<String> response, String name) {
		return response.headers().allValues("Set-Cookie").stream()
				.filter(header -> header.startsWith(name + "="))
				.map(header -> header.split(";", 2)[0])
				.findFirst()
				.orElseThrow(() -> new AssertionError("no " + name + " cookie, status " + response.statusCode()));
	}

	private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	private static String repositoryJson(long id, String name, String pushedAt) {
		return "{\"id\":" + id + ",\"name\":\"" + name + "\",\"private\":false,"
				+ "\"html_url\":\"https://example.invalid/" + name + "\","
				+ "\"stargazers_count\":0,\"fork\":false,\"archived\":false,"
				+ "\"pushed_at\":\"" + pushedAt + "\"}";
	}
}
