package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.github.exception.GithubAuthenticationFailureException;
import io.github.corentinferry.github.exception.GithubUnavailableException;
import io.github.corentinferry.github.model.GithubRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.stream.Stream;

import static io.github.corentinferry.controller.GithubFailureAssertions.performMasked;
import static io.github.corentinferry.controller.GithubFailureAssertions.statusIs;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

/**
 * R36 to R40, R43 and R44: what an authenticated admin gets from
 * DELETE /api/admin/repositories/{id}/selection. The id is checked, then the
 * row is deleted; GitHub is never called, so neither a GitHub failure nor an
 * id GitHub no longer returns can stop a removal.
 *
 * <p>Rows are written and counted by JDBC, never through JPA, so that a
 * deletion is seen in the database itself and the setup does not depend on
 * how the entity is loaded. MockMvc does not print: the GitHub failures of
 * R39 carry {@link GithubLeakWitness}, and a printed response would put it in
 * the reports (R22).
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(FixedClockConfig.class)
class AdminDeselectionEndpointTest {

	private static final String PATH = "/api/admin/repositories/{id}/selection";
	private static final long ID = 42L;
	private static final long OTHER_ID = 7L;
	private static final String INVALID_REQUEST_BODY = "{\"error\":\"invalid_request\"}";
	private static final String API_CSP =
			"default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoBean
	private GithubApiClient githubApiClient;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	@BeforeEach
	void emptySelection() {
		jdbcTemplate.update("DELETE FROM repository_selection");
	}

	// R36: only the targeted row goes.
	@Test
	void deselectsASelectedRepository() throws Exception {
		insertSelection(ID);
		insertSelection(OTHER_ID);

		mockMvc.perform(deleteAsAdmin(String.valueOf(ID)))
				.andExpect(statusIs(204))
				.andExpect(content().string(""));

		assertEquals(0, rowsFor(ID), "the selected row must be deleted");
		assertEquals(1, rowsFor(OTHER_ID), "the other row must be kept");
		verifyNoInteractions(githubApiClient);
	}

	// R37
	@Test
	void deselectingANeverSelectedIdIsNoContent() throws Exception {
		insertSelection(OTHER_ID);

		mockMvc.perform(deleteAsAdmin(String.valueOf(ID)))
				.andExpect(statusIs(204))
				.andExpect(content().string(""));

		assertEquals(1, rowsFor(OTHER_ID), "the other row must be kept");
		assertEquals(1, totalRows(), "no row may be added or deleted");
		verifyNoInteractions(githubApiClient);
	}

	// R37
	@Test
	void deselectingTwiceIsNoContent() throws Exception {
		insertSelection(ID);
		mockMvc.perform(deleteAsAdmin(String.valueOf(ID))).andExpect(statusIs(204));

		mockMvc.perform(deleteAsAdmin(String.valueOf(ID)))
				.andExpect(statusIs(204))
				.andExpect(content().string(""));

		assertEquals(0, rowsFor(ID), "the row must stay deleted");
		verifyNoInteractions(githubApiClient);
	}

	// R38: a repository deleted at GitHub must still leave the selection.
	@Test
	void deselectsAnOrphanSelection() throws Exception {
		insertSelection(ID);
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(githubRepo(OTHER_ID)));

		mockMvc.perform(deleteAsAdmin(String.valueOf(ID)))
				.andExpect(statusIs(204))
				.andExpect(content().string(""));

		assertEquals(0, rowsFor(ID), "the orphan row must be deleted");
		verifyNoInteractions(githubApiClient);
	}

	// R39 and R22: GitHub would fail with the witness if it were called. The
	// checks are masked, so that a regression that calls it shows no witness.
	@ParameterizedTest
	@MethodSource("githubFailures")
	void githubFailureNeverReachesTheDeselection(RuntimeException failure) throws Exception {
		insertSelection(ID);
		when(githubApiClient.listPublicRepositories()).thenThrow(failure);

		MvcResult result = performMasked(mockMvc, deleteAsAdmin(String.valueOf(ID)));

		statusIs(204).match(result);
		String body = result.getResponse().getContentAsString();
		assertTrue(body.isEmpty(), () -> "the 204 must have no body, length " + body.length());
		verifyNoInteractions(githubApiClient);
		assertEquals(0, rowsFor(ID), "the row must be deleted");
	}

	// R40: the same rule as the PUT. Rows 5, 7 and 42 are what "+5", "007" and
	// "٤٢" would become if the id were parsed leniently: none may be deleted.
	@ParameterizedTest
	@ValueSource(strings = {"abc", "0", "-1", "9223372036854775808", "+5", "007", "٤٢"})
	void invalidIdIsGenericBadRequestWithoutGithubOrDelete(String id) throws Exception {
		insertSelection(5L);
		insertSelection(OTHER_ID);
		insertSelection(ID);

		mockMvc.perform(deleteAsAdmin(id))
				.andExpect(statusIs(400))
				.andExpect(content().json(INVALID_REQUEST_BODY, JsonCompareMode.STRICT));

		verifyNoInteractions(githubApiClient);
		assertEquals(3, totalRows(), "no row may be deleted");
	}

	// R43: the 204 is checked first, since an error answer carries the header too.
	@Test
	void deselectionIsNeverStored() throws Exception {
		insertSelection(ID);

		mockMvc.perform(deleteAsAdmin(String.valueOf(ID)))
				.andExpect(statusIs(204))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
	}

	// R44: the 204 is checked first, for the same reason.
	@Test
	void deselectionCarriesSecurityHeaders() throws Exception {
		insertSelection(ID);

		mockMvc.perform(deleteAsAdmin(String.valueOf(ID)))
				.andExpect(statusIs(204))
				.andExpect(header().string("Content-Security-Policy", API_CSP))
				.andExpect(header().string("Referrer-Policy", "no-referrer"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "DENY"));
	}

	private static Stream<Arguments> githubFailures() {
		return Stream.of(
				Arguments.of(new GithubUnavailableException(GithubLeakWitness.MESSAGE)),
				Arguments.of(new GithubAuthenticationFailureException(GithubLeakWitness.MESSAGE)));
	}

	private void insertSelection(long id) {
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", id);
	}

	private int rowsFor(long id) {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM repository_selection WHERE github_id = ?", Integer.class, id);
	}

	private int totalRows() {
		return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM repository_selection", Integer.class);
	}

	private static MockHttpServletRequestBuilder deleteAsAdmin(String id) {
		return delete(PATH, id)
				.cookie(new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid()))
				.with(csrf());
	}

	private static GithubRepository githubRepo(long id) {
		return new GithubRepository(id, "repo-" + id, "description-" + id, "https://example.invalid/repo-" + id,
				null, "Java", List.of(), 0, false, false, "2026-01-01T00:00:00Z");
	}
}
