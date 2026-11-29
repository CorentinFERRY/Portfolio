package io.github.corentinferry.config;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.selection.RepositorySelectionService;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

/**
 * R27: the API keeps no server-side session. JSESSIONID is written by the
 * servlet container, not by Spring, so only a real server can prove that no
 * response, successful, rejected or failed, ever sets a cookie.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class StatelessSessionTest {

	@LocalServerPort
	private int port;

	@MockitoBean
	private RepositorySelectionService selectionService;

	@MockitoBean
	private GithubApiClient githubApiClient;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	@BeforeEach
	void emptySelection() {
		when(selectionService.list()).thenReturn(List.of());
	}

	static Stream<Arguments> responses() {
		String valid = TestJwts.valid();
		return Stream.of(
				Arguments.of("/api/auth/me", valid, 200),
				Arguments.of("/api/auth/me", null, 401),
				Arguments.of("/api/auth/me", "not-a-jwt", 401),
				Arguments.of("/api/admin/unknown", valid, 404),
				Arguments.of("/api/health", null, 200),
				Arguments.of("/api/projects", valid, 200),
				Arguments.of("/api/unknown", null, 403));
	}

	@ParameterizedTest(name = "{0} (cookie: {1}) -> {2}")
	@MethodSource("responses")
	void responseSetsNoCookie(String path, String token, int expectedStatus) throws Exception {
		HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET();
		if (token != null) {
			request.header("Cookie", TestJwts.COOKIE_NAME + "=" + token);
		}

		HttpResponse<String> response;
		try (HttpClient client = HttpClient.newHttpClient()) {
			response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}

		// Precondition: the cookie check is only meaningful on the intended outcome.
		assertEquals(expectedStatus, response.statusCode(), "body: " + response.body());
		assertEquals(List.of(), response.headers().allValues("Set-Cookie"),
				"a stateless API must not set any cookie, JSESSIONID included");
	}
}
