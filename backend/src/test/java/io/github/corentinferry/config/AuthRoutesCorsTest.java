package io.github.corentinferry.config;

import io.github.corentinferry.auth.AuthCookies;
import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestAdminPassword;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.selection.RepositorySelectionRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static testsupport.CorsSourceReader.corsSourceOf;
import static testsupport.CorsSourceReader.parsedRequest;

/**
 * Slice 10b, R1, R2 and R5 to R7: the auth routes are out of CORS. Even a
 * listed origin gets no Access-Control-Allow-Origin there: the frontend calls
 * them from its own origin and no other site has a reason to. The refusals on
 * the csrf, login and logout routes (R3, R4) are in AuthCorsConfigTest.
 *
 * <p>MockMvc serves {@code http://localhost:80}: the listed origin is a real
 * cross-origin request, and {@code http://localhost} is the same origin.
 * MockMvc prints nothing on failure: the requests carry a password and cookies.
 */
@ActiveProfiles("test")
@SpringBootTest(properties = "portfolio.cors.allowed-origins=https://portfolio.example")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(FixedClockConfig.class)
class AuthRoutesCorsTest {

	private static final String CSRF = "/api/auth/csrf";
	private static final String LOGIN = "/api/auth/login";
	private static final String LOGOUT = "/api/auth/logout";
	private static final String ME = "/api/auth/me";
	private static final String PROJECTS = "/api/projects";
	private static final String CSRF_HEADER = "X-XSRF-TOKEN";
	private static final String LISTED_ORIGIN = "https://portfolio.example";
	private static final String SAME_ORIGIN = "http://localhost";
	private static final String CORS_REJECTION_BODY = "Invalid CORS request";
	private static final ObjectMapper MAPPER = new ObjectMapper();

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RepositorySelectionRepository selectionRepository;

	@Autowired
	private FilterChainProxy filterChainProxy;

	@MockitoBean
	private GithubApiClient githubApiClient;

	@DynamicPropertySource
	static void adminCredentials(DynamicPropertyRegistry registry) {
		registry.add("portfolio.auth.admin-username", () -> TestJwts.ADMIN_USERNAME);
		TestJwts.registerSecret(registry);
		TestAdminPassword.registerHash(registry);
	}

	@BeforeEach
	void emptySelection() {
		selectionRepository.deleteAll();
	}

	// R1. The first request proves that this very cookie makes /me return the
	// username, so its absence from the refusal means something.
	@Test
	void meFromListedOriginHasNoAllowOrigin() throws Exception {
		Cookie adminCookie = new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid());
		mockMvc.perform(get(ME).cookie(adminCookie))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString(TestJwts.ADMIN_USERNAME)));

		mockMvc.perform(get(ME).header("Origin", LISTED_ORIGIN).cookie(adminCookie))
				.andExpectAll(
						header().doesNotExist("Access-Control-Allow-Origin"),
						header().doesNotExist("Access-Control-Allow-Credentials"),
						status().isForbidden(),
						content().string(CORS_REJECTION_BODY),
						content().string(not(containsString(TestJwts.ADMIN_USERNAME))));
	}

	// R2
	@Test
	void mePreflightFromListedOriginHasNoAllowOrigin() throws Exception {
		mockMvc.perform(options(ME)
						.header("Origin", LISTED_ORIGIN)
						.header("Access-Control-Request-Method", "GET"))
				.andExpectAll(
						header().doesNotExist("Access-Control-Allow-Origin"),
						header().doesNotExist("Access-Control-Allow-Credentials"),
						status().isForbidden(),
						content().string(CORS_REJECTION_BODY));
	}

	// R5. Asks the CORS source itself: a preflight cannot tell the auth rule
	// apart on login and logout, since /api/** allows GET only and refuses a
	// POST too. The unknown route stands for any auth route added later.
	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = {CSRF, LOGIN, LOGOUT, ME, "/api/auth/unknown"})
	void authCorsRuleCoversEveryAuthPath(String path) {
		CorsConfigurationSource source = corsSourceOf(filterChainProxy);

		CorsConfiguration projects = source.getCorsConfiguration(parsedRequest("GET", PROJECTS));
		assertNotNull(projects, "witness: /api/projects must have a CORS configuration");
		assertEquals(LISTED_ORIGIN, projects.checkOrigin(LISTED_ORIGIN),
				"witness: the listed origin must be allowed on /api/projects");

		CorsConfiguration auth = source.getCorsConfiguration(parsedRequest("GET", path));
		assertNotNull(auth, () -> path + " must have a CORS configuration: without one, nothing is refused");
		assertNull(auth.checkOrigin(LISTED_ORIGIN), () -> "no origin may be allowed on " + path);
		assertTrue(auth.getAllowedOrigins() == null || auth.getAllowedOrigins().isEmpty(),
				() -> "allowed origins on " + path + ": " + auth.getAllowedOrigins());
		assertTrue(auth.getAllowedOriginPatterns() == null || auth.getAllowedOriginPatterns().isEmpty(),
				() -> "allowed origin patterns on " + path + ": " + auth.getAllowedOriginPatterns());
	}

	// R6, positive witness: the origin is really listed, so the refusals above
	// come from the auth paths, not from an empty allow list.
	@Test
	void listedOriginStillReadsProjects() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of());

		mockMvc.perform(get(PROJECTS).header("Origin", LISTED_ORIGIN))
				.andExpectAll(
						status().isOk(),
						header().string("Access-Control-Allow-Origin", LISTED_ORIGIN),
						header().doesNotExist("Access-Control-Allow-Credentials"));
	}

	// R7, positive witness: a browser sends Origin with every POST, even to its
	// own origin. Such a request is not CORS, so the frontend can still log in,
	// read /me and log out. The CSRF token is fetched again before the logout,
	// as the frontend does, since the login clears it.
	@Test
	void sameOriginAuthFlowIsServed() throws Exception {
		Cookie loginCsrf = fetchCsrfCookie("csrf");

		MockHttpServletResponse login = performSameOrigin(post(LOGIN)
				.contentType(MediaType.APPLICATION_JSON)
				.content(MAPPER.writeValueAsString(Map.of(
						"username", TestJwts.ADMIN_USERNAME, "password", TestAdminPassword.PASSWORD)))
				.cookie(loginCsrf)
				.header(CSRF_HEADER, loginCsrf.getValue()));
		assertStep("login", 204, login);
		Cookie authCookie = login.getCookie(AuthCookies.AUTH_COOKIE_NAME);
		assertNotNull(authCookie, "same-origin login: no auth cookie in the response");

		MockHttpServletResponse me = performSameOrigin(get(ME).cookie(authCookie));
		assertStep("me", 200, me);
		assertEquals("{\"username\":\"" + TestJwts.ADMIN_USERNAME + "\"}", me.getContentAsString(),
				"same-origin me: response body");

		Cookie logoutCsrf = fetchCsrfCookie("csrf before logout");
		MockHttpServletResponse logout = performSameOrigin(post(LOGOUT)
				.cookie(authCookie, logoutCsrf)
				.header(CSRF_HEADER, logoutCsrf.getValue()));
		assertStep("logout", 204, logout);
	}

	private Cookie fetchCsrfCookie(String step) throws Exception {
		MockHttpServletResponse response = performSameOrigin(get(CSRF));
		assertStep(step, 204, response);
		Cookie cookie = response.getCookie(AuthCookies.CSRF_COOKIE_NAME);
		assertNotNull(cookie, () -> "same-origin " + step + ": no CSRF cookie in the response");
		return cookie;
	}

	private MockHttpServletResponse performSameOrigin(MockHttpServletRequestBuilder request) throws Exception {
		return mockMvc.perform(request.header("Origin", SAME_ORIGIN)).andReturn().getResponse();
	}

	private static void assertStep(String step, int expectedStatus, MockHttpServletResponse response)
			throws Exception {
		String body = response.getContentAsString();
		assertEquals(expectedStatus, response.getStatus(),
				() -> "same-origin " + step + ": unexpected status, response body: " + body);
	}
}
