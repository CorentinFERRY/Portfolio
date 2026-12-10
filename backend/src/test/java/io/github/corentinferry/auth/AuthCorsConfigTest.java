package io.github.corentinferry.auth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R22: the auth cookies did not widen CORS. Even a listed origin cannot send
 * a cross-origin POST to login or logout, and no response ever allows
 * credentials, so a listed site cannot read or send the admin cookies. Since
 * slice 10b (R3), it cannot call the csrf route either.
 *
 * <p>MockMvc serves {@code http://localhost:80}, so the origin used here is a
 * real cross-origin request.
 */
@ActiveProfiles("test")
@SpringBootTest(properties = "portfolio.cors.allowed-origins=https://portfolio.example")
@AutoConfigureMockMvc
class AuthCorsConfigTest {

	private static final String LISTED_ORIGIN = "https://portfolio.example";
	private static final String CORS_REJECTION_BODY = "Invalid CORS request";

	@Autowired
	private MockMvc mockMvc;

	// The CORS filter itself refuses: its body tells this 403 apart from the
	// default denial, which has an empty body under MockMvc.
	@ParameterizedTest(name = "preflight POST {0}")
	@ValueSource(strings = {"/api/auth/login", "/api/auth/logout"})
	void preflightPostFromListedOriginIsRejectedWithoutCredentials(String path) throws Exception {
		mockMvc.perform(options(path)
						.header("Origin", LISTED_ORIGIN)
						.header("Access-Control-Request-Method", "POST"))
				.andExpect(status().isForbidden())
				.andExpect(content().string(CORS_REJECTION_BODY))
				.andExpect(header().doesNotExist("Access-Control-Allow-Origin"))
				.andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
	}

	// Slice 10b, R3: GET is allowed on /api/**, so only the rule of the auth
	// routes can refuse this preflight.
	@Test
	void preflightGetCsrfFromListedOriginIsRejected() throws Exception {
		mockMvc.perform(options(AuthHttp.CSRF)
						.header("Origin", LISTED_ORIGIN)
						.header("Access-Control-Request-Method", "GET"))
				.andExpectAll(
						header().doesNotExist("Access-Control-Allow-Origin"),
						header().doesNotExist("Access-Control-Allow-Credentials"),
						status().isForbidden(),
						content().string(CORS_REJECTION_BODY));
	}

	// Slice 10b, R3: the request is refused before the controller, so it gets
	// no CSRF cookie either.
	@Test
	void getCsrfFromListedOriginIsRejectedWithoutCookie() throws Exception {
		mockMvc.perform(get(AuthHttp.CSRF).header("Origin", LISTED_ORIGIN))
				.andExpectAll(
						header().doesNotExist("Access-Control-Allow-Origin"),
						header().doesNotExist("Access-Control-Allow-Credentials"),
						header().doesNotExist("Set-Cookie"),
						status().isForbidden(),
						content().string(CORS_REJECTION_BODY));
	}

	// Positive witness: the origin is really listed and the filter answers, so
	// the refusals above do not come from an empty allow list.
	@Test
	void preflightGetProjectsFromListedOriginIsAllowedWithoutCredentials() throws Exception {
		mockMvc.perform(options("/api/projects")
						.header("Origin", LISTED_ORIGIN)
						.header("Access-Control-Request-Method", "GET"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", LISTED_ORIGIN))
				.andExpect(header().string("Access-Control-Allow-Methods", "GET"))
				.andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
	}
}
