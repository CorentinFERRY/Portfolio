package io.github.corentinferry.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Characterizes a LIMITE of ADR 0012: with org.springframework.web at DEBUG,
 * the parser message of an unreadable body quotes its content, and Spring MVC
 * logs it. Production must never run that logger at DEBUG or TRACE, which
 * {@link io.github.corentinferry.config.WebLoggingLevelGuardTest} guards.
 * What stays protected even then: a readable login is logged through the
 * masked toString of LoginRequest, never with its password.
 *
 * <p>A random marker, distinct from the admin password, makes the limit
 * visible without logging a real secret. No assertion message prints the
 * captured output, the marker or the password.
 *
 * <p>The context is closed after the class, so that its DEBUG level does not
 * outlive it in the shared logging system.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
		"logging.level.org.springframework.security=DEBUG",
		"logging.level.org.springframework.web=DEBUG",
		"logging.level.io.github.corentinferry=DEBUG"})
@Import(FixedClockConfig.class)
@ExtendWith(OutputCaptureExtension.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WebDebugLoggingLimitTest {

	private static final String MASKED_LOGIN = "LoginRequest[username=" + TestJwts.ADMIN_USERNAME + ", password=[REDACTED]]";

	@LocalServerPort
	private int port;

	@DynamicPropertySource
	static void credentials(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
		TestAdminPassword.registerHash(registry);
	}

	@Test
	void webDebugQuotesAnUnreadableBodyButNeverTheMaskedPassword(CapturedOutput output) throws Exception {
		AuthHttp http = new AuthHttp(port);
		byte[] random = new byte[8];
		new SecureRandom().nextBytes(random);
		String marker = "limitmarker" + HexFormat.of().formatHex(random);
		assertNotEquals(TestAdminPassword.PASSWORD, marker);

		HttpResponse<String> login = http.login(AuthHttp.loginJson(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD));
		assertEquals(204, login.statusCode(), "precondition, valid login");
		// An unquoted token, which the parser quotes in its error message.
		HttpResponse<String> unreadable = http.postWithCsrf(AuthHttp.LOGIN, AuthHttp.JSON,
				"{\"username\":\"" + TestJwts.ADMIN_USERNAME + "\",\"password\":" + marker + "}");
		assertEquals(400, unreadable.statusCode(), "precondition, unreadable body");

		String captured = output.getAll();
		assertAll(
				() -> assertTrue(captured.contains(marker),
						"LIMITE no longer visible: the unreadable-body marker is not in the web DEBUG output"),
				() -> assertTrue(captured.contains(MASKED_LOGIN),
						"the masked LoginRequest line of the valid login is not in the output"),
				() -> assertFalse(captured.contains(TestAdminPassword.PASSWORD),
						"the admin password of the valid login is in the output"));
	}
}
