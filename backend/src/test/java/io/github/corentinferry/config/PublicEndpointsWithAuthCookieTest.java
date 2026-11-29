package io.github.corentinferry.config;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.selection.RepositorySelectionService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Date;
import java.util.List;
import java.util.stream.Stream;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R10: the auth cookie is read on protected paths only. A browser keeps
 * sending a stale or broken cookie to every path, and the public pages must
 * keep working for it: no cookie may ever turn a public request into a 401.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class PublicEndpointsWithAuthCookieTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private RepositorySelectionService selectionService;

	@MockitoBean
	private GithubApiClient githubApiClient;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	@BeforeEach
	void emptySelection() {
		when(selectionService.list()).thenReturn(List.of());
	}

	static Stream<Arguments> publicPathsAndCookies() {
		Stream<Named<String>> cookies = Stream.of(
				Named.of("valid", TestJwts.valid()),
				Named.of("tampered", TestJwts.tamperedPayload(TestJwts.validClaims()
						.expirationTime(Date.from(TestJwts.NOW.plusSeconds(86_400))).build())),
				Named.of("expired", TestJwts.hs256(TestJwts.validClaims()
						.expirationTime(Date.from(TestJwts.NOW.minusSeconds(1))).build())),
				Named.of("unsigned", TestJwts.unsigned(TestJwts.validClaims().build())),
				Named.of("garbage", "not-a-jwt"),
				Named.of("empty", ""));
		return cookies.flatMap(cookie -> Stream.of(
				Arguments.of("/api/health", cookie),
				Arguments.of("/api/projects", cookie)));
	}

	@ParameterizedTest(name = "{0} with a {1} cookie")
	@MethodSource("publicPathsAndCookies")
	void publicEndpointIgnoresAuthCookie(String path, String token) throws Exception {
		mockMvc.perform(get(path).cookie(new Cookie(TestJwts.COOKIE_NAME, token)))
				.andExpect(status().isOk())
				.andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("publicPaths")
	void publicEndpointIgnoresDuplicateAuthCookies(String path) throws Exception {
		mockMvc.perform(get(path).cookie(
						new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid()),
						new Cookie(TestJwts.COOKIE_NAME, "not-a-jwt")))
				.andExpect(status().isOk());
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("publicPaths")
	void publicEndpointIgnoresInvalidBearerHeader(String path) throws Exception {
		mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
				.andExpect(status().isOk())
				.andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE));
	}

	// A denied route outside the protected paths keeps its 403: the 401 entry
	// point must not spread to every path.
	@Test
	void deniedRouteWithInvalidCookieStaysForbidden() throws Exception {
		mockMvc.perform(get("/api/unknown").cookie(new Cookie(TestJwts.COOKIE_NAME, "not-a-jwt")))
				.andExpect(status().isForbidden())
				.andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE));
	}

	static Stream<String> publicPaths() {
		return Stream.of("/api/health", "/api/projects");
	}
}
