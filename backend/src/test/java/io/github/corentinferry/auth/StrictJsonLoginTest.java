package io.github.corentinferry.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R16 of slice 11d: a body that is not marked StrictJsonBody keeps the
 * reading of Boot. The login is that body: a valid login with an unknown
 * field still answers exactly 204, as the one without it, so that neither a
 * 400 nor a 500 can pass.
 *
 * <p>Only valid credentials are sent, so no failure is counted by the limit
 * of slice 9b; the limit is set anyway, so that nothing rests on a default.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class StrictJsonLoginTest {

	private static final String NO_CONTENT = HttpStatus.NO_CONTENT.value() + " | ";

	@LocalServerPort
	private int port;

	private AuthHttp http;

	@DynamicPropertySource
	static void credentials(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
		TestAdminPassword.registerHash(registry);
		registry.add("portfolio.auth.login-limit.max-failures", () -> "3");
		registry.add("portfolio.auth.login-limit.window-minutes", () -> "15");
	}

	@BeforeEach
	void client() {
		http = new AuthHttp(port);
	}

	// Control: the answer of a valid login, without an extra field.
	@Test
	void validLoginAnswersNoContent() throws Exception {
		assertEquals(NO_CONTENT, outcome(http.login(validLoginJson())));
	}

	// R16
	@Test
	void validLoginWithAnUnknownFieldAnswersNoContent() throws Exception {
		String json = validLoginJson();
		assertEquals(NO_CONTENT, outcome(http.login(json.substring(0, json.lastIndexOf('}')) + ",\"unknown\":1}")));
	}

	private static String validLoginJson() {
		return AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD);
	}

	/** Status and body: the body of a login never holds the password. */
	private static String outcome(HttpResponse<String> response) {
		return response.statusCode() + " | " + response.body();
	}
}
