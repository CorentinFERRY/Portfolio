package io.github.corentinferry.config;

import io.github.corentinferry.home.Availability;
import io.github.corentinferry.home.HomeProfile;
import io.github.corentinferry.home.HomeProfileRepository;
import io.github.corentinferry.home.ProfileStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import testsupport.HomeTables;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R15 (slice 11c): GET /api/home follows the CORS policy of /api/**, as
 * CorsConfigTest proves it for /api/projects: listed origins may read it with
 * GET, every other cross-origin request is rejected by the CORS filter. The
 * security headers are R16's, in HomeSecurityConfigTest.
 *
 * <p>MockMvc serves {@code http://localhost:80}, so no origin used here is
 * same-origin.
 */
@ActiveProfiles("test")
@SpringBootTest(properties = "portfolio.cors.allowed-origins=https://portfolio.example,http://localhost:5173")
@AutoConfigureMockMvc
class HomeCorsConfigTest {

	private static final String ALLOWED_ORIGIN = "https://portfolio.example";
	private static final String UNLISTED_ORIGIN = "https://unlisted.example";
	private static final String CORS_REJECTION_BODY = "Invalid CORS request";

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

	@Test
	void allowedOriginGetEchoesThatOriginWithoutCredentials() throws Exception {
		saveProfile();

		mockMvc.perform(get("/api/home").header("Origin", ALLOWED_ORIGIN))
				.andExpect(status().isOk())
				.andExpect(header().stringValues("Access-Control-Allow-Origin", ALLOWED_ORIGIN))
				.andExpect(header().doesNotExist("Access-Control-Allow-Credentials"))
				.andExpect(header().stringValues("Vary", hasItem("Origin")));
	}

	@Test
	void allowedOriginPreflightForGetAllowsGetOnly() throws Exception {
		mockMvc.perform(options("/api/home")
						.header("Origin", ALLOWED_ORIGIN)
						.header("Access-Control-Request-Method", "GET"))
				.andExpect(status().isOk())
				.andExpect(header().stringValues("Access-Control-Allow-Origin", ALLOWED_ORIGIN))
				.andExpect(header().string("Access-Control-Allow-Methods", "GET"))
				.andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
	}

	@Test
	void unlistedOriginGetIsRejectedByCors() throws Exception {
		saveProfile();

		mockMvc.perform(get("/api/home").header("Origin", UNLISTED_ORIGIN))
				.andExpect(status().isForbidden())
				// The body tells a CORS rejection apart from the deny-by-default 403.
				.andExpect(content().string(CORS_REJECTION_BODY))
				.andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
	}

	@Test
	void allowedOriginPreflightForPostIsRejectedByCors() throws Exception {
		mockMvc.perform(options("/api/home")
						.header("Origin", ALLOWED_ORIGIN)
						.header("Access-Control-Request-Method", "POST"))
				.andExpect(status().isForbidden())
				.andExpect(content().string(CORS_REJECTION_BODY))
				.andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
	}

	@Test
	void unlistedOriginPreflightForGetIsRejectedByCors() throws Exception {
		mockMvc.perform(options("/api/home")
						.header("Origin", UNLISTED_ORIGIN)
						.header("Access-Control-Request-Method", "GET"))
				.andExpect(status().isForbidden())
				.andExpect(content().string(CORS_REJECTION_BODY))
				.andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
	}

	private void saveProfile() {
		profiles.save(new HomeProfile("Someone Example", ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_NOW,
				"From September", "Nantes", "Backend developer", "First line\nSecond line", "someone@example.com",
				"https://www.linkedin.com/in/someone", "https://github.com/someone", "/cv.pdf",
				"Two weeks at school, two weeks at work"));
	}

}
