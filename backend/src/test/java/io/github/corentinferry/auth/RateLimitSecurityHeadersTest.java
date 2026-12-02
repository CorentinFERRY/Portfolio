package io.github.corentinferry.auth;

import org.junit.jupiter.api.Test;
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
 * R5 of slice 9b: the 429 carries the API security headers of slice 8, like
 * every other answer of the auth routes ({@link AuthSecurityHeadersTest}).
 * Each header is compared to its exact value, so a missing one fails as an
 * empty list. A single test: no fresh context is needed.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class RateLimitSecurityHeadersTest {

	private static final int N = 3;
	private static final String API_CSP =
			"default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

	@LocalServerPort
	private int port;

	@DynamicPropertySource
	static void credentialsAndLimit(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
		TestAdminPassword.registerHash(registry);
		registry.add("portfolio.auth.login-limit.max-failures", () -> String.valueOf(N));
	}

	@Test
	void blockedAnswerCarriesTheSecurityHeaders() throws Exception {
		AuthHttp http = new AuthHttp(port);
		String body = AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD + "-wrong");
		for (int attempt = 1; attempt <= N; attempt++) {
			http.login(body);
		}

		HttpResponse<String> response = http.login(body);

		// Precondition: the headers are checked on the blocked answer.
		assertEquals(429, response.statusCode(), "body: " + response.body());
		assertAll(
				() -> assertEquals(List.of(API_CSP), response.headers().allValues("Content-Security-Policy")),
				() -> assertEquals(List.of("no-referrer"), response.headers().allValues("Referrer-Policy")),
				() -> assertEquals(List.of("nosniff"), response.headers().allValues("X-Content-Type-Options")),
				() -> assertEquals(List.of("DENY"), response.headers().allValues("X-Frame-Options")));
	}
}
