package io.github.corentinferry.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpResponse;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R20: every answer of the auth routes carries the API security headers,
 * the refusals included. A real server: a 403 goes through the container's
 * error dispatch to /error, which MockMvc skips.
 *
 * <p>Each header is compared to its exact value, so the assertions are their
 * own positive witness: a missing header fails as an empty list.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class AuthSecurityHeadersTest {

	private static final String API_CSP =
			"default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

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

	@ParameterizedTest(name = "{0} -> {1}")
	@MethodSource("io.github.corentinferry.auth.AuthResponses#all")
	void authResponseCarriesTheSecurityHeaders(String description, int expectedStatus, AuthResponses.Call call)
			throws Exception {
		HttpResponse<String> response = call.send(http);

		// Precondition: the headers are checked on the intended outcome.
		assertEquals(expectedStatus, response.statusCode(), "body: " + response.body());
		assertAll(
				() -> assertEquals(List.of(API_CSP), response.headers().allValues("Content-Security-Policy")),
				() -> assertEquals(List.of("no-referrer"), response.headers().allValues("Referrer-Policy")),
				() -> assertEquals(List.of("nosniff"), response.headers().allValues("X-Content-Type-Options")),
				() -> assertEquals(List.of("DENY"), response.headers().allValues("X-Frame-Options")));
	}
}
