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
 * R40 of slice 11d: the four reads of the admin read run in one transaction,
 * active and read-only, the one of HomeReadService.readForAdmin, named here in
 * full. It does not prove one view: each read sees what is committed then.
 *
 * <p>The state is recorded in the answer of each spied repository, before it
 * delegates to the real one, so outside the transaction that the repository
 * would open by itself; HomeReadServiceTransactionTest explains the spies.
 */
@SpringBootTest
@ActiveProfiles("test")
class HomeReadServiceAdminTransactionTest {

	private static final String SERVICE_TRANSACTION = "io.github.corentinferry.home.HomeReadService.readForAdmin";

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
	void readsEverythingInTheReadOnlyTransaction() {
		profiles.save(ProfileFields.valid().build());
		doAnswer(recording("profile", profiles)).when(profiles).findById(any());
		doAnswer(recording("bubbles", bubbles)).when(bubbles).findAllByOrderByGroupAscPositionAscIdAsc();
		doAnswer(recording("steps", steps)).when(steps).findAllByOrderByPositionAscIdAsc();
		doAnswer(recording("hobbies", hobbies)).when(hobbies).findAllByOrderByPositionAscIdAsc();

		try {
			service.readForAdmin();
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
