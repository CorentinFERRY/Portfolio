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
 * credentials, so a listed site cannot read or send the admin cookies.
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

	// Positive witness: the origin is really listed and the filter answers,
	// so the refusal above comes from the method, not from the origin.
	@Test
	void preflightGetCsrfFromListedOriginIsAllowedWithoutCredentials() throws Exception {
		mockMvc.perform(options(AuthHttp.CSRF)
						.header("Origin", LISTED_ORIGIN)
						.header("Access-Control-Request-Method", "GET"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", LISTED_ORIGIN))
				.andExpect(header().string("Access-Control-Allow-Methods", "GET"))
				.andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
	}

	// A listed origin may read the 204, but without Allow-Credentials a browser
	// neither sends nor stores the cookies of a credentialed cross-origin fetch.
	@Test
	void getCsrfFromListedOriginNeverAllowsCredentials() throws Exception {
		mockMvc.perform(get(AuthHttp.CSRF).header("Origin", LISTED_ORIGIN))
				.andExpect(status().isNoContent())
				.andExpect(header().string("Access-Control-Allow-Origin", LISTED_ORIGIN))
				.andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
	}
}
