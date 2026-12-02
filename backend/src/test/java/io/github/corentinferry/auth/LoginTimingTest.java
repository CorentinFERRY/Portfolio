package io.github.corentinferry.auth;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R15 and R26, without a stopwatch: an unknown username must cost the same
 * BCrypt work as a wrong password, or the response time would tell which
 * usernames exist. The application's PasswordEncoder bean is spied on, and
 * each login must call matches exactly once; for an unknown user, against a
 * dummy hash of the very cost of the configured one.
 *
 * <p>Two configurations, cost 12 and cost 13, prove that the cost is derived
 * from the configured hash and not a constant that happens to match.
 *
 * <p>MockMvc is enough here: the proof is the calls made on the encoder, not
 * a header, and CSRF is not the subject, so the csrf() post processor stands
 * for the token exchange that {@link LoginCsrfTest} proves on a real server.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class LoginTimingTest {

	private static final Pattern BCRYPT_COST = Pattern.compile("^\\$2[aby]\\$(\\d{2})\\$");

	@Nested
	class ConfiguredCost12 extends Scenario {

		@DynamicPropertySource
		static void credentials(DynamicPropertyRegistry registry) {
			TestJwts.registerSecret(registry);
			TestAdminPassword.registerHashWithCost(registry, 12);
		}

		@Override
		int configuredCost() {
			return 12;
		}
	}

	@Nested
	class ConfiguredCost13 extends Scenario {

		@DynamicPropertySource
		static void credentials(DynamicPropertyRegistry registry) {
			TestJwts.registerSecret(registry);
			TestAdminPassword.registerHashWithCost(registry, 13);
		}

		@Override
		int configuredCost() {
			return 13;
		}
	}

	abstract static class Scenario {

		@Autowired
		private MockMvc mockMvc;

		@MockitoSpyBean
		private PasswordEncoder passwordEncoder;

		@Value("${portfolio.auth.admin-password-hash}")
		private String configuredHash;

		abstract int configuredCost();

		// R15: the known user is checked once, against the configured hash.
		@Test
		void wrongPasswordCallsMatchesOnceAgainstTheConfiguredHash() throws Exception {
			login(TestJwts.ADMIN_USERNAME, TestAdminPassword.PASSWORD + "-wrong");

			assertEquals(configuredHash, hashPassedToTheSingleMatches());
		}

		// R15 and R26: the unknown user is checked once too, against a dummy
		// hash of the configured cost, never against nothing.
		@Test
		void unknownUserCallsMatchesOnceAgainstADummyHashOfTheConfiguredCost() throws Exception {
			login("unknown-admin", TestAdminPassword.PASSWORD);

			String dummyHash = hashPassedToTheSingleMatches();
			assertNotEquals(configuredHash, dummyHash, "the unknown user must not be checked against the admin hash");
			assertEquals(configuredCost(), costOf(dummyHash), "dummy hash: cost of " + dummyHash.substring(0, 7));
		}

		private void login(String username, String password) throws Exception {
			mockMvc.perform(post(AuthHttp.LOGIN)
							.with(csrf())
							.contentType(MediaType.APPLICATION_JSON)
							.content(AuthHttp.loginJson(username, password)))
					.andExpect(status().isUnauthorized());
		}

		private String hashPassedToTheSingleMatches() {
			ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
			verify(passwordEncoder, times(1)).matches(any(), hash.capture());
			return hash.getValue();
		}

		private static int costOf(String hash) {
			Matcher matcher = BCRYPT_COST.matcher(hash);
			assertTrue(matcher.find(), "not a BCrypt hash");
			return Integer.parseInt(matcher.group(1));
		}
	}
}
