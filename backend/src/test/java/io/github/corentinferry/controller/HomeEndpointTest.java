package io.github.corentinferry.controller;

import java.util.stream.Stream;

import io.github.corentinferry.home.Availability;
import io.github.corentinferry.home.BubbleGroup;
import io.github.corentinferry.home.HomeBubble;
import io.github.corentinferry.home.HomeBubbleRepository;
import io.github.corentinferry.home.HomeHobby;
import io.github.corentinferry.home.HomeHobbyRepository;
import io.github.corentinferry.home.HomeProfile;
import io.github.corentinferry.home.HomeProfileRepository;
import io.github.corentinferry.home.HomeStep;
import io.github.corentinferry.home.HomeStepRepository;
import io.github.corentinferry.home.ProfileStatus;
import io.github.corentinferry.home.StepType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import testsupport.HomeTables;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R9 to R13 (slice 11c): GET /api/home serves the public home content, or a
 * 503 without a profile. Every expected body is written here in full and
 * compared strictly: no field more, none less, every array in its order. The
 * bubble groups are saved as TOOL, LANGUAGE, OTHER_HOBBY, FRAMEWORK, QUALITY
 * and the positions of each list run against the ids, so neither the
 * insertion order nor the order of the ids gives the expected one.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class HomeEndpointTest {

	private static final String UNAVAILABLE_BODY = """
			{"error": "profile_unavailable"}
			""";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HomeProfileRepository profiles;

	@Autowired
	private HomeBubbleRepository bubbles;

	@Autowired
	private HomeStepRepository steps;

	@Autowired
	private HomeHobbyRepository hobbies;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void emptyTablesBefore() {
		HomeTables.clear(jdbcTemplate);
	}

	@AfterEach
	void emptyTablesAfter() {
		HomeTables.clear(jdbcTemplate);
	}

	// R9
	@Test
	void servesTheWholeContent() throws Exception {
		profiles.save(fullProfile(ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_LATER));
		bubbles.save(new HomeBubble(BubbleGroup.TOOL, "Maven", 1));
		bubbles.save(new HomeBubble(BubbleGroup.TOOL, "Git", 0));
		bubbles.save(new HomeBubble(BubbleGroup.LANGUAGE, "TypeScript", 1));
		bubbles.save(new HomeBubble(BubbleGroup.LANGUAGE, "Java", 0));
		bubbles.save(new HomeBubble(BubbleGroup.OTHER_HOBBY, "Climbing", 0));
		bubbles.save(new HomeBubble(BubbleGroup.FRAMEWORK, "Vue", 1));
		bubbles.save(new HomeBubble(BubbleGroup.FRAMEWORK, "Spring Boot", 0));
		bubbles.save(new HomeBubble(BubbleGroup.QUALITY, "Rigorous", 0));
		steps.save(new HomeStep(StepType.EXPERIENCE, "Store manager", "Annecy shop", "Team of six", 2019, 3, 2021, 9,
				1));
		steps.save(new HomeStep(StepType.EDUCATION, "Developer course", "Campus", "Eight months", 2022, 10, 2023, 6,
				0));
		hobbies.save(new HomeHobby("Hiking", "Mountain trails", 1));
		hobbies.save(new HomeHobby("Reading", "Mostly novels", 0));

		mockMvc.perform(get("/api/home"))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "application/json"))
				.andExpect(content().json("""
						{
						  "profile": {
						    "fullName": "Someone Example",
						    "status": "SEEKING_JOB",
						    "availability": "AVAILABLE_LATER",
						    "availabilityNote": "From September",
						    "location": "Nantes",
						    "title": "Backend developer",
						    "presentation": "First line\\nSecond line",
						    "email": "someone@example.com",
						    "linkedin": "https://www.linkedin.com/in/someone",
						    "githubUrl": "https://github.com/someone",
						    "cvLink": "/cv.pdf",
						    "workRhythm": "Two weeks at school, two weeks at work"
						  },
						  "bubbleGroups": [
						    {"group": "QUALITY", "labels": ["Rigorous"]},
						    {"group": "OTHER_HOBBY", "labels": ["Climbing"]},
						    {"group": "LANGUAGE", "labels": ["Java", "TypeScript"]},
						    {"group": "FRAMEWORK", "labels": ["Spring Boot", "Vue"]},
						    {"group": "TOOL", "labels": ["Git", "Maven"]}
						  ],
						  "steps": [
						    {"type": "EDUCATION", "title": "Developer course", "place": "Campus",
						     "detail": "Eight months", "startYear": 2022, "startMonth": 10, "endYear": 2023,
						     "endMonth": 6},
						    {"type": "EXPERIENCE", "title": "Store manager", "place": "Annecy shop",
						     "detail": "Team of six", "startYear": 2019, "startMonth": 3, "endYear": 2021,
						     "endMonth": 9}
						  ],
						  "mainHobbies": [
						    {"title": "Reading", "description": "Mostly novels"},
						    {"title": "Hiking", "description": "Mountain trails"}
						  ]
						}
						""", JsonCompareMode.STRICT));
	}

	// R10
	@Test
	void keepsEveryAbsentOptionalAsNull() throws Exception {
		profiles.save(new HomeProfile("Someone Example", ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_LATER, null,
				"Nantes", "Backend developer", "First line\nSecond line", "someone@example.com", null, null, null, null));
		steps.save(new HomeStep(StepType.EDUCATION, "Computer science degree", null, null, 2018, null, 2020, null, 0));

		mockMvc.perform(get("/api/home"))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{
						  "profile": {
						    "fullName": "Someone Example",
						    "status": "SEEKING_JOB",
						    "availability": "AVAILABLE_LATER",
						    "availabilityNote": null,
						    "location": "Nantes",
						    "title": "Backend developer",
						    "presentation": "First line\\nSecond line",
						    "email": "someone@example.com",
						    "linkedin": null,
						    "githubUrl": null,
						    "cvLink": null,
						    "workRhythm": null
						  },
						  "bubbleGroups": [
						    {"group": "QUALITY", "labels": []},
						    {"group": "OTHER_HOBBY", "labels": []},
						    {"group": "LANGUAGE", "labels": []},
						    {"group": "FRAMEWORK", "labels": []},
						    {"group": "TOOL", "labels": []}
						  ],
						  "steps": [
						    {"type": "EDUCATION", "title": "Computer science degree", "place": null, "detail": null,
						     "startYear": 2018, "startMonth": null, "endYear": 2020, "endMonth": null}
						  ],
						  "mainHobbies": []
						}
						""", JsonCompareMode.STRICT));
	}

	// R10
	@Test
	void givesAnOngoingStepWithoutAnEnd() throws Exception {
		profiles.save(fullProfile(ProfileStatus.IN_APPRENTICESHIP, Availability.UNAVAILABLE));
		steps.save(new HomeStep(StepType.EXPERIENCE, "Apprentice developer", "Lyon", "Backend team", 2024, 9, null,
				null, 0));

		mockMvc.perform(get("/api/home"))
				.andExpect(status().isOk())
				.andExpect(content().json("""
						{
						  "profile": {
						    "fullName": "Someone Example",
						    "status": "IN_APPRENTICESHIP",
						    "availability": "UNAVAILABLE",
						    "availabilityNote": "From September",
						    "location": "Nantes",
						    "title": "Backend developer",
						    "presentation": "First line\\nSecond line",
						    "email": "someone@example.com",
						    "linkedin": "https://www.linkedin.com/in/someone",
						    "githubUrl": "https://github.com/someone",
						    "cvLink": "/cv.pdf",
						    "workRhythm": "Two weeks at school, two weeks at work"
						  },
						  "bubbleGroups": [
						    {"group": "QUALITY", "labels": []},
						    {"group": "OTHER_HOBBY", "labels": []},
						    {"group": "LANGUAGE", "labels": []},
						    {"group": "FRAMEWORK", "labels": []},
						    {"group": "TOOL", "labels": []}
						  ],
						  "steps": [
						    {"type": "EXPERIENCE", "title": "Apprentice developer", "place": "Lyon",
						     "detail": "Backend team", "startYear": 2024, "startMonth": 9, "endYear": null,
						     "endMonth": null}
						  ],
						  "mainHobbies": []
						}
						""", JsonCompareMode.STRICT));
	}

	// R11: the expected name is written in full, never read from the constant.
	@ParameterizedTest
	@MethodSource("codes")
	void writesEveryCodeByName(Enum<?> code, String path, String expectedName) throws Exception {
		saveContentHolding(code);

		mockMvc.perform(get("/api/home"))
				.andExpect(status().isOk())
				.andExpect(jsonPath(path).value(expectedName));
	}

	// R12
	@Test
	void keepsTheTextAsItIs() throws Exception {
		profiles.save(new HomeProfile("Someone Example", ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_LATER,
				"From September", "Nantes", "Backend developer", "Opening <b>&\"' tags\nSecond line",
				"someone@example.com", "https://www.linkedin.com/in/someone", "https://github.com/someone", "/cv.pdf",
				"Two weeks at school, two weeks at work"));

		mockMvc.perform(get("/api/home"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.profile.presentation").value("Opening <b>&\"' tags\nSecond line"));
	}

	// R13
	@Test
	void answersUnavailableOnEmptyTables() throws Exception {
		mockMvc.perform(get("/api/home"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(header().string("Content-Type", "application/json"))
				.andExpect(content().json(UNAVAILABLE_BODY, JsonCompareMode.STRICT))
				.andExpect(header().doesNotExist("Retry-After"));
	}

	// R13
	@Test
	void answersUnavailableWhenOnlyTheProfileIsMissing() throws Exception {
		bubbles.save(new HomeBubble(BubbleGroup.LANGUAGE, "Java", 0));
		steps.save(new HomeStep(StepType.EDUCATION, "Developer course", "Campus", "Eight months", 2022, 10, 2023, 6,
				0));
		hobbies.save(new HomeHobby("Reading", "Mostly novels", 0));

		mockMvc.perform(get("/api/home"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(header().string("Content-Type", "application/json"))
				.andExpect(content().json(UNAVAILABLE_BODY, JsonCompareMode.STRICT))
				.andExpect(header().doesNotExist("Retry-After"));
	}

	private static Stream<Arguments> codes() {
		return Stream.of(
				Arguments.of(ProfileStatus.SEEKING_APPRENTICESHIP, "$.profile.status", "SEEKING_APPRENTICESHIP"),
				Arguments.of(ProfileStatus.SEEKING_JOB, "$.profile.status", "SEEKING_JOB"),
				Arguments.of(ProfileStatus.IN_APPRENTICESHIP, "$.profile.status", "IN_APPRENTICESHIP"),
				Arguments.of(ProfileStatus.EMPLOYED, "$.profile.status", "EMPLOYED"),
				Arguments.of(ProfileStatus.IN_TRAINING, "$.profile.status", "IN_TRAINING"),
				Arguments.of(Availability.AVAILABLE_NOW, "$.profile.availability", "AVAILABLE_NOW"),
				Arguments.of(Availability.AVAILABLE_LATER, "$.profile.availability", "AVAILABLE_LATER"),
				Arguments.of(Availability.UNAVAILABLE, "$.profile.availability", "UNAVAILABLE"),
				Arguments.of(BubbleGroup.QUALITY, "$.bubbleGroups[0].group", "QUALITY"),
				Arguments.of(BubbleGroup.OTHER_HOBBY, "$.bubbleGroups[1].group", "OTHER_HOBBY"),
				Arguments.of(BubbleGroup.LANGUAGE, "$.bubbleGroups[2].group", "LANGUAGE"),
				Arguments.of(BubbleGroup.FRAMEWORK, "$.bubbleGroups[3].group", "FRAMEWORK"),
				Arguments.of(BubbleGroup.TOOL, "$.bubbleGroups[4].group", "TOOL"),
				Arguments.of(StepType.EDUCATION, "$.steps[0].type", "EDUCATION"),
				Arguments.of(StepType.EXPERIENCE, "$.steps[0].type", "EXPERIENCE"));
	}

	/** A content whose only use of the code is the place the case reads. */
	private void saveContentHolding(Enum<?> code) {
		if (code instanceof ProfileStatus status) {
			profiles.save(fullProfile(status, Availability.AVAILABLE_NOW));
		}
		else if (code instanceof Availability availability) {
			profiles.save(fullProfile(ProfileStatus.SEEKING_JOB, availability));
		}
		else if (code instanceof BubbleGroup group) {
			profiles.save(fullProfile(ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_NOW));
			bubbles.save(new HomeBubble(group, "Label", 0));
		}
		else if (code instanceof StepType type) {
			profiles.save(fullProfile(ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_NOW));
			steps.save(new HomeStep(type, "Step", "Place", "Detail", 2020, 1, 2021, 1, 0));
		}
		else {
			throw new IllegalArgumentException("no content for " + code.getClass().getSimpleName());
		}
	}

	private static HomeProfile fullProfile(ProfileStatus status, Availability availability) {
		return new HomeProfile("Someone Example", status, availability, "From September", "Nantes", "Backend developer",
				"First line\nSecond line", "someone@example.com", "https://www.linkedin.com/in/someone",
				"https://github.com/someone", "/cv.pdf", "Two weeks at school, two weeks at work");
	}

}
