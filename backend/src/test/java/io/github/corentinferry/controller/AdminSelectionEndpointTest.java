package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.github.exception.GithubAccessDeniedException;
import io.github.corentinferry.github.exception.GithubAuthenticationFailureException;
import io.github.corentinferry.github.exception.GithubOwnerNotFoundException;
import io.github.corentinferry.github.exception.GithubPaginationViolationException;
import io.github.corentinferry.github.exception.GithubRateLimitExceededException;
import io.github.corentinferry.github.exception.GithubUnavailableException;
import io.github.corentinferry.github.exception.GithubUnexpectedResponseException;
import io.github.corentinferry.github.model.GithubRepository;
import io.github.corentinferry.selection.RepositorySelection;
import io.github.corentinferry.selection.RepositorySelectionRepository;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.stream.Stream;

import static io.github.corentinferry.controller.GithubFailureAssertions.assertGenericFailure;
import static io.github.corentinferry.controller.GithubFailureAssertions.performMasked;
import static io.github.corentinferry.controller.GithubFailureAssertions.statusIs;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static testsupport.ExpectedSecurityHeaders.API_CSP;

/**
 * R26 to R31, R34 and R49: what an authenticated admin gets from
 * PUT /api/admin/repositories/{id}/selection. The id is checked first, then
 * GitHub, and only then is a row written; nothing is written when any step
 * refuses.
 *
 * <p>Every test sets the selection and the answer of the GitHub client it
 * relies on. MockMvc does not print: the GitHub failures carry
 * {@link GithubLeakWitness}, and a printed response would put it in the
 * reports (R22). The repository is a spy so that R27 can prove that no write
 * is even attempted.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(FixedClockConfig.class)
class AdminSelectionEndpointTest {

	private static final String PATH = "/api/admin/repositories/{id}/selection";
	private static final long ID = 42L;
	private static final String INVALID_REQUEST_BODY = "{\"error\":\"invalid_request\"}";
	private static final String NOT_FOUND_BODY = "{\"error\":\"repository_not_found\"}";
	private static final String UNAVAILABLE_BODY = "{\"error\":\"github_unavailable\"}";
	private static final String ERROR_BODY = "{\"error\":\"github_error\"}";

	@Autowired
	private MockMvc mockMvc;

	@MockitoSpyBean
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
		clearInvocations(selectionRepository);
	}

	// R26
	@Test
	void selectsAnExistingRepository() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(
				githubRepo(7L, "other"), githubRepo(ID, "chosen")));

		mockMvc.perform(putAsAdmin(String.valueOf(ID)))
				.andExpect(statusIs(204))
				.andExpect(content().string(""));

		assertEquals(1, selectionRepository.count(), "exactly one row");
		assertTrue(selectionRepository.existsById(ID), "the row holds the selected id");
	}

	// R27: the second PUT answers 204 without even trying to write.
	@Test
	void selectingAnAlreadySelectedRepositoryKeepsOneRowWithoutWriting() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(githubRepo(ID, "chosen")));
		mockMvc.perform(putAsAdmin(String.valueOf(ID))).andExpect(statusIs(204));
		clearInvocations(selectionRepository);

		mockMvc.perform(putAsAdmin(String.valueOf(ID)))
				.andExpect(statusIs(204))
				.andExpect(content().string(""));

		verify(selectionRepository, never()).save(any(RepositorySelection.class));
		assertEquals(1, selectionRepository.count(), "still exactly one row");
	}

	// R28: only [1-9][0-9]{0,18} in ASCII digits, then within the long range.
	@ParameterizedTest
	@ValueSource(strings = {"abc", "0", "-1", "9223372036854775808", "+5", "007", "٤٢"})
	void invalidIdIsGenericBadRequestWithoutGithubOrWrite(String id) throws Exception {
		mockMvc.perform(putAsAdmin(id))
				.andExpect(statusIs(400))
				.andExpect(content().json(INVALID_REQUEST_BODY, JsonCompareMode.STRICT));

		verifyNoInteractions(githubApiClient);
		assertEquals(0, selectionRepository.count(), "no row may be written");
	}

	// R29: a missing route answers 404 too; only the JSON body tells this 404
	// apart, so its content type is checked before it is parsed.
	@Test
	void idAbsentFromGithubIsNotFoundWithoutWrite() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(githubRepo(7L, "other")));

		mockMvc.perform(putAsAdmin(String.valueOf(ID)))
				.andExpect(statusIs(404))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(content().json(NOT_FOUND_BODY, JsonCompareMode.STRICT));

		assertEquals(0, selectionRepository.count(), "no row may be written");
	}

	// R30 and R22
	@ParameterizedTest
	@MethodSource("unavailableFailures")
	void githubUnavailableIs503WithoutWrite(RuntimeException failure) throws Exception {
		when(githubApiClient.listPublicRepositories()).thenThrow(failure);

		MvcResult result = performMasked(mockMvc, putAsAdmin(String.valueOf(ID)));

		assertGenericFailure(result, 503, UNAVAILABLE_BODY, failure);
		assertEquals(0, selectionRepository.count(), "no row may be written");
	}

	// R31 and R22
	@ParameterizedTest
	@MethodSource("otherFailures")
	void otherGithubFailuresAre502WithoutWrite(RuntimeException failure) throws Exception {
		when(githubApiClient.listPublicRepositories()).thenThrow(failure);

		MvcResult result = performMasked(mockMvc, putAsAdmin(String.valueOf(ID)));

		assertGenericFailure(result, 502, ERROR_BODY, failure);
		assertEquals(0, selectionRepository.count(), "no row may be written");
	}

	// R34: the 204 is checked first, since an error answer carries the header too.
	@Test
	void selectionIsNeverStored() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(githubRepo(ID, "chosen")));

		mockMvc.perform(putAsAdmin(String.valueOf(ID)))
				.andExpect(statusIs(204))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
	}

	// R49: the 204 is checked first, since an error answer carries the headers too.
	@Test
	void selectionCarriesSecurityHeaders() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(githubRepo(ID, "chosen")));

		mockMvc.perform(putAsAdmin(String.valueOf(ID)))
				.andExpect(statusIs(204))
				.andExpect(header().string("Content-Security-Policy", API_CSP))
				.andExpect(header().string("Referrer-Policy", "no-referrer"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "DENY"));
	}

	private static Stream<Arguments> unavailableFailures() {
		return Stream.of(
				Arguments.of(new GithubUnavailableException(GithubLeakWitness.MESSAGE)),
				Arguments.of(new GithubRateLimitExceededException(GithubLeakWitness.MESSAGE, 123L)));
	}

	private static Stream<Arguments> otherFailures() {
		return Stream.of(
				Arguments.of(new GithubAuthenticationFailureException(GithubLeakWitness.MESSAGE)),
				Arguments.of(new GithubAccessDeniedException(GithubLeakWitness.MESSAGE)),
				Arguments.of(new GithubOwnerNotFoundException(GithubLeakWitness.MESSAGE)),
				Arguments.of(new GithubUnexpectedResponseException(GithubLeakWitness.MESSAGE)),
				Arguments.of(new GithubPaginationViolationException(GithubLeakWitness.MESSAGE)));
	}

	private static MockHttpServletRequestBuilder putAsAdmin(String id) {
		return put(PATH, id)
				.cookie(new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid()))
				.with(csrf());
	}

	private static GithubRepository githubRepo(long id, String name) {
		return new GithubRepository(id, name, "description-" + id, "https://example.invalid/" + name,
				null, "Java", List.of(), 0, false, false, "2026-01-01T00:00:00Z");
	}
}
