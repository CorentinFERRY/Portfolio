package io.github.corentinferry.controller;

import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.home.Availability;
import io.github.corentinferry.home.HomeProfile;
import io.github.corentinferry.home.HomeProfileRepository;
import io.github.corentinferry.home.ProfileStatus;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import testsupport.HomeTables;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R36 to R39 of slice 11d: GET /api/admin/home serves the public home content
 * with the id of each bubble, step and main hobby, or a 503 without a profile.
 *
 * <p>Every expected body is written here in full and compared strictly: no
 * field more, none less, every array in its order. The bubbles, steps and
 * main hobbies are inserted by JDBC with fixed ids, so the expected ids are
 * written too: bubbles from 101, steps from 201, main hobbies from 301, never
 * equal to a position nor to the id of another kind. Within each list the ids
 * grow while the positions do not, so neither the insertion order nor the
 * order of the ids gives the expected one: only the position does. Each label
 * differs from its label key by its capital letters. The bubble groups are
 * inserted as TOOL, LANGUAGE, OTHER_HOBBY, FRAMEWORK, QUALITY, an order that is
 * neither the order of the enum nor the display order.
 */
@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
@Import(FixedClockConfig.class)
class AdminHomeReadEndpointTest {

	private static final String PATH = "/api/admin/home";
	private static final String UNAVAILABLE = "503 | application/json | {\"error\":\"profile_unavailable\"}";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (?, ?, ?, ?, ?)";
	private static final String INSERT_STEP = "INSERT INTO home_step (id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (?, ?, ?, ?)";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private HomeProfileRepository profiles;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@DynamicPropertySource
	static void jwtSecret(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
	}

	@BeforeEach
	void emptyTablesBefore() {
		HomeTables.clear(jdbcTemplate);
	}

	@AfterEach
	void emptyTablesAfter() {
		HomeTables.clear(jdbcTemplate);
	}

	// R36, R37
	@Test
	void servesTheWholeContentWithIds() throws Exception {
		profiles.save(new HomeProfile("Someone Example", ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_LATER,
				"From September", "Nantes", "Backend developer", "First line\nSecond line", "someone@example.com",
				"https://www.linkedin.com/in/someone", "https://github.com/someone", "/cv.pdf",
				"Two weeks at school, two weeks at work"));
		bubble(101, "TOOL", "Maven", "maven", 1);
		bubble(102, "TOOL", "Git", "git", 0);
		bubble(103, "LANGUAGE", "TypeScript", "typescript", 1);
		bubble(104, "LANGUAGE", "Java", "java", 0);
		bubble(105, "OTHER_HOBBY", "Climbing", "climbing", 0);
		bubble(106, "FRAMEWORK", "Vue", "vue", 1);
		bubble(107, "FRAMEWORK", "Spring Boot", "spring boot", 0);
		bubble(108, "QUALITY", "Rigorous", "rigorous", 0);
		jdbcTemplate.update(INSERT_STEP, 201, "EXPERIENCE", "Store manager", "Annecy shop", "Team of six", 2019, 3, 2021,
				9, 2);
		jdbcTemplate.update(INSERT_STEP, 202, "EXPERIENCE", "Apprentice developer", "Lyon", "Backend team", 2024, 9,
				null, null, 0);
		jdbcTemplate.update(INSERT_STEP, 203, "EDUCATION", "Developer course", "Campus", "Eight months", 2022, 10, 2023,
				6, 1);
		jdbcTemplate.update(INSERT_HOBBY, 301, "Hiking", "Mountain trails", 1);
		jdbcTemplate.update(INSERT_HOBBY, 302, "Reading", "Mostly novels", 0);

		mockMvc.perform(asAdmin(get(PATH)))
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
						    {"group": "QUALITY", "bubbles": [{"id": 108, "label": "Rigorous"}]},
						    {"group": "OTHER_HOBBY", "bubbles": [{"id": 105, "label": "Climbing"}]},
						    {"group": "LANGUAGE", "bubbles": [{"id": 104, "label": "Java"},
						                                      {"id": 103, "label": "TypeScript"}]},
						    {"group": "FRAMEWORK", "bubbles": [{"id": 107, "label": "Spring Boot"},
						                                       {"id": 106, "label": "Vue"}]},
						    {"group": "TOOL", "bubbles": [{"id": 102, "label": "Git"}, {"id": 101, "label": "Maven"}]}
						  ],
						  "steps": [
						    {"id": 202, "type": "EXPERIENCE", "title": "Apprentice developer", "place": "Lyon",
						     "detail": "Backend team", "startYear": 2024, "startMonth": 9, "endYear": null,
						     "endMonth": null},
						    {"id": 203, "type": "EDUCATION", "title": "Developer course", "place": "Campus",
						     "detail": "Eight months", "startYear": 2022, "startMonth": 10, "endYear": 2023,
						     "endMonth": 6},
						    {"id": 201, "type": "EXPERIENCE", "title": "Store manager", "place": "Annecy shop",
						     "detail": "Team of six", "startYear": 2019, "startMonth": 3, "endYear": 2021,
						     "endMonth": 9}
						  ],
						  "mainHobbies": [
						    {"id": 302, "title": "Reading", "description": "Mostly novels"},
						    {"id": 301, "title": "Hiking", "description": "Mountain trails"}
						  ]
						}
						""", JsonCompareMode.STRICT));
	}

	// R37: LANGUAGE has no bubble and is still there, in its place, with an empty array.
	@Test
	void keepsAnEmptyGroup() throws Exception {
		profiles.save(new HomeProfile("Someone Example", ProfileStatus.EMPLOYED, Availability.UNAVAILABLE, null,
				"Nantes", "Backend developer", "Presentation", "someone@example.com", null, null, null, null));
		bubble(111, "TOOL", "Gradle", "gradle", 0);
		bubble(112, "QUALITY", "Curious", "curious", 1);
		bubble(113, "QUALITY", "Patient", "patient", 0);
		bubble(114, "FRAMEWORK", "Spring Boot", "spring boot", 0);
		bubble(115, "OTHER_HOBBY", "Chess", "chess", 0);

		mockMvc.perform(asAdmin(get(PATH)))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "application/json"))
				.andExpect(content().json("""
						{
						  "profile": {
						    "fullName": "Someone Example",
						    "status": "EMPLOYED",
						    "availability": "UNAVAILABLE",
						    "availabilityNote": null,
						    "location": "Nantes",
						    "title": "Backend developer",
						    "presentation": "Presentation",
						    "email": "someone@example.com",
						    "linkedin": null,
						    "githubUrl": null,
						    "cvLink": null,
						    "workRhythm": null
						  },
						  "bubbleGroups": [
						    {"group": "QUALITY", "bubbles": [{"id": 113, "label": "Patient"},
						                                     {"id": 112, "label": "Curious"}]},
						    {"group": "OTHER_HOBBY", "bubbles": [{"id": 115, "label": "Chess"}]},
						    {"group": "LANGUAGE", "bubbles": []},
						    {"group": "FRAMEWORK", "bubbles": [{"id": 114, "label": "Spring Boot"}]},
						    {"group": "TOOL", "bubbles": [{"id": 111, "label": "Gradle"}]}
						  ],
						  "steps": [],
						  "mainHobbies": []
						}
						""", JsonCompareMode.STRICT));
	}

	// R38: absent is a null that is present, in the profile and in a step.
	@Test
	void keepsEveryAbsentOptionalAsNull() throws Exception {
		profiles.save(new HomeProfile("Someone Example", ProfileStatus.SEEKING_JOB, Availability.AVAILABLE_LATER, null,
				"Nantes", "Backend developer", "First line\nSecond line", "someone@example.com", null, null, null, null));
		jdbcTemplate.update(INSERT_STEP, 211, "EDUCATION", "Computer science degree", null, null, 2018, null, 2020, null,
				0);
		jdbcTemplate.update(INSERT_HOBBY, 311, "Reading", "Mostly novels", 0);

		mockMvc.perform(asAdmin(get(PATH)))
				.andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "application/json"))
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
						    {"group": "QUALITY", "bubbles": []},
						    {"group": "OTHER_HOBBY", "bubbles": []},
						    {"group": "LANGUAGE", "bubbles": []},
						    {"group": "FRAMEWORK", "bubbles": []},
						    {"group": "TOOL", "bubbles": []}
						  ],
						  "steps": [
						    {"id": 211, "type": "EDUCATION", "title": "Computer science degree", "place": null,
						     "detail": null, "startYear": 2018, "startMonth": null, "endYear": 2020, "endMonth": null}
						  ],
						  "mainHobbies": [
						    {"id": 311, "title": "Reading", "description": "Mostly novels"}
						  ]
						}
						""", JsonCompareMode.STRICT));
	}

	// R39
	@Test
	void answersUnavailableOnEmptyTables() throws Exception {
		assertEquals(UNAVAILABLE, outcome());
	}

	// R39: rows of every other table, but no profile.
	@Test
	void answersUnavailableWhenOnlyTheProfileIsMissing() throws Exception {
		bubble(121, "TOOL", "Maven", "maven", 0);
		jdbcTemplate.update(INSERT_STEP, 221, "EDUCATION", "Developer course", "Campus", "Eight months", 2022, 10, 2023,
				6, 0);
		jdbcTemplate.update(INSERT_HOBBY, 321, "Reading", "Mostly novels", 0);

		assertEquals(UNAVAILABLE, outcome());
	}

	private void bubble(long id, String group, String label, String labelKey, int position) {
		jdbcTemplate.update(INSERT_BUBBLE, id, group, label, labelKey, position);
	}

	/** Status, Content-Type and body of the admin read, as one neutral text. */
	private String outcome() throws Exception {
		MockHttpServletResponse response = mockMvc.perform(asAdmin(get(PATH))).andReturn().getResponse();
		return response.getStatus() + " | " + response.getContentType() + " | " + response.getContentAsString();
	}

	private static MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
		return request.cookie(new Cookie(TestJwts.COOKIE_NAME, TestJwts.valid()));
	}

}
