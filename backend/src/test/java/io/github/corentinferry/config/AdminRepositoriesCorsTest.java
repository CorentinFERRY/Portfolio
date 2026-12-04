package io.github.corentinferry.config;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.github.model.GithubRepository;
import io.github.corentinferry.selection.RepositorySelectionRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.util.ServletRequestPathUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R19, R35 and R45: the admin routes are out of CORS. Even a listed origin,
 * holding a valid cookie, gets no Access-Control-Allow-Origin on
 * GET /api/admin/repositories, nor on its preflight, nor on the preflight of
 * PUT or DELETE /api/admin/repositories/{id}/selection: the admin dashboard
 * is served from the same origin and no other site may read or call it.
 *
 * <p>MockMvc serves {@code http://localhost:80}: the listed origin is a real
 * cross-origin request, and {@code http://localhost} is the same origin.
 * The header is checked before the status, so that a response still carrying
 * it fails on the header itself.
 */
@ActiveProfiles("test")
@SpringBootTest(properties = "portfolio.cors.allowed-origins=https://portfolio.example")
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class AdminRepositoriesCorsTest {

	private static final String PATH = "/api/admin/repositories";
	private static final String LISTED_ORIGIN = "https://portfolio.example";
	private static final String SAME_ORIGIN = "http://localhost";
	private static final String SELECTION_PATH = "/api/admin/repositories/{id}/selection";
	private static final String SELECTED_ID = "42";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RepositorySelectionRepository selectionRepository;

	@Autowired
	private FilterChainProxy filterChainProxy;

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

	@Test
	void getFromListedOriginHasNoAllowOrigin() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of());

		mockMvc.perform(get(PATH)
						.header("Origin", LISTED_ORIGIN)
						.cookie(adminCookie()))
				.andExpect(header().doesNotExist("Access-Control-Allow-Origin"))
				.andExpect(status().isForbidden());
	}

	@Test
	void preflightFromListedOriginHasNoAllowOrigin() throws Exception {
		mockMvc.perform(options(PATH)
						.header("Origin", LISTED_ORIGIN)
						.header("Access-Control-Request-Method", "GET"))
				.andExpect(header().doesNotExist("Access-Control-Allow-Origin"))
				.andExpect(status().isForbidden());
	}

	// Positive witness: the origin is really listed, so the refusals above come
	// from the admin path, not from an empty allow list.
	@Test
	void listedOriginStillReadsProjects() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of());

		mockMvc.perform(get("/api/projects").header("Origin", LISTED_ORIGIN))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", LISTED_ORIGIN));
	}

	// Positive witness: a browser adds Origin to some same-origin requests. Such
	// a request is not CORS, so the admin dashboard keeps reading its list.
	@Test
	void sameOriginRequestStillReachesAdminList() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of());

		mockMvc.perform(get(PATH)
						.header("Origin", SAME_ORIGIN)
						.cookie(adminCookie()))
				.andExpect(status().isOk());
	}

	// R35
	@Test
	void selectionPreflightFromListedOriginHasNoAllowOrigin() throws Exception {
		mockMvc.perform(options(SELECTION_PATH, SELECTED_ID)
						.header("Origin", LISTED_ORIGIN)
						.header("Access-Control-Request-Method", "PUT"))
				.andExpect(header().doesNotExist("Access-Control-Allow-Origin"))
				.andExpect(status().isForbidden());
	}

	// R35, positive witness: a browser always sends Origin with a PUT, even to
	// its own origin, and the admin dashboard must still select a repository.
	@Test
	void sameOriginSelectionIsServed() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(new GithubRepository(42L, "chosen",
				"description", "https://example.invalid/chosen", null, "Java", List.of(), 0, false, false,
				"2026-01-01T00:00:00Z")));

		mockMvc.perform(put(SELECTION_PATH, SELECTED_ID)
						.header("Origin", SAME_ORIGIN)
						.cookie(adminCookie())
						.with(csrf()))
				.andExpect(status().isNoContent());
	}

	// R45
	@Test
	void deselectionPreflightFromListedOriginHasNoAllowOrigin() throws Exception {
		mockMvc.perform(options(SELECTION_PATH, SELECTED_ID)
						.header("Origin", LISTED_ORIGIN)
						.header("Access-Control-Request-Method", "DELETE"))
				.andExpect(header().doesNotExist("Access-Control-Allow-Origin"))
				.andExpect(status().isForbidden());
	}

	// R45, positive witness: a browser always sends Origin with a DELETE, even
	// to its own origin, and the admin dashboard must still deselect.
	@Test
	void sameOriginDeselectionIsServed() throws Exception {
		mockMvc.perform(delete(SELECTION_PATH, SELECTED_ID)
						.header("Origin", SAME_ORIGIN)
						.cookie(adminCookie())
						.with(csrf()))
				.andExpect(status().isNoContent());
	}

	// R35, the admin layer on its own. The preflight test above cannot tell it
	// apart: /api/** allows GET only, so a PUT preflight is refused there too.
	// This asks the CORS source of the security chain itself which
	// configuration covers the PUT. There is no CorsConfigurationSource bean:
	// the source lives in the chain's CorsFilter only.
	@Test
	void adminCorsRuleCoversTheSelectionPath() {
		CorsConfigurationSource source = corsSourceOfTheSecurityChain();

		CorsConfiguration projects = source.getCorsConfiguration(parsedRequest("GET", "/api/projects"));
		assertNotNull(projects, "witness: /api/projects must have a CORS configuration");
		assertEquals(LISTED_ORIGIN, projects.checkOrigin(LISTED_ORIGIN),
				"witness: the listed origin must be allowed on /api/projects");

		CorsConfiguration selection = source.getCorsConfiguration(
				parsedRequest("PUT", "/api/admin/repositories/" + SELECTED_ID + "/selection"));
		assertNotNull(selection, "the selection path must have its own CORS configuration");
		assertNull(selection.checkOrigin(LISTED_ORIGIN), "no origin may be allowed on the selection path");
		assertTrue(selection.getAllowedOrigins() == null || selection.getAllowedOrigins().isEmpty(),
				() -> "allowed origins on the selection path: " + selection.getAllowedOrigins());
		assertTrue(selection.getAllowedOriginPatterns() == null || selection.getAllowedOriginPatterns().isEmpty(),
				() -> "allowed origin patterns on the selection path: " + selection.getAllowedOriginPatterns());
	}

	/**
	 * Reads the private field configSource of Spring's CorsFilter, an internal
	 * detail. If Spring renames it, getField throws and the test ends in an
	 * error, never in a false green. Rejected alternative: exposing the source
	 * as a @Bean in SecurityConfig, a change to the security configuration for
	 * little gain.
	 */
	private CorsConfigurationSource corsSourceOfTheSecurityChain() {
		List<CorsFilter> corsFilters = filterChainProxy.getFilterChains().stream()
				.flatMap(chain -> chain.getFilters().stream())
				.filter(CorsFilter.class::isInstance)
				.map(CorsFilter.class::cast)
				.toList();
		assertEquals(1, corsFilters.size(), () -> "CORS filters in the security chain: " + corsFilters.size());
		Object source = ReflectionTestUtils.getField(corsFilters.get(0), "configSource");
		assertInstanceOf(CorsConfigurationSource.class, source, "the CorsFilter holds no CORS source");
		return (CorsConfigurationSource) source;
	}

	private static MockHttpServletRequest parsedRequest(String method, String path) {
		MockHttpServletRequest request = new MockHttpServletRequest(method, path);
		ServletRequestPathUtils.parseAndCache(request);
		return request;
	}

	private static Cookie adminCookie() {
		return new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid());
	}
}
