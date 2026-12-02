package io.github.corentinferry.auth;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Positive witness of the 72-byte limit: an admin password of exactly 72
 * UTF-8 bytes is accepted. With {@link LoginValidationTest}, which rejects 73
 * and 74 bytes, it pins the limit on both sides, so that a limit moved to
 * "72 or more" cannot pass unnoticed.
 *
 * <p>The password holds a two-byte character, so 71 characters make 72
 * bytes: a limit counted in characters would let 72 characters through, and
 * a limit counted wrongly in bytes would reject this one.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(FixedClockConfig.class)
class LoginBoundaryTest {

	private static final String PASSWORD_OF_72_BYTES = "é" + randomAscii(70);

	@LocalServerPort
	private int port;

	@DynamicPropertySource
	static void credentials(DynamicPropertyRegistry registry) {
		String hash = new BCryptPasswordEncoder(TestAdminPassword.COST).encode(PASSWORD_OF_72_BYTES);
		TestJwts.registerSecret(registry);
		registry.add("portfolio.auth.admin-password-hash", () -> hash);
	}

	@Test
	void passwordOfExactly72Utf8BytesWithAMultiByteCharacterLogsIn() throws Exception {
		assertEquals(72, PASSWORD_OF_72_BYTES.getBytes(StandardCharsets.UTF_8).length);
		assertTrue(PASSWORD_OF_72_BYTES.length() < 72, "must contain a multi-byte character");

		HttpResponse<String> response = new AuthHttp(port)
				.login(AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, PASSWORD_OF_72_BYTES));

		assertEquals(204, response.statusCode(), "body: " + response.body());
	}

	/** Base64url characters only, so exactly one byte each. */
	private static String randomAscii(int length) {
		byte[] bytes = new byte[length];
		new SecureRandom().nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).substring(0, length);
	}
}
