package io.github.corentinferry.config;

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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import testsupport.HomeTables;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static testsupport.CorsSourceReader.corsSourceOf;
import static testsupport.CorsSourceReader.parsedRequest;

/**
 * R58 of slice 11d: the admin home is out of CORS. Even a listed origin,
 * holding a valid cookie, gets no Access-Control-Allow-Origin on
 * GET /api/admin/home, nor on the preflight of PUT /api/admin/home/profile;
 * the admin dashboard is served from the same origin, and its own PUT, which a
 * browser always sends with Origin, is still served.
 *
 * <p>MockMvc serves {@code http://localhost:80}: the listed origin is a real
 * cross-origin request, and {@code http://localhost} is the same origin. Each
 * test is one assertion over one neutral text.
 */
@ActiveProfiles("test")
@SpringBootTest(properties = "portfolio.cors.allowed-origins=https://portfolio.example")
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class AdminHomeCorsTest {

	private static final String HOME_PATH = "/api/admin/home";
	private static final String PROFILE_PATH = "/api/admin/home/profile";
	private static final String LISTED_ORIGIN = "https://portfolio.example";
	private static final String SAME_ORIGIN = "http://localhost";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_LATER', 'From September', 'Nantes', 'Backend developer', 'First line' || CHAR(10) || 'Second line', 'someone@example.com', 'https://www.linkedin.com/in/someone', 'https://github.com/someone', '/cv.pdf', 'Two weeks at school, two weeks at work')";
	private static final String SELECT_FULL_NAME = "SELECT full_name FROM home_profile ORDER BY id";
	private static final String VALID = "{\"fullName\":\"Other Person\",\"status\":\"EMPLOYED\",\"availability\":\"UNAVAILABLE\",\"availabilityNote\":\"Not before March\",\"location\":\"Lyon\",\"title\":\"Java engineer\",\"presentation\":\"Third line\\nFourth line\",\"email\":\"other@example.org\",\"linkedin\":\"https://www.linkedin.com/in/other-person\",\"githubUrl\":\"https://github.com/other-person\",\"cvLink\":\"/resume.pdf\",\"workRhythm\":\"Full time\"}";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private FilterChainProxy filterChainProxy;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	/** A profile is stored, so that a request let through would be served, not refused for its absence. */
	@BeforeEach
	void storeProfile() {
		HomeTables.clear(jdbcTemplate);
		jdbcTemplate.update(INSERT_PROFILE);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate);
	}

	// R58
	@Test
	void listedOriginGetsNoAllowOrigin() throws Exception {
		MockHttpServletResponse response = mockMvc.perform(get(HOME_PATH)
						.header("Origin", LISTED_ORIGIN)
						.cookie(adminCookie()))
				.andReturn().getResponse();

		assertEquals("403 | Access-Control-Allow-Origin: null", corsOutcome(response));
	}

	// R58
	@Test
	void putPreflightFromListedOriginIsRefused() throws Exception {
		MockHttpServletResponse response = mockMvc.perform(options(PROFILE_PATH)
						.header("Origin", LISTED_ORIGIN)
						.header("Access-Control-Request-Method", "PUT"))
				.andReturn().getResponse();

		assertEquals("403 | Access-Control-Allow-Origin: null", corsOutcome(response));
	}

	// R58, positive witness: a browser sends Origin with a PUT, even to its own origin.
	@Test
	void sameOriginUpdateIsServed() throws Exception {
		MockHttpServletResponse response = mockMvc.perform(put(PROFILE_PATH)
						.header("Origin", SAME_ORIGIN)
						.cookie(adminCookie())
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content(VALID))
				.andReturn().getResponse();

		assertEquals("204 | Access-Control-Allow-Origin: null | full names: [Other Person]",
				corsOutcome(response) + " | full names: " + jdbcTemplate.queryForList(SELECT_FULL_NAME, String.class));
	}

	/**
	 * R58, the admin layer on its own: the preflight above cannot tell it
	 * apart, since /api/** allows GET only and refuses a PUT preflight too.
	 * This asks the CORS source of the security chain which configuration
	 * covers each path, with /api/projects as the witness of a listed origin.
	 */
	@Test
	void adminCorsRuleCoversBothPaths() {
		CorsConfigurationSource source = corsSourceOf(filterChainProxy);

		List<String> outcomes = new ArrayList<>();
		outcomes.add("projects: " + originOutcome(source.getCorsConfiguration(parsedRequest("GET", "/api/projects"))));
		outcomes.add("GET " + HOME_PATH + ": "
				+ originOutcome(source.getCorsConfiguration(parsedRequest("GET", HOME_PATH))));
		outcomes.add("PUT " + PROFILE_PATH + ": "
				+ originOutcome(source.getCorsConfiguration(parsedRequest("PUT", PROFILE_PATH))));

		assertEquals(List.of(
				"projects: listed origin allowed: " + LISTED_ORIGIN + ", origins: [" + LISTED_ORIGIN + "], patterns: null",
				"GET " + HOME_PATH + ": listed origin allowed: null, origins: null, patterns: null",
				"PUT " + PROFILE_PATH + ": listed origin allowed: null, origins: null, patterns: null"), outcomes);
	}

	private static String corsOutcome(MockHttpServletResponse response) {
		return response.getStatus() + " | Access-Control-Allow-Origin: "
				+ response.getHeader("Access-Control-Allow-Origin");
	}

	private static String originOutcome(CorsConfiguration configuration) {
		if (configuration == null) {
			return "no configuration";
		}
		return "listed origin allowed: " + configuration.checkOrigin(LISTED_ORIGIN) + ", origins: "
				+ configuration.getAllowedOrigins() + ", patterns: " + configuration.getAllowedOriginPatterns();
	}

	private static Cookie adminCookie() {
		return new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid());
	}
}
