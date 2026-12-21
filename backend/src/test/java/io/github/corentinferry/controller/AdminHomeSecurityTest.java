package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import testsupport.AdminHomeRoutes;
import testsupport.AdminHomeRoutes.Route;
import testsupport.HomeTables;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static testsupport.ExpectedSecurityHeaders.API_CSP;

/**
 * R55 to R57 of slice 11d: the routes of the admin home content are refused
 * without a valid session or without the CSRF token, refuse the methods they
 * do not map, and every answer carries the security headers.
 *
 * <p>The routes come from the handler mapping (AdminHomeRoutes), and each is
 * tried with the seven methods below, so that a route added later is covered
 * without being named here. Every request carries a VALID profile body: only
 * the security check, or the method, can explain the refusal. The stored
 * profile A is read back after each request, so "unchanged" is always
 * evaluated, whatever the status.
 *
 * <p>Each refusal test is one assertion over the list of every outcome, so a
 * failure shows all of them at once; it first checks that there are routes,
 * since an empty list would compare equal to an empty expectation.
 *
 * <p>MockMvc does not forward to /error: a refusal by sendError has an empty
 * body here. The real 405 over HTTP is proven by AdminProfileLeakTest.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class AdminHomeSecurityTest {

	private static final List<HttpMethod> METHODS = List.of(HttpMethod.GET, HttpMethod.HEAD, HttpMethod.POST,
			HttpMethod.PUT, HttpMethod.PATCH, HttpMethod.DELETE, HttpMethod.OPTIONS);
	private static final List<HttpMethod> UNSAFE = List.of(HttpMethod.POST, HttpMethod.PUT, HttpMethod.PATCH,
			HttpMethod.DELETE);
	/** The methods each route of the admin home is meant to serve (R56). */
	private static final Map<String, Set<HttpMethod>> INTENDED = Map.of(
			"/api/admin/home", Set.of(HttpMethod.GET),
			"/api/admin/home/profile", Set.of(HttpMethod.PUT));
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_LATER', 'From September', 'Nantes', 'Backend developer', 'First line' || CHAR(10) || 'Second line', 'someone@example.com', 'https://www.linkedin.com/in/someone', 'https://github.com/someone', '/cv.pdf', 'Two weeks at school, two weeks at work')";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final List<Object> STORED = Arrays.asList(1, "Someone Example", "SEEKING_JOB", "AVAILABLE_LATER",
			"From September", "Nantes", "Backend developer", "First line\nSecond line", "someone@example.com",
			"https://www.linkedin.com/in/someone", "https://github.com/someone", "/cv.pdf",
			"Two weeks at school, two weeks at work");
	private static final String UNCHANGED = "profile: " + List.of(STORED);
	/** A body the PUT accepts: every refusal below comes from the security check or from the method. */
	private static final String VALID = "{\"fullName\":\"Other Person\",\"status\":\"EMPLOYED\",\"availability\":\"UNAVAILABLE\",\"availabilityNote\":\"Not before March\",\"location\":\"Lyon\",\"title\":\"Java engineer\",\"presentation\":\"Third line\\nFourth line\",\"email\":\"other@example.org\",\"linkedin\":\"https://www.linkedin.com/in/other-person\",\"githubUrl\":\"https://github.com/other-person\",\"cvLink\":\"/resume.pdf\",\"workRhythm\":\"Full time\"}";
	private static final String GENERIC_401 = "401 | {\"error\":\"unauthorized\"} | WWW-Authenticate: none";
	private static final String FORBIDDEN = "403 |  | WWW-Authenticate: none";
	private static final String NOT_ALLOWED = "405 |  | WWW-Authenticate: none";
	private static final String SECURITY_HEADERS = "CSP: " + API_CSP
			+ " | X-Content-Type-Options: nosniff | Referrer-Policy: no-referrer | X-Frame-Options: DENY"
			+ " | Cache-Control: no-cache, no-store, max-age=0, must-revalidate";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private RequestMappingHandlerMapping requestMappingHandlerMapping;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	@BeforeEach
	void storeProfile() {
		HomeTables.clear(jdbcTemplate);
		jdbcTemplate.update(INSERT_PROFILE);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R55, non-emptiness of the routes every test below walks through.
	@Test
	void routesAreNotEmpty() {
		adminHomePaths();
	}

	// R55: without the cookie, whatever the method, and with a valid CSRF token.
	@Test
	void refusesWithoutCookie() throws Exception {
		List<String> paths = adminHomePaths();

		List<String> expected = new ArrayList<>();
		List<String> actual = new ArrayList<>();
		for (String path : paths) {
			for (HttpMethod method : METHODS) {
				expected.add(method + " " + path + " | " + GENERIC_401 + " | " + UNCHANGED);
				actual.add(method + " " + path + " | " + outcome(withBody(method, path).with(csrf())));
			}
		}
		assertEquals(expected, actual);
	}

	// R55: a valid cookie never exempts a state-changing method from the CSRF token.
	@Test
	void refusesWithoutCsrf() throws Exception {
		List<String> paths = adminHomePaths();

		List<String> expected = new ArrayList<>();
		List<String> actual = new ArrayList<>();
		for (String path : paths) {
			for (HttpMethod method : UNSAFE) {
				expected.add(method + " " + path + " | " + FORBIDDEN + " | " + UNCHANGED);
				actual.add(method + " " + path + " | " + outcome(withBody(method, path).cookie(adminCookie())));
			}
		}
		assertEquals(expected, actual);
	}

	// R55: neither the cookie nor the token; the CSRF check comes first.
	@Test
	void refusesWithoutCookieAndCsrf() throws Exception {
		List<String> paths = adminHomePaths();

		List<String> expected = new ArrayList<>();
		List<String> actual = new ArrayList<>();
		for (String path : paths) {
			for (HttpMethod method : UNSAFE) {
				expected.add(method + " " + path + " | " + FORBIDDEN + " | " + UNCHANGED);
				actual.add(method + " " + path + " | " + outcome(withBody(method, path)));
			}
		}
		assertEquals(expected, actual);
	}

	/**
	 * R56: with the cookie and the token, a method the route is not meant to
	 * serve is refused. The intended methods are written in INTENDED, not read
	 * from the mapping, which would follow a wrongly added method; a route
	 * missing from INTENDED has every method tried, so it fails until its
	 * methods are declared. Spring answers HEAD for a GET and OPTIONS for every
	 * route by itself, so these two are not tried as unmapped.
	 */
	@Test
	void refusesUnmappedMethods() throws Exception {
		List<String> paths = adminHomePaths();

		List<String> expected = new ArrayList<>();
		List<String> actual = new ArrayList<>();
		for (String path : paths) {
			for (HttpMethod method : unmappedMethods(path)) {
				expected.add(method + " " + path + " | " + NOT_ALLOWED + " | " + UNCHANGED);
				actual.add(method + " " + path + " | "
						+ outcome(withBody(method, path).cookie(adminCookie()).with(csrf())));
			}
		}
		assertEquals(expected, actual);
	}

	// R57: the headers on each kind of answer of the admin home.
	@Test
	void everyAnswerCarriesTheSecurityHeaders() throws Exception {
		List<String> actual = new ArrayList<>();
		actual.add(headersOf(mockMvc.perform(get(AdminHomeRoutes.HOME_PATH).cookie(adminCookie()))
				.andReturn().getResponse()));
		actual.add(headersOf(mockMvc.perform(profilePut(VALID).cookie(adminCookie()).with(csrf()))
				.andReturn().getResponse()));
		actual.add(headersOf(mockMvc.perform(profilePut("{\"fullName\":").cookie(adminCookie()).with(csrf()))
				.andReturn().getResponse()));
		actual.add(headersOf(mockMvc.perform(get(AdminHomeRoutes.HOME_PATH)).andReturn().getResponse()));
		actual.add(headersOf(mockMvc.perform(profilePut(VALID).cookie(adminCookie())).andReturn().getResponse()));
		HomeTables.clear(jdbcTemplate);
		actual.add(headersOf(mockMvc.perform(get(AdminHomeRoutes.HOME_PATH).cookie(adminCookie()))
				.andReturn().getResponse()));

		assertEquals(List.of("200 | " + SECURITY_HEADERS, "204 | " + SECURITY_HEADERS, "400 | " + SECURITY_HEADERS,
				"401 | " + SECURITY_HEADERS, "403 | " + SECURITY_HEADERS, "503 | " + SECURITY_HEADERS), actual);
	}

	/** The distinct paths of the admin home; checks first that there is one at least. */
	private List<String> adminHomePaths() {
		List<String> paths = routes().stream().map(Route::path).distinct().toList();
		assertFalse(paths.isEmpty(), "no route found under " + AdminHomeRoutes.HOME_PATH);
		return paths;
	}

	private List<Route> routes() {
		return AdminHomeRoutes.discover(requestMappingHandlerMapping);
	}

	/** The methods of METHODS the path is not meant to serve, HEAD and OPTIONS answered as Spring does. */
	private static List<HttpMethod> unmappedMethods(String path) {
		Set<HttpMethod> served = new HashSet<>(INTENDED.getOrDefault(path, Set.of()));
		served.add(HttpMethod.OPTIONS);
		if (served.contains(HttpMethod.GET)) {
			served.add(HttpMethod.HEAD);
		}
		return METHODS.stream().filter(method -> !served.contains(method)).toList();
	}

	private static MockHttpServletRequestBuilder withBody(HttpMethod method, String path) {
		return request(method, path).contentType(MediaType.APPLICATION_JSON).content(VALID);
	}

	private static MockHttpServletRequestBuilder profilePut(String body) {
		return put(AdminHomeRoutes.HOME_PATH + "/profile").contentType(MediaType.APPLICATION_JSON).content(body);
	}

	/** Status, body and WWW-Authenticate of the answer, then the stored profile. */
	private String outcome(MockHttpServletRequestBuilder request) throws Exception {
		MockHttpServletResponse response = mockMvc.perform(request).andReturn().getResponse();
		String wwwAuthenticate = response.getHeader("WWW-Authenticate");
		return response.getStatus() + " | " + response.getContentAsString() + " | WWW-Authenticate: "
				+ (wwwAuthenticate == null ? "none" : wwwAuthenticate) + " | profile: " + storedProfile();
	}

	private static String headersOf(MockHttpServletResponse response) {
		return response.getStatus() + " | CSP: " + response.getHeader("Content-Security-Policy")
				+ " | X-Content-Type-Options: " + response.getHeader("X-Content-Type-Options")
				+ " | Referrer-Policy: " + response.getHeader("Referrer-Policy")
				+ " | X-Frame-Options: " + response.getHeader("X-Frame-Options")
				+ " | Cache-Control: " + response.getHeader("Cache-Control");
	}

	private List<List<Object>> storedProfile() {
		return jdbcTemplate.queryForList(SELECT_PROFILE).stream()
				.map(row -> (List<Object>) new ArrayList<>(row.values()))
				.toList();
	}

	private static Cookie adminCookie() {
		return new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid());
	}
}
