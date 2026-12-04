package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.Date;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R9 and R10: the admin list answers the generic 401 to any request without a
 * valid session, and GitHub is never called for it, so that an anonymous
 * client can neither read the list nor spend the GitHub quota.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class AdminRepositoriesSecurityTest {

	private static final String PATH = "/api/admin/repositories";
	private static final String GENERIC_401_BODY = "{\"error\":\"unauthorized\"}";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private GithubApiClient githubApiClient;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	// R9
	@Test
	void withoutCookieIsGenericUnauthorizedWithoutCallingGithub() throws Exception {
		assertGenericUnauthorizedWithoutCallingGithub(get(PATH));
	}

	// R10
	@Test
	void invalidJwtIsGenericUnauthorizedWithoutCallingGithub() throws Exception {
		assertGenericUnauthorizedWithoutCallingGithub(get(PATH)
				.cookie(new Cookie(TestJwts.COOKIE_NAME, "not-a-jwt")));
	}

	// R10: the clock is fixed at TestJwts.NOW by FixedClockConfig.
	@Test
	void jwtExpiredOneSecondAgoIsGenericUnauthorizedWithoutCallingGithub() throws Exception {
		Instant expiry = TestJwts.NOW.minusSeconds(1);
		String expired = TestJwts.hs256(TestJwts.validClaims().expirationTime(Date.from(expiry)).build());

		assertGenericUnauthorizedWithoutCallingGithub(get(PATH).cookie(new Cookie(TestJwts.COOKIE_NAME, expired)));
	}

	private void assertGenericUnauthorizedWithoutCallingGithub(MockHttpServletRequestBuilder request)
			throws Exception {
		mockMvc.perform(request)
				.andExpect(status().isUnauthorized())
				.andExpect(content().json(GENERIC_401_BODY, JsonCompareMode.STRICT))
				.andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

		verifyNoInteractions(githubApiClient);
	}
}
