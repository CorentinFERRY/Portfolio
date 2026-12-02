package io.github.corentinferry.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R27, complement of StatelessSessionTest for the routes that write cookies:
 * csrf, login and logout set only the two __Host- cookies of the slice, never
 * JSESSIONID or any other session cookie. JSESSIONID is written by the
 * container, so only a real server can show its absence.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class LoginStatelessSessionTest {

	private static final Set<String> SLICE_COOKIES = Set.of(AuthCookies.AUTH_COOKIE_NAME, AuthCookies.CSRF_COOKIE_NAME);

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
	void authResponseSetsNoSessionCookie(String description, int expectedStatus, AuthResponses.Call call)
			throws Exception {
		HttpResponse<String> response = call.send(http);

		// Precondition: the cookies are checked on the intended outcome.
		assertEquals(expectedStatus, response.statusCode(), "body: " + response.body());
		List<String> names = cookieNames(response);
		assertTrue(SLICE_COOKIES.containsAll(names),
				"only the slice cookies may be set, JSESSIONID included: " + names);
	}

	// Positive witness: the check reads the Set-Cookie headers. A valid login
	// sets exactly the auth cookie and the clearing CSRF cookie.
	@Test
	void validLoginSetsExactlyTheTwoSliceCookies() throws Exception {
		HttpResponse<String> response = http.login(
				AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD));

		assertEquals(204, response.statusCode(), "body: " + response.body());
		List<String> names = cookieNames(response);
		assertEquals(2, names.size(), "Set-Cookie names: " + names);
		assertEquals(SLICE_COOKIES, Set.copyOf(names));
	}

	private static List<String> cookieNames(HttpResponse<String> response) {
		return response.headers().allValues("Set-Cookie").stream()
				.map(setCookie -> setCookie.split("=", 2)[0].trim())
				.toList();
	}
}
