package io.github.corentinferry.auth;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * R8 of slice 9b, without a stopwatch, on the model of {@link LoginTimingTest}:
 * during the block, the limit is checked before BCrypt, so an unknown user,
 * a wrong and a right password all get the same 429 and the spied
 * PasswordEncoder is never asked to match.
 *
 * <p>MockMvc is enough: the proof is the calls made on the encoder. The
 * spy's invocations are cleared after the N failures, which do call matches.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class LoginRateLimitTimingTest {

	private static final int N = 3;
	private static final String WRONG_PASSWORD = TestAdminPassword.PASSWORD + "-wrong";

	@Autowired
	private MockMvc mockMvc;

	@MockitoSpyBean
	private PasswordEncoder passwordEncoder;

	@DynamicPropertySource
	static void credentialsAndLimit(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
		TestAdminPassword.registerHash(registry);
		registry.add("portfolio.auth.login-limit.max-failures", () -> String.valueOf(N));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("credentials")
	void blockedAttemptNeverReachesBCrypt(String description, String username, String password) throws Exception {
		for (int attempt = 1; attempt <= N; attempt++) {
			assertEquals(401, login(TestJwts.ADMIN_USERNAME, WRONG_PASSWORD).getResponse().getStatus(),
					"failure " + attempt + " of " + N);
		}
		clearInvocations(passwordEncoder);

		MvcResult blocked = login(username, password);

		assertEquals(429, blocked.getResponse().getStatus(), description + ", body: "
				+ blocked.getResponse().getContentAsString());
		assertEquals("{\"error\":\"too_many_attempts\"}", blocked.getResponse().getContentAsString(), description);
		verify(passwordEncoder, never()).matches(any(), any());
	}

	static Stream<Arguments> credentials() {
		return Stream.of(
				Arguments.of("unknown user", "unknown-admin", TestAdminPassword.PASSWORD),
				Arguments.of("wrong password", TestJwts.ADMIN_USERNAME, WRONG_PASSWORD),
				Arguments.of("right password", TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD));
	}

	private MvcResult login(String username, String password) throws Exception {
		return mockMvc.perform(post(AuthHttp.LOGIN)
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(AuthHttp.loginJson(username, password)))
				.andReturn();
	}
}
