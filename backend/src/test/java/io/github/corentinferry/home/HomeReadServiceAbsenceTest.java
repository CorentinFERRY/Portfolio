package io.github.corentinferry.home;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import testsupport.HomeTables;

import static io.github.corentinferry.home.FailureChains.causeChain;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * R7: without the profile, the read is refused, whatever the other tables
 * hold, and they are not even read: the profile is the marker of a content
 * saved in full (ADR 0019). The three repositories are spied; for a Spring
 * Data repository, @MockitoSpyBean builds a mock that delegates to the real
 * bean, so the rows saved through it reach the database.
 */
@SpringBootTest
@ActiveProfiles("test")
class HomeReadServiceAbsenceTest {

	private static final String EXPECTED_MESSAGE = "home profile absent";

	@Autowired
	private HomeReadService service;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoSpyBean
	private HomeBubbleRepository bubbles;

	@MockitoSpyBean
	private HomeStepRepository steps;

	@MockitoSpyBean
	private HomeHobbyRepository hobbies;

	@BeforeEach
	void emptyTablesBefore() {
		HomeTables.clear(jdbcTemplate);
	}

	@AfterEach
	void emptyTablesAfter() {
		HomeTables.clear(jdbcTemplate);
	}

	@Test
	void refusesEmptyTables() {
		HomeUnavailableException refused = assertThrows(HomeUnavailableException.class, service::read);

		assertEquals(EXPECTED_MESSAGE, refused.getMessage(), () -> causeChain(refused));
	}

	@Test
	void refusesRowsWithoutAProfileWithoutReadingThem() {
		bubbles.save(new HomeBubble(BubbleGroup.TOOL, "Git", 0));
		steps.save(StepFields.valid().build());
		hobbies.save(new HomeHobby("Chess", "Openings", 0));
		assertEquals(List.of(0, 1, 1, 1), rowCounts(), "precondition: rows without a profile");
		clearInvocations(bubbles, steps, hobbies);

		HomeUnavailableException refused = assertThrows(HomeUnavailableException.class, service::read);

		assertEquals(EXPECTED_MESSAGE, refused.getMessage(), () -> causeChain(refused));
	}

	@Test
	void readsNoOtherTableWithoutAProfile() {
		bubbles.save(new HomeBubble(BubbleGroup.TOOL, "Git", 0));
		steps.save(StepFields.valid().build());
		hobbies.save(new HomeHobby("Chess", "Openings", 0));
		assertEquals(List.of(0, 1, 1, 1), rowCounts(), "precondition: rows without a profile");
		clearInvocations(bubbles, steps, hobbies);

		assertThrows(HomeUnavailableException.class, service::read);

		verifyNoInteractions(bubbles, steps, hobbies);
	}

	private List<Integer> rowCounts() {
		return List.of(
				jdbcTemplate.queryForObject("SELECT COUNT(*) FROM home_profile", Integer.class),
				jdbcTemplate.queryForObject("SELECT COUNT(*) FROM home_bubble", Integer.class),
				jdbcTemplate.queryForObject("SELECT COUNT(*) FROM home_step", Integer.class),
				jdbcTemplate.queryForObject("SELECT COUNT(*) FROM home_hobby", Integer.class));
	}

}
