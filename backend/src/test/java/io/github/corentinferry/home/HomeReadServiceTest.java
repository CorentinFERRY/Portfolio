package io.github.corentinferry.home;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import io.github.corentinferry.home.HomeResponse.BubbleGroupLabels;
import io.github.corentinferry.home.HomeResponse.Hobby;
import io.github.corentinferry.home.HomeResponse.Profile;
import io.github.corentinferry.home.HomeResponse.Step;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import testsupport.HomeTables;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R1 to R6: the read service turns the four tables into the public response.
 * Every expected value is written here in full, never read back from the
 * fixtures. In the order tests, the insertion order differs from the expected
 * one: the bubble groups are saved as TOOL, LANGUAGE, OTHER_HOBBY, FRAMEWORK,
 * QUALITY, which is neither the display order, nor the order of the enum, nor
 * the alphabetical one, and within each list the positions run against the
 * ids.
 */
@SpringBootTest
@ActiveProfiles("test")
class HomeReadServiceTest {

	private final HomeReadService service;
	private final HomeProfileRepository profiles;
	private final HomeBubbleRepository bubbles;
	private final HomeStepRepository steps;
	private final HomeHobbyRepository hobbies;
	private final JdbcTemplate jdbcTemplate;

	@Autowired
	HomeReadServiceTest(HomeReadService service, HomeProfileRepository profiles, HomeBubbleRepository bubbles,
			HomeStepRepository steps, HomeHobbyRepository hobbies, JdbcTemplate jdbcTemplate) {
		this.service = service;
		this.profiles = profiles;
		this.bubbles = bubbles;
		this.steps = steps;
		this.hobbies = hobbies;
		this.jdbcTemplate = jdbcTemplate;
	}

	@BeforeEach
	void emptyTablesBefore() {
		HomeTables.clear(jdbcTemplate);
	}

	@AfterEach
	void emptyTablesAfter() {
		HomeTables.clear(jdbcTemplate);
	}

	// R1
	@Test
	void givesEveryProfileFieldItsOwnPlace() {
		profiles.save(ProfileFields.valid().build());

		assertEquals(new Profile("Someone Example", ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_LATER,
						"From September", "Nantes", "Backend developer", "First line\nSecond line", "someone@example.com",
						"https://www.linkedin.com/in/someone", "https://github.com/someone", "/cv.pdf",
						"Two weeks at school, two weeks at work"),
				service.read().profile());
	}

	// R2
	@Test
	void keepsAbsentProfileOptionalsAsNull() {
		profiles.save(ProfileFields.valid().with(fields -> {
			fields.availabilityNote = null;
			fields.linkedin = null;
			fields.githubUrl = null;
			fields.cvLink = null;
			fields.workRhythm = null;
		}).build());

		assertEquals(new Profile("Someone Example", ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_LATER, null,
						"Nantes", "Backend developer", "First line\nSecond line", "someone@example.com", null, null, null,
						null),
				service.read().profile());
	}

	// R2
	@Test
	void keepsAbsentStepOptionalsAsNull() {
		profiles.save(ProfileFields.valid().build());
		steps.save(StepFields.valid().with(fields -> {
			fields.place = null;
			fields.detail = null;
			fields.position = 0;
		}).withDates(2018, null, null, null).build());

		assertEquals(List.of(new Step(StepType.EDUCATION, "Computer science degree", null, null, 2018, null, null,
						null)),
				service.read().steps());
	}

	// R3
	@Test
	void givesTheStepsInDisplayOrderWithEveryField() {
		profiles.save(ProfileFields.valid().build());
		steps.save(new HomeStep(StepType.EXPERIENCE, "Store manager", "Annecy shop", "Team of six", 2019, 3, 2021, 9,
				2));
		steps.save(new HomeStep(StepType.EDUCATION, "Developer course", "Campus", "Eight months", 2022, 10, 2023, 6,
				0));
		steps.save(new HomeStep(StepType.EXPERIENCE, "Assistant", "Lyon shop", "Stock", 2017, 1, 2018, 12, 1));

		assertEquals(List.of(
						new Step(StepType.EDUCATION, "Developer course", "Campus", "Eight months", 2022, 10, 2023, 6),
						new Step(StepType.EXPERIENCE, "Assistant", "Lyon shop", "Stock", 2017, 1, 2018, 12),
						new Step(StepType.EXPERIENCE, "Store manager", "Annecy shop", "Team of six", 2019, 3, 2021,
								9)),
				service.read().steps());
	}

	// R3
	@Test
	void givesAnOngoingStepWithoutAnEnd() {
		profiles.save(ProfileFields.valid().build());
		steps.save(new HomeStep(StepType.EDUCATION, "Apprenticeship", "Company", "Back end", 2025, 10, null, null, 0));

		assertEquals(List.of(new Step(StepType.EDUCATION, "Apprenticeship", "Company", "Back end", 2025, 10, null,
						null)),
				service.read().steps());
	}

	// R4
	@Test
	void givesTheMainHobbiesInDisplayOrder() {
		profiles.save(ProfileFields.valid().build());
		hobbies.save(new HomeHobby("Hiking", "Mountains\nLakes", 1));
		hobbies.save(new HomeHobby("Chess", "Openings", 0));

		assertEquals(List.of(new Hobby("Chess", "Openings"), new Hobby("Hiking", "Mountains\nLakes")),
				service.read().mainHobbies());
	}

	// R5
	@Test
	void givesTheBubbleGroupsInDisplayOrder() {
		profiles.save(ProfileFields.valid().build());
		saveBubble(BubbleGroup.TOOL, "Maven", 1);
		saveBubble(BubbleGroup.TOOL, "Git", 0);
		saveBubble(BubbleGroup.LANGUAGE, "SQL", 1);
		saveBubble(BubbleGroup.LANGUAGE, "Java", 0);
		saveBubble(BubbleGroup.OTHER_HOBBY, "Video games", 1);
		saveBubble(BubbleGroup.OTHER_HOBBY, "Hiking", 0);
		saveBubble(BubbleGroup.FRAMEWORK, "Vue.js", 1);
		saveBubble(BubbleGroup.FRAMEWORK, "Spring Boot", 0);
		saveBubble(BubbleGroup.QUALITY, "Rigorous", 1);
		saveBubble(BubbleGroup.QUALITY, "Autonomous", 0);

		assertEquals(List.of(
						new BubbleGroupLabels(BubbleGroup.QUALITY, List.of("Autonomous", "Rigorous")),
						new BubbleGroupLabels(BubbleGroup.OTHER_HOBBY, List.of("Hiking", "Video games")),
						new BubbleGroupLabels(BubbleGroup.LANGUAGE, List.of("Java", "SQL")),
						new BubbleGroupLabels(BubbleGroup.FRAMEWORK, List.of("Spring Boot", "Vue.js")),
						new BubbleGroupLabels(BubbleGroup.TOOL, List.of("Git", "Maven"))),
				service.read().bubbleGroups());
	}

	// R5
	@Test
	void keepsAnEmptyGroupWithNoLabel() {
		profiles.save(ProfileFields.valid().build());
		saveBubble(BubbleGroup.LANGUAGE, "Java", 0);

		assertEquals(List.of(
						new BubbleGroupLabels(BubbleGroup.QUALITY, List.of()),
						new BubbleGroupLabels(BubbleGroup.OTHER_HOBBY, List.of()),
						new BubbleGroupLabels(BubbleGroup.LANGUAGE, List.of("Java")),
						new BubbleGroupLabels(BubbleGroup.FRAMEWORK, List.of()),
						new BubbleGroupLabels(BubbleGroup.TOOL, List.of())),
				service.read().bubbleGroups());
	}

	/**
	 * R6: a group added to the enum later must not vanish in silence. The
	 * expected set is the enum itself on purpose: the requirement is about
	 * every constant, whatever they are. The test above fixes the order.
	 */
	@Test
	void showsEveryBubbleGroupExactlyOnce() {
		profiles.save(ProfileFields.valid().build());

		List<BubbleGroup> shown = service.read().bubbleGroups().stream().map(BubbleGroupLabels::group).toList();

		assertEquals(List.of(EnumSet.allOf(BubbleGroup.class), BubbleGroup.values().length),
				List.of(Set.copyOf(shown), shown.size()),
				() -> "groups shown: " + shown);
	}

	private void saveBubble(BubbleGroup group, String label, int position) {
		bubbles.save(new HomeBubble(group, label, position));
	}

}
