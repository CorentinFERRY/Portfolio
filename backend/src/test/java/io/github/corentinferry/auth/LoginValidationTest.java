package io.github.corentinferry.auth;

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

import java.net.http.HttpResponse;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R16: a login body that cannot be valid gets a generic answer, without any
 * detail from Jackson or echo of what was sent.
 *
 * <ul>
 * <li>Readable JSON with a missing, empty or too long field: the same 401 as a
 * wrong password, so the shape of the input reveals nothing either.</li>
 * <li>Unreadable body or wrong Content-Type: 400 invalid_request.</li>
 * </ul>
 *
 * <p>A real server, not MockMvc: Spring's default handling of an unreadable
 * body goes through the container's /error dispatch, which MockMvc skips and
 * would show as an empty body, hiding any detail it leaks.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class LoginValidationTest {

	private static final String INVALID_CREDENTIALS_BODY = "{\"error\":\"invalid_credentials\"}";
	private static final String INVALID_REQUEST_BODY = "{\"error\":\"invalid_request\"}";
	private static final String ADMIN = TestJwts.ADMIN_USERNAME;
	private static final String PASSWORD = TestAdminPassword.PASSWORD;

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

	static Stream<Arguments> invalidCredentials() {
		return Stream.of(
				Arguments.of("empty object", "{}"),
				Arguments.of("missing username", "{\"password\":\"" + PASSWORD + "\"}"),
				Arguments.of("missing password", "{\"username\":\"" + ADMIN + "\"}"),
				Arguments.of("null username", "{\"username\":null,\"password\":\"" + PASSWORD + "\"}"),
				Arguments.of("null password", "{\"username\":\"" + ADMIN + "\",\"password\":null}"),
				Arguments.of("empty username", AuthHttp.loginJson("", PASSWORD)),
				Arguments.of("empty password", AuthHttp.loginJson(ADMIN, "")),
				// BCrypt only reads 72 bytes: beyond, two passwords sharing a prefix would match.
				Arguments.of("73-byte ASCII password", AuthHttp.loginJson(ADMIN, "a".repeat(73))),
				// 37 characters but 74 bytes in UTF-8: the limit is on bytes, not characters.
				Arguments.of("74-byte UTF-8 password of 37 characters", AuthHttp.loginJson(ADMIN, "é".repeat(37))));
	}

	@ParameterizedTest(name = "{0} -> 401 invalid_credentials")
	@MethodSource("invalidCredentials")
	void readableButInvalidBodyIsTheGenericInvalidCredentials(String label, String body) throws Exception {
		assertGeneric(http.postWithCsrf(AuthHttp.LOGIN, AuthHttp.JSON, body),
				401, INVALID_CREDENTIALS_BODY);
	}

	static Stream<Arguments> unreadableRequests() {
		return Stream.of(
				Arguments.of("unreadable JSON", AuthHttp.JSON, "{not json"),
				Arguments.of("empty body", AuthHttp.JSON, ""),
				Arguments.of("JSON array", AuthHttp.JSON, "[]"),
				Arguments.of("valid JSON sent as text/plain", "text/plain", AuthHttp.loginJson(ADMIN, PASSWORD)),
				Arguments.of("no Content-Type", null, AuthHttp.loginJson(ADMIN, PASSWORD)));
	}

	@ParameterizedTest(name = "{0} -> 400 invalid_request")
	@MethodSource("unreadableRequests")
	void unreadableRequestIsTheGenericInvalidRequest(String label, String contentType, String body) throws Exception {
		assertGeneric(http.postWithCsrf(AuthHttp.LOGIN, contentType, body),
				400, INVALID_REQUEST_BODY);
	}

	private static void assertGeneric(HttpResponse<String> response, int status, String body) {
		assertAll(
				() -> assertEquals(status, response.statusCode(), "body: " + response.body()),
				() -> assertEquals(body, response.body()),
				() -> assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith(AuthHttp.JSON),
						"Content-Type: " + response.headers().allValues("Content-Type")),
				() -> assertEquals(List.of(), response.headers().allValues("WWW-Authenticate")),
				() -> assertEquals(List.of(), AuthHttp.setCookies(response, AuthCookies.AUTH_COOKIE_NAME)));
	}
}
