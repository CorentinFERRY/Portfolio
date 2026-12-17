package io.github.corentinferry.home;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R20 and R21: the profile is read back as written, and each field lands in
 * its own column, enums by name. The context is flushed and cleared before
 * every read, so that the row comes from the database, never from the
 * persistence context. Every value differs from the others, so that two
 * fields swapped are seen.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ImportAutoConfiguration(JdbcTemplateAutoConfiguration.class)
class HomeProfileRepositoryTest {

	private final HomeProfileRepository repository;
	private final TestEntityManager entityManager;
	private final JdbcTemplate jdbcTemplate;

	@Autowired
	HomeProfileRepositoryTest(HomeProfileRepository repository, TestEntityManager entityManager,
			JdbcTemplate jdbcTemplate) {
		this.repository = repository;
		this.entityManager = entityManager;
		this.jdbcTemplate = jdbcTemplate;
	}

	@Test
	void roundTripKeepsEveryField() {
		saveAndClear(distinctFields());

		assertEquals(Arrays.asList(1, ProfileStatus.IN_TRAINING, Availability.UNAVAILABLE, "Back in June", "Lyon",
				"Software engineer", "Hello\nthere", "contact@example.net", "https://linkedin.com/in/contact",
				"https://example.net/cv.pdf", "Three days at work"), snapshot(repository.findById(1).orElseThrow()));
	}

	@Test
	void roundTripKeepsAbsentOptionals() {
		saveAndClear(distinctFields().with(fields -> {
			fields.availabilityNote = null;
			fields.linkedin = null;
			fields.cvLink = null;
			fields.workRhythm = null;
		}));

		assertEquals(Arrays.asList(1, ProfileStatus.IN_TRAINING, Availability.UNAVAILABLE, null, "Lyon",
				"Software engineer", "Hello\nthere", "contact@example.net", null, null, null),
				snapshot(repository.findById(1).orElseThrow()));
	}

	@Test
	void storesEachFieldInItsColumn() {
		saveAndClear(distinctFields());

		assertEquals(List.of(List.of(1, "IN_TRAINING", "UNAVAILABLE", "Back in June", "Lyon", "Software engineer",
				"Hello\nthere", "contact@example.net", "https://linkedin.com/in/contact", "https://example.net/cv.pdf",
				"Three days at work")),
				jdbcTemplate.query("SELECT id, status, availability, availability_note, location, title, presentation,"
						+ " email, linkedin_url, cv_link, work_rhythm FROM home_profile",
						(row, number) -> List.of(row.getObject(1), row.getObject(2), row.getObject(3),
								row.getObject(4), row.getObject(5), row.getObject(6), row.getObject(7),
								row.getObject(8), row.getObject(9), row.getObject(10), row.getObject(11))));
	}

	// IN_TRAINING and UNAVAILABLE are not first in their enums: stored by rank,
	// they would read 4 and 2.
	@Test
	void storesEnumsByName() {
		saveAndClear(distinctFields());

		assertEquals(List.of(List.of("IN_TRAINING", "UNAVAILABLE")),
				jdbcTemplate.query("SELECT status, availability FROM home_profile",
						(row, number) -> List.of(row.getObject(1), row.getObject(2))));
	}

	private static ProfileFields distinctFields() {
		return ProfileFields.valid().with(fields -> {
			fields.status = ProfileStatus.IN_TRAINING;
			fields.availability = Availability.UNAVAILABLE;
			fields.availabilityNote = "Back in June";
			fields.location = "Lyon";
			fields.title = "Software engineer";
			fields.presentation = "Hello\nthere";
			fields.email = "contact@example.net";
			fields.linkedin = "https://linkedin.com/in/contact";
			fields.cvLink = "https://example.net/cv.pdf";
			fields.workRhythm = "Three days at work";
		});
	}

	private void saveAndClear(ProfileFields fields) {
		repository.save(fields.build());
		entityManager.flush();
		entityManager.clear();
	}

	private static List<Object> snapshot(HomeProfile profile) {
		return Arrays.asList(profile.id(), profile.status(), profile.availability(), profile.availabilityNote(),
				profile.location(), profile.title(), profile.presentation(), profile.email(), profile.linkedin(),
				profile.cvLink(), profile.workRhythm());
	}

}
