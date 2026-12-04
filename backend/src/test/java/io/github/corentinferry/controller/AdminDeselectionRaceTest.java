package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.github.client.GithubApiClient;
import io.github.corentinferry.selection.RepositorySelectionRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.StringJoiner;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

/**
 * R46: two DELETE of the same id at once both get 204. The race is made
 * deterministic: another transaction deletes and commits the row at the
 * worst moment for the request, so that the request's own deletion finds
 * nothing left to delete.
 *
 * <p>Both ways a removal could be written are hooked. With a read then a
 * delete, the hook runs right after the read, and the delete of the loaded
 * entity fails at flush on 0 rows. With a single delete statement, the hook
 * runs just before it, and the statement deletes 0 rows. The hook must run
 * exactly once, whichever way the code takes.
 *
 * <p>Not transactional on purpose: the competing deletion must be committed
 * before the request's own one runs.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class AdminDeselectionRaceTest {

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
	void oneSelectedRow() {
		jdbcTemplate.update("DELETE FROM repository_selection");
		jdbcTemplate.update("INSERT INTO repository_selection (github_id) VALUES (?)", ID);
	}

	@Test
	void rowDeletedConcurrentlyIsStillNoContent() {
		assertMockDelegatesToTheRealRepository();
		clearInvocations(selectionRepository);
		Answer<?> delegate = mockingDetails(selectionRepository).getMockCreationSettings().getDefaultAnswer();
		AtomicInteger hookRuns = new AtomicInteger();
		doAnswer(invocation -> {
			Object found = delegate.answer(invocation);
			if (hookRuns.getAndIncrement() == 0) {
				deleteCommittedInAnotherTransaction(ID);
			}
			return found;
		}).when(selectionRepository).findById(ID);
		doAnswer(invocation -> {
			if (hookRuns.getAndIncrement() == 0) {
				deleteCommittedInAnotherTransaction(ID);
			}
			return delegate.answer(invocation);
		}).when(selectionRepository).deleteSelection(ID);

		MvcResult result = performWithCauseChain();

		assertAll(
				() -> assertEquals(1, hookRuns.get(), "the competing deletion must run exactly once"),
				() -> assertEquals(204, result.getResponse().getStatus(),
						() -> "status, resolved exception: " + causeChain(result.getResolvedException())),
				() -> assertEquals(0, rowsFor(ID), "the row must be gone"));
	}

	/**
	 * For a Spring Data repository, a JDK proxy, @MockitoSpyBean builds a mock
	 * whose default answer delegates to the real bean, not a Mockito spy. A
	 * row only JDBC wrote, seen through the mock, proves that the mock reaches
	 * the database.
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

	/** A committed deletion, outside the request's transaction and outside the mock. */
	private void deleteCommittedInAnotherTransaction(long id) {
		TransactionTemplate requiresNew = new TransactionTemplate(transactionManager);
		requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		requiresNew.executeWithoutResult(status ->
				jdbcTemplate.update("DELETE FROM repository_selection WHERE github_id = ?", id));
	}

	private int rowsFor(long id) {
		return jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM repository_selection WHERE github_id = ?", Integer.class, id);
	}

	/** MockMvc rethrows an unresolved exception; the failure shows its whole cause chain. */
	private MvcResult performWithCauseChain() {
		try {
			return mockMvc.perform(delete(PATH, String.valueOf(ID))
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
}
