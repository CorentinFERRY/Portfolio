package io.github.corentinferry.config;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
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
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import testsupport.AdminProbeController;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R21: everything under /api/admin requires the auth cookie, and a cookie
 * never exempts a state-changing request from CSRF protection (the reason the
 * oauth2ResourceServer DSL is not used, see the slice 9 ADR).
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import({FixedClockConfig.class, AdminProbeController.class})
class AdminPathSecurityTest {

	private static final String PROBE = "/api/admin/probe";
	private static final String UNKNOWN = "/api/admin/unknown";
	private static final String GENERIC_401_BODY = "{\"error\":\"unauthorized\"}";

	@Autowired
	private MockMvc mockMvc;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	@Test
	void probeWithValidCookieIsServed() throws Exception {
		mockMvc.perform(withValidCookie(get(PROBE)))
				.andExpect(status().isOk())
				.andExpect(content().json("{\"status\":\"ok\"}", JsonCompareMode.STRICT));
	}

	@Test
	void probeWithoutCookieIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(get(PROBE));
	}

	@Test
	void probeWithInvalidCookieIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(get(PROBE).cookie(new Cookie(TestJwts.COOKIE_NAME, "not-a-jwt")));
	}

	// Unauthenticated, an unknown admin route answers like a known one, so the
	// 401 does not reveal which admin routes exist.
	@Test
	void unknownAdminRouteWithoutCookieIsGenericUnauthorized() throws Exception {
		assertGenericUnauthorized(get(UNKNOWN));
	}

	@Test
	void unknownAdminRouteWhenAuthenticatedIsNotFoundWithoutDetail() throws Exception {
		mockMvc.perform(withValidCookie(get(UNKNOWN)))
				.andExpect(status().isNotFound())
				.andExpect(content().string(not(containsString("Exception"))))
				.andExpect(content().string(not(containsString("trace"))));
	}

	// CSRF guard. Read with the next test: together they prove that this 403
	// comes from the missing CSRF token, not from the authentication.
	@Test
	void postWithValidCookieWithoutCsrfTokenIsForbidden() throws Exception {
		mockMvc.perform(withValidCookie(post(PROBE)))
				.andExpect(status().isForbidden());
	}

	// Positive witness of the CSRF guard.
	@Test
	void postWithValidCookieAndCsrfTokenIsServed() throws Exception {
		mockMvc.perform(withValidCookie(post(PROBE)).with(csrf()))
				.andExpect(status().isOk())
				.andExpect(content().json("{\"status\":\"ok\"}", JsonCompareMode.STRICT));
	}

	private static MockHttpServletRequestBuilder withValidCookie(MockHttpServletRequestBuilder request) {
		return request.cookie(new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid()));
	}

	private void assertGenericUnauthorized(MockHttpServletRequestBuilder request) throws Exception {
		mockMvc.perform(request)
				.andExpect(status().isUnauthorized())
				.andExpect(content().json(GENERIC_401_BODY, JsonCompareMode.STRICT))
				.andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
				.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
	}
}
