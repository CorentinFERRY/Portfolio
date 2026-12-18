package io.github.corentinferry.home;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import testsupport.HomeTables;

import static io.github.corentinferry.home.FailureChains.causeChain;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;

/**
 * R8: the four reads run in one transaction, active and read-only, the one
 * of HomeReadService.read, named here in full.
 *
 * <p>For a Spring Data repository, a JDK proxy, @MockitoSpyBean builds a mock
 * of the interface whose default answer delegates to the real proxy. The
 * state is recorded in the answer, before that delegation, so outside the
 * transaction interceptor of the repository: findById, inherited from
 * SimpleJpaRepository, opens its own read-only transaction when there is
 * none, and that one is never seen here. The answer then delegates through
 * the default answer of the mock.
 */
@SpringBootTest
@ActiveProfiles("test")
class HomeReadServiceTransactionTest {

	private static final String SERVICE_TRANSACTION = "io.github.corentinferry.home.HomeReadService.read";

	@Autowired
	private HomeReadService service;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoSpyBean
	private HomeProfileRepository profiles;

	@MockitoSpyBean
	private HomeBubbleRepository bubbles;

	@MockitoSpyBean
	private HomeStepRepository steps;

	@MockitoSpyBean
	private HomeHobbyRepository hobbies;

	private final Map<String, List<Object>> seen = new TreeMap<>();

	@BeforeEach
	void emptyTablesBefore() {
		HomeTables.clear(jdbcTemplate);
	}

	@AfterEach
	void emptyTablesAfter() {
		HomeTables.clear(jdbcTemplate);
	}

	@Test
	void readsEverythingInTheReadOnlyTransactionOfTheService() {
		profiles.save(ProfileFields.valid().build());
		doAnswer(recording("profile", profiles)).when(profiles).findById(any());
		doAnswer(recording("bubbles", bubbles)).when(bubbles).findAllByOrderByGroupAscPositionAscIdAsc();
		doAnswer(recording("steps", steps)).when(steps).findAllByOrderByPositionAscIdAsc();
		doAnswer(recording("hobbies", hobbies)).when(hobbies).findAllByOrderByPositionAscIdAsc();

		try {
			service.read();
		}
		catch (RuntimeException failure) {
			fail(() -> "the read failed: " + causeChain(failure));
		}

		List<Object> inTheService = Arrays.asList(true, true, SERVICE_TRANSACTION);
		assertEquals(Map.of("bubbles", inTheService, "hobbies", inTheService, "profile", inTheService, "steps",
				inTheService), seen, "active, read-only, name, per read");
	}

	/** Records the transaction seen by the caller, then lets the real repository answer. */
	private Answer<Object> recording(String read, Object repository) {
		Answer<?> delegate = mockingDetails(repository).getMockCreationSettings().getDefaultAnswer();
		return invocation -> {
			seen.put(read, Arrays.asList(TransactionSynchronizationManager.isActualTransactionActive(),
					TransactionSynchronizationManager.isCurrentTransactionReadOnly(),
					TransactionSynchronizationManager.getCurrentTransactionName()));
			return delegate.answer(invocation);
		};
	}

}
