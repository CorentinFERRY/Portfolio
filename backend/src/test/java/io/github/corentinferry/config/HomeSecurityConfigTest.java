package io.github.corentinferry.config;

import java.util.stream.Stream;

import io.github.corentinferry.home.Availability;
import io.github.corentinferry.home.HomeProfile;
import io.github.corentinferry.home.HomeProfileRepository;
import io.github.corentinferry.home.ProfileStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import testsupport.HomeTables;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static testsupport.ExpectedSecurityHeaders.API_CSP;

/**
 * R14, R16 and R17 (slice 11c): GET /api/home is the only call the rule
 * permits, on that exact path only, and its answers carry the security
 * headers of slice 8 and are never cached. A profile is saved wherever a
 * permitted call would succeed, so that a method let through by mistake gets
 * an answer other than 403.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class HomeSecurityConfigTest {

	/** The value written by Spring Security, read in CacheControlHeadersWriter (spring-security-web 7.1.1). */
	private static final String NEVER_CACHED = "no-cache, no-store, max-age=0, must-revalidate";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HomeProfileRepository profiles;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void emptyTablesBefore() {
		HomeTables.clear(jdbcTemplate);
	}

	@AfterEach
	void emptyTablesAfter() {
		HomeTables.clear(jdbcTemplate);
	}

	// R14: the CSRF token lets the unsafe methods reach the authorization rules,
	// so their 403 is the deny-by-default one; HEAD and OPTIONS are safe methods
	// and are sent without Origin, so that OPTIONS is not a preflight.
	@ParameterizedTest
	@MethodSource("otherMethods")
	void refusesEveryOtherMethod(HttpMethod method, boolean withCsrf) throws Exception {
		saveProfile();
		MockHttpServletRequestBuilder call = request(method, "/api/home");
		if (withCsrf) {
			call.with(csrf());
		}

		mockMvc.perform(call)
				.andExpect(status().isForbidden());
	}

	// R14
	@ParameterizedTest
	@ValueSource(strings = {"/api/home/", "/api/home/extra"})
	void refusesAnyOtherPath(String path) throws Exception {
		saveProfile();

		mockMvc.perform(get(path))
				.andExpect(status().isForbidden());
	}

	// R16
	@Test
	void okResponseCarriesSecurityHeaders() throws Exception {
		saveProfile();

		mockMvc.perform(get("/api/home"))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Security-Policy", API_CSP))
				.andExpect(header().string("Referrer-Policy", "no-referrer"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "DENY"));
	}

	// R16
	@Test
	void unavailableResponseCarriesSecurityHeaders() throws Exception {
		mockMvc.perform(get("/api/home"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(header().string("Content-Security-Policy", API_CSP))
				.andExpect(header().string("Referrer-Policy", "no-referrer"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "DENY"));
	}

	// R16
	@Test
	void forbiddenResponseCarriesSecurityHeaders() throws Exception {
		saveProfile();

		mockMvc.perform(post("/api/home").with(csrf()))
				.andExpect(status().isForbidden())
				.andExpect(header().string("Content-Security-Policy", API_CSP))
				.andExpect(header().string("Referrer-Policy", "no-referrer"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "DENY"));
	}

	// R17
	@Test
	void okResponseIsNeverCached() throws Exception {
		saveProfile();

		mockMvc.perform(get("/api/home"))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", NEVER_CACHED));
	}

	// R17
	@Test
	void unavailableResponseIsNeverCached() throws Exception {
		mockMvc.perform(get("/api/home"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(header().string("Cache-Control", NEVER_CACHED));
	}

	private static Stream<Arguments> otherMethods() {
		return Stream.of(
				Arguments.of(HttpMethod.POST, true),
				Arguments.of(HttpMethod.PUT, true),
				Arguments.of(HttpMethod.DELETE, true),
				Arguments.of(HttpMethod.PATCH, true),
				Arguments.of(HttpMethod.HEAD, false),
				Arguments.of(HttpMethod.OPTIONS, false));
	}

	private void saveProfile() {
		profiles.save(new HomeProfile("Someone Example", ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_NOW,
				"From September", "Nantes", "Backend developer", "First line\nSecond line", "someone@example.com",
				"https://www.linkedin.com/in/someone", "https://github.com/someone", "/cv.pdf",
				"Two weeks at school, two weeks at work"));
	}

}
