package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.selection.RepositorySelectionRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R23 to R25: adding to the selection needs both a valid session and the CSRF
 * token. A rejected request neither calls GitHub, which would spend the quota,
 * nor writes a row.
 *
 * <p>The 401 cases carry a valid CSRF token, so that only the session is
 * missing; the 403 case carries a valid cookie, so that only the token is.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class AdminSelectionSecurityTest {

	private static final String PATH = "/api/admin/repositories/{id}/selection";
	private static final String ID = "42";
	private static final String GENERIC_401_BODY = "{\"error\":\"unauthorized\"}";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RepositorySelectionRepository selectionRepository;

	@MockitoBean
	private GithubApiClient githubApiClient;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	@BeforeEach
	void emptySelection() {
		selectionRepository.deleteAll();
	}

	// R23
	@Test
	void withoutCookieIsGenericUnauthorizedWithoutGithubOrWrite() throws Exception {
		assertGenericUnauthorizedWithoutGithubOrWrite(put(PATH, ID).with(csrf()));
	}

	// R24
	@Test
	void invalidJwtIsGenericUnauthorizedWithoutGithubOrWrite() throws Exception {
		assertGenericUnauthorizedWithoutGithubOrWrite(put(PATH, ID).with(csrf())
				.cookie(new Cookie(TestJwts.COOKIE_NAME, "not-a-jwt")));
	}

	// R24: the clock is fixed at TestJwts.NOW by FixedClockConfig.
	@Test
	void jwtExpiredOneSecondAgoIsGenericUnauthorizedWithoutGithubOrWrite() throws Exception {
		Instant expiry = TestJwts.NOW.minusSeconds(1);
		String expired = TestJwts.hs256(TestJwts.validClaims().expirationTime(Date.from(expiry)).build());

		assertGenericUnauthorizedWithoutGithubOrWrite(put(PATH, ID).with(csrf())
				.cookie(new Cookie(TestJwts.COOKIE_NAME, expired)));
	}

	// R25
	@Test
	void validCookieWithoutCsrfTokenIsForbiddenWithoutGithubOrWrite() throws Exception {
		mockMvc.perform(put(PATH, ID).cookie(new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid())))
				.andExpect(status().isForbidden());

		assertNoGithubCallAndNoRow();
	}

	// R25: neither the session nor the token. The expected status was observed
	// before being fixed here, not assumed.
	@Test
	void withoutCookieAndWithoutCsrfTokenIsRejectedWithoutGithubOrWrite() throws Exception {
		MvcResult result = mockMvc.perform(put(PATH, ID)).andReturn();

		int observed = result.getResponse().getStatus();
		assertEquals(403, observed, () -> "observed status " + observed
				+ ", body: " + contentOf(result));
		assertNoGithubCallAndNoRow();
	}

	private void assertGenericUnauthorizedWithoutGithubOrWrite(MockHttpServletRequestBuilder request)
			throws Exception {
		mockMvc.perform(request)
				.andExpect(status().isUnauthorized())
				.andExpect(content().json(GENERIC_401_BODY, JsonCompareMode.STRICT))
				.andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

		assertNoGithubCallAndNoRow();
	}

	private void assertNoGithubCallAndNoRow() {
		verifyNoInteractions(githubApiClient);
		assertEquals(0, selectionRepository.count(), "no row may be written");
	}

	private static String contentOf(MvcResult result) {
		try {
			return result.getResponse().getContentAsString();
		} catch (Exception exception) {
			return "unreadable: " + exception.getClass().getName();
		}
	}
}
