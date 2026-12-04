package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.github.model.GithubRepository;
import io.github.corentinferry.selection.RepositorySelection;
import io.github.corentinferry.selection.RepositorySelectionRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.mockito.stubbing.Answer;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.StringJoiner;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * R32: two PUT of the same id at once both get 204. The race is made
 * deterministic: right after the request found the id absent, another
 * transaction inserts and commits the same id, so that the request's own
 * insert always hits the primary key. Two threads started at random would
 * almost always run one after the other, both would find the row, and the
 * test would pass without the absorption it is meant to prove.
 *
 * <p>Not transactional on purpose: the competing insert must be committed,
 * and the violation must surface at the request's own commit.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class AdminSelectionRaceTest {

	private static final String PATH = "/api/admin/repositories/{id}/selection";
	private static final long ID = 42L;
	private static final long DELEGATION_WITNESS_ID = 7L;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private PlatformTransactionManager transactionManager;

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

	@Test
	void rowInsertedBetweenCheckAndWriteIsAbsorbed() {
		assertMockDelegatesToTheRealRepository();
		clearInvocations(selectionRepository);
		when(githubApiClient.listPublicRepositories()).thenReturn(List.of(githubRepo(ID)));
		Answer<?> delegate = mockingDetails(selectionRepository).getMockCreationSettings().getDefaultAnswer();
		AtomicInteger hookRuns = new AtomicInteger();
		doAnswer(invocation -> {
			Object found = delegate.answer(invocation);
			if (hookRuns.getAndIncrement() == 0) {
				insertCommittedInAnotherTransaction(ID);
			}
			return found;
		}).when(selectionRepository).existsById(ID);

		MvcResult result = performWithCauseChain();

		assertAll(
				() -> assertEquals(1, hookRuns.get(), "the competing insert must run exactly once"),
				() -> assertEquals(204, result.getResponse().getStatus(),
						() -> "status, resolved exception: " + causeChain(result.getResolvedException())),
				() -> verify(selectionRepository, times(1)).save(any(RepositorySelection.class)),
				() -> assertEquals(1, selectionRepository.count(), "exactly one row"));
	}

	/**
	 * For a Spring Data repository, a JDK proxy, @MockitoSpyBean builds a mock
	 * whose default answer delegates to the real bean, not a Mockito spy. An
	 * empty mock would pass a mere isMock() check, save nothing, and leave the
	 * test green on the hook's row alone; a row only JDBC wrote, seen through
	 * the mock, proves that the mock reaches the database.
	 */
	private void assertMockDelegatesToTheRealRepository() {
		assertTrue(mockingDetails(selectionRepository).isMock(), "the repository is not a Mockito mock");
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", DELEGATION_WITNESS_ID);
		try {
			assertTrue(selectionRepository.existsById(DELEGATION_WITNESS_ID),
					"a row written by JDBC is not seen through the mock: it does not delegate");
		} finally {
			jdbcTemplate.update("DELETE FROM repository_selection WHERE github_id = ?", DELEGATION_WITNESS_ID);
		}
	}

	/** A committed row, written outside the request's transaction and outside the mock. */
	private void insertCommittedInAnotherTransaction(long id) {
		TransactionTemplate requiresNew = new TransactionTemplate(transactionManager);
		requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		requiresNew.executeWithoutResult(status ->
				jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", id));
	}

	/** MockMvc rethrows an unresolved exception; the failure shows its whole cause chain. */
	private MvcResult performWithCauseChain() {
		try {
			return mockMvc.perform(put(PATH, String.valueOf(ID))
							.cookie(new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid()))
							.with(csrf()))
					.andReturn();
		} catch (Exception exception) {
			return fail(() -> "request failed before any assertion: " + causeChain(exception));
		}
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

	private static GithubRepository githubRepo(long id) {
		return new GithubRepository(id, "chosen", "description", "https://example.invalid/chosen",
				null, "Java", List.of(), 0, false, false, "2026-01-01T00:00:00Z");
	}
}
