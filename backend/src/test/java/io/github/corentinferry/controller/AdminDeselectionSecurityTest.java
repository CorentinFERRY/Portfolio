package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R42: removing from the selection needs both a valid session and the CSRF
 * token, as adding does. A rejected request neither calls GitHub nor deletes
 * the row, which is written by JDBC before each test and counted by JDBC.
 *
 * <p>The 401 cases carry a valid CSRF token, so that only the session is
 * missing; the 403 case carries a valid cookie, so that only the token is.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class AdminDeselectionSecurityTest {

	private static final String PATH = "/api/admin/repositories/{id}/selection";
	private static final long ID = 42L;
	private static final String GENERIC_401_BODY = "{\"error\":\"unauthorized\"}";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoBean
	private GithubApiClient githubApiClient;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	@BeforeEach
	void oneSelectedRow() {
		jdbcTemplate.update("DELETE FROM repository_selection");
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", ID);
	}

	@Test
	void withoutCookieIsGenericUnauthorizedWithoutGithubOrDelete() throws Exception {
		assertGenericUnauthorizedWithoutGithubOrDelete(delete(PATH, String.valueOf(ID)).with(csrf()));
	}

	@Test
	void invalidJwtIsGenericUnauthorizedWithoutGithubOrDelete() throws Exception {
		assertGenericUnauthorizedWithoutGithubOrDelete(delete(PATH, String.valueOf(ID)).with(csrf())
				.cookie(new Cookie(TestJwts.COOKIE_NAME, "not-a-jwt")));
	}

	// The clock is fixed at TestJwts.NOW by FixedClockConfig.
	@Test
	void jwtExpiredOneSecondAgoIsGenericUnauthorizedWithoutGithubOrDelete() throws Exception {
		Instant expiry = TestJwts.NOW.minusSeconds(1);
		String expired = TestJwts.hs256(TestJwts.validClaims().expirationTime(Date.from(expiry)).build());

		assertGenericUnauthorizedWithoutGithubOrDelete(delete(PATH, String.valueOf(ID)).with(csrf())
				.cookie(new Cookie(TestJwts.COOKIE_NAME, expired)));
	}

	@Test
	void validCookieWithoutCsrfTokenIsForbiddenWithoutGithubOrDelete() throws Exception {
		mockMvc.perform(delete(PATH, String.valueOf(ID)).cookie(new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid())))
				.andExpect(status().isForbidden());

		assertNoGithubCallAndRowKept();
	}

	// Neither the session nor the token: the CSRF filter runs before the
	// authentication, so the status is 403, as observed on the PUT (R25).
	@Test
	void withoutCookieAndWithoutCsrfTokenIsForbiddenWithoutGithubOrDelete() throws Exception {
		MvcResult result = mockMvc.perform(delete(PATH, String.valueOf(ID))).andReturn();

		int observed = result.getResponse().getStatus();
		assertEquals(403, observed, () -> "observed status " + observed + ", body: " + contentOf(result));
		assertNoGithubCallAndRowKept();
	}

	private void assertGenericUnauthorizedWithoutGithubOrDelete(MockHttpServletRequestBuilder request)
			throws Exception {
		mockMvc.perform(request)
				.andExpect(status().isUnauthorized())
				.andExpect(content().json(GENERIC_401_BODY, JsonCompareMode.STRICT))
				.andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));

		assertNoGithubCallAndRowKept();
	}

	private void assertNoGithubCallAndRowKept() {
		verifyNoInteractions(githubApiClient);
		assertEquals(1, jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM repository_selection WHERE github_id = ?", Integer.class, ID),
				"no row may be deleted");
	}

	private static String contentOf(MvcResult result) {
		try {
			return result.getResponse().getContentAsString();
		} catch (Exception exception) {
			return "unreadable: " + exception.getClass().getName();
		}
	}
}
