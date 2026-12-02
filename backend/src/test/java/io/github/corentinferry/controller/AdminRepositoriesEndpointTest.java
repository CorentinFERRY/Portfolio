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
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.StringJoiner;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

/**
 * R11 to R18 and R20 to R22: what an authenticated admin reads at
 * GET /api/admin/repositories. Every repository GitHub returns is listed in
 * the order of the public cards, marked with its selection, never stored by a
 * cache, and a GitHub failure gets the same generic answer as /api/projects.
 *
 * <p>Every test sets the selection and the answer of the GitHub client it
 * relies on. The status matcher shows the cause chain of the resolved
 * exception, masked, and only when the status is wrong.
 *
 * <p>MockMvc does not print: on a failure it would write the whole response,
 * witness included, to the output that the test reports capture (R22).
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(FixedClockConfig.class)
class AdminRepositoriesEndpointTest {

	private static final String PATH = "/api/admin/repositories";
	private static final String API_CSP =
			"default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";
	private static final String UNAVAILABLE_BODY = "{\"error\":\"github_unavailable\"}";
	private static final String ERROR_BODY = "{\"error\":\"github_error\"}";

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

	// R11: exactly the 6 fields of the admin DTO. The second repository has no
	// https URL and null fields: the admin list keeps it, unlike the public one.
	@Test
	void listsEveryGithubRepositoryWithExactlySixFields() throws Exception {
		select(1L);
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(
				githubRepo(1L, "r1", "2026-10-01T00:00:00Z"),
				new GithubRepository(2L, "insecure-nulls", null, "http://example.invalid/insecure-nulls",
						null, null, List.of(), 0, false, false, null)));

		mockMvc.perform(getAsAdmin())
				.andExpect(statusIs(200))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$", hasSize(2)))
				.andExpect(jsonPath("$[0].*", hasSize(6)))
				.andExpect(jsonPath("$[0].id").value(1))
				.andExpect(jsonPath("$[0].name").value("r1"))
				.andExpect(jsonPath("$[0].description").value("description-1"))
				.andExpect(jsonPath("$[0].language").value("Java-1"))
				.andExpect(jsonPath("$[0].pushedAt").value("2026-10-01T00:00:00Z"))
				.andExpect(jsonPath("$[0].selected").value(true))
				.andExpect(jsonPath("$[1].*", hasSize(6)))
				.andExpect(jsonPath("$[1].id").value(2))
				.andExpect(jsonPath("$[1].name").value("insecure-nulls"))
				.andExpect(jsonPath("$[1].description").value(nullValue()))
				.andExpect(jsonPath("$[1].language").value(nullValue()))
				.andExpect(jsonPath("$[1].pushedAt").value(nullValue()))
				.andExpect(jsonPath("$[1].selected").value(false));
	}

	// R12
	@Test
	void marksOnlySelectedRepositoriesAsSelected() throws Exception {
		select(10L, 30L);
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(
				githubRepo(10L, "first", "2026-03-01T00:00:00Z"),
				githubRepo(20L, "second", "2026-02-01T00:00:00Z"),
				githubRepo(30L, "third", "2026-01-01T00:00:00Z")));

		mockMvc.perform(getAsAdmin())
				.andExpect(statusIs(200))
				.andExpect(jsonPath("$", hasSize(3)))
				.andExpect(jsonPath("$[0].id").value(10))
				.andExpect(jsonPath("$[0].selected").value(true))
				.andExpect(jsonPath("$[1].id").value(20))
				.andExpect(jsonPath("$[1].selected").value(false))
				.andExpect(jsonPath("$[2].id").value(30))
				.andExpect(jsonPath("$[2].selected").value(true));
	}

	// R13: unlike /api/projects, an empty selection does not skip GitHub.
	@Test
	void callsGithubEvenWhenNothingIsSelected() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(
				githubRepo(1L, "r1", "2026-02-01T00:00:00Z"),
				githubRepo(2L, "r2", "2026-01-01T00:00:00Z")));

		mockMvc.perform(getAsAdmin())
				.andExpect(statusIs(200))
				.andExpect(jsonPath("$", hasSize(2)))
				.andExpect(jsonPath("$[0].selected").value(false))
				.andExpect(jsonPath("$[1].selected").value(false));

		verify(githubApiClient, times(1)).listPublicRepositories();
	}

	// R14
	@Test
	void emptyGithubListIsAnEmptyArray() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of());

		mockMvc.perform(getAsAdmin())
				.andExpect(statusIs(200))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(content().json("[]", JsonCompareMode.STRICT));
	}

	// R15: the order of GET /api/projects.
	@Test
	void sortsByPushedAtDescendingWithNullLast() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(
				githubRepo(2L, "old", "2026-01-01T00:00:00Z"),
				githubRepo(4L, "never-pushed", null),
				githubRepo(1L, "new", "2026-12-01T00:00:00Z"),
				githubRepo(3L, "middle", "2026-10-01T00:00:00Z")));

		mockMvc.perform(getAsAdmin())
				.andExpect(statusIs(200))
				.andExpect(jsonPath("$", hasSize(4)))
				.andExpect(jsonPath("$[0].id").value(1))
				.andExpect(jsonPath("$[1].id").value(3))
				.andExpect(jsonPath("$[2].id").value(2))
				.andExpect(jsonPath("$[3].id").value(4));
	}

	// R16: known limit, a selection GitHub no longer returns is not shown.
	@Test
	void selectedIdMissingFromGithubIsNotListed() throws Exception {
		select(404L, 1L);
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(
				githubRepo(1L, "kept", "2026-02-01T00:00:00Z")));

		mockMvc.perform(getAsAdmin())
				.andExpect(statusIs(200))
				.andExpect(jsonPath("$", hasSize(1)))
				.andExpect(jsonPath("$[0].id").value(1))
				.andExpect(jsonPath("$[0].selected").value(true));
	}

	// R17: the 200 is checked first, since an error answer carries the header too.
	@Test
	void successIsNeverStored() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(
				githubRepo(1L, "r1", "2026-02-01T00:00:00Z")));

		mockMvc.perform(getAsAdmin())
				.andExpect(statusIs(200))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")));
	}

	// R18
	@Test
	void successCarriesSecurityHeaders() throws Exception {
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(
				githubRepo(1L, "r1", "2026-02-01T00:00:00Z")));

		mockMvc.perform(getAsAdmin())
				.andExpect(statusIs(200))
				.andExpect(header().string("Content-Security-Policy", API_CSP))
				.andExpect(header().string("Referrer-Policy", "no-referrer"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "DENY"));
	}

	// R20 and R22
	@ParameterizedTest
	@MethodSource("unavailableFailures")
	void githubUnavailableIs503WithoutInternalDetails(RuntimeException failure) throws Exception {
		when(githubApiClient.listPublicRepositories()).thenThrow(failure);

		MvcResult result = performMasked(getAsAdmin());

		assertGenericFailure(result, 503, UNAVAILABLE_BODY, failure);
	}

	// R21 and R22
	@ParameterizedTest
	@MethodSource("otherFailures")
	void otherGithubFailuresAre502WithoutInternalDetails(RuntimeException failure) throws Exception {
		when(githubApiClient.listPublicRepositories()).thenThrow(failure);

		MvcResult result = performMasked(getAsAdmin());

		assertGenericFailure(result, 502, ERROR_BODY, failure);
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

	/**
	 * One assertAll, so that every check is evaluated even when another fails.
	 * No check compares the body with assertEquals: its failure message would
	 * append the raw body, witness included (R22). Messages are masked and
	 * built only on failure.
	 */
	private static void assertGenericFailure(MvcResult result, int expectedStatus, String expectedBody,
			RuntimeException failure) throws Exception {
		String body = result.getResponse().getContentAsString();
		String contentType = result.getResponse().getContentType();
		List<String> fragments = GithubLeakWitness.FORBIDDEN_FRAGMENTS;
		assertFalse(fragments.isEmpty(), "no fragment to search: the absences below would mean nothing");

		List<Executable> checks = new ArrayList<>();
		checks.add(() -> assertEquals(expectedStatus, result.getResponse().getStatus(),
				() -> "status, response body: " + mask(body)
						+ ", resolved exception: " + mask(causeChain(result.getResolvedException()))));
		checks.add(() -> assertTrue(expectedBody.equals(body),
				() -> "expected response body " + expectedBody + ", got: " + mask(body)));
		checks.add(() -> assertTrue(contentType != null
						&& MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(contentType)),
				() -> "content type: " + contentType));
		for (int index = 0; index < fragments.size(); index++) {
			String fragment = fragments.get(index);
			int number = index;
			checks.add(() -> assertFalse(containsIgnoringCase(body, fragment),
					() -> "response body quotes forbidden fragment #" + number));
		}
		String failureType = failure.getClass().getSimpleName();
		checks.add(() -> assertFalse(containsIgnoringCase(body, failureType),
				() -> "response body names the exception type " + failureType));
		checks.add(() -> assertNull(result.getResponse().getHeader(HttpHeaders.RETRY_AFTER),
				"Retry-After must not reveal the upstream rate limit"));
		assertAll(checks.stream());
	}

	/**
	 * MockMvc rethrows an exception that no handler resolved, before any
	 * masked assertion runs, and its message quotes the witness. The failure
	 * keeps the masked cause chain only, not the exception itself, so that no
	 * report shows the raw message (R22).
	 */
	private MvcResult performMasked(MockHttpServletRequestBuilder request) {
		try {
			return mockMvc.perform(request).andReturn();
		} catch (Exception exception) {
			return fail(() -> "request failed before any assertion: " + mask(causeChain(exception)));
		}
	}

	/** The status, with the cause chain of the resolved exception when it is wrong. */
	private static ResultMatcher statusIs(int expected) {
		return result -> assertEquals(expected, result.getResponse().getStatus(),
				() -> "status, resolved exception: " + mask(causeChain(result.getResolvedException())));
	}

	private static String causeChain(Throwable throwable) {
		if (throwable == null) {
			return "none";
		}
		StringJoiner chain = new StringJoiner(" <- caused by ");
		for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
			chain.add(cause.getClass().getName() + ": " + cause.getMessage());
		}
		return chain.toString();
	}

	/** Masks whatever the case, as the search ignores it; the fragments are ASCII. */
	private static String mask(String text) {
		String masked = text;
		for (String fragment : GithubLeakWitness.FORBIDDEN_FRAGMENTS) {
			masked = masked.replaceAll("(?i)" + Pattern.quote(fragment), "<witness>");
		}
		return masked;
	}

	private static boolean containsIgnoringCase(String text, String searched) {
		return text.toLowerCase(Locale.ROOT).contains(searched.toLowerCase(Locale.ROOT));
	}

	private static MockHttpServletRequestBuilder getAsAdmin() {
		return get(PATH).cookie(new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid()));
	}

	private void select(long... ids) {
		for (long id : ids) {
			selectionRepository.save(new RepositorySelection(id));
		}
	}

	private static GithubRepository githubRepo(long id, String name, String pushedAt) {
		return new GithubRepository(id, name, "description-" + id, "https://example.invalid/" + name,
				"https://home-" + id + ".example", "Java-" + id, List.of("ignored"), 5, false, false, pushedAt);
	}
}
