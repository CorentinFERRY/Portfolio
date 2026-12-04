package io.github.corentinferry.config;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.selection.RepositorySelectionRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R19: the admin routes are out of CORS. Even a listed origin, holding a
 * valid cookie, gets no Access-Control-Allow-Origin on
 * GET /api/admin/repositories, nor on its preflight: the admin dashboard is
 * served from the same origin and no other site may read it.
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

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private RepositorySelectionRepository selectionRepository;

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

	private static Cookie adminCookie() {
		return new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid());
	}
}
