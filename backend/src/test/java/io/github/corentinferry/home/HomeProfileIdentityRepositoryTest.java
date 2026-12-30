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
 * R29: the full name and the GitHub link go through JPA and back, and each
 * lands in its own column. The title and the LinkedIn link are read next to
 * them, with values of their own, so that two columns swapped are seen.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ImportAutoConfiguration(JdbcTemplateAutoConfiguration.class)
class HomeProfileIdentityRepositoryTest {

	private final HomeProfileRepository repository;
	private final TestEntityManager entityManager;
	private final JdbcTemplate jdbcTemplate;

	@Autowired
	HomeProfileIdentityRepositoryTest(HomeProfileRepository repository, TestEntityManager entityManager,
			JdbcTemplate jdbcTemplate) {
		this.repository = repository;
		this.entityManager = entityManager;
		this.jdbcTemplate = jdbcTemplate;
	}

	@Test
	void roundTripKeepsNameAndGitHubLink() {
		saveAndClear(distinctFields());

		assertEquals(List.of("Jane Example", "https://github.com/jane-example"),
				identityOf(repository.findById(1).orElseThrow()));
	}

	@Test
	void roundTripKeepsAbsentGitHubLink() {
		saveAndClear(distinctFields().with(fields -> fields.githubUrl = null));

		assertEquals(Arrays.asList("Jane Example", null), identityOf(repository.findById(1).orElseThrow()));
	}

	@Test
	void storesEachInItsColumn() {
		saveAndClear(distinctFields());

		assertEquals(List.of(List.of("Jane Example", "Software engineer", "https://linkedin.com/in/jane",
				"https://github.com/jane-example")),
				jdbcTemplate.query("SELECT full_name, title, linkedin_url, github_url FROM home_profile",
						(row, number) -> Arrays.asList(row.getObject(1), row.getObject(2), row.getObject(3),
								row.getObject(4))));
	}

	private static ProfileFields distinctFields() {
		return ProfileFields.valid().with(fields -> {
			fields.fullName = "Jane Example";
			fields.title = "Software engineer";
			fields.linkedin = "https://linkedin.com/in/jane";
			fields.githubUrl = "https://github.com/jane-example";
		});
	}

	private void saveAndClear(ProfileFields fields) {
		repository.save(fields.build());
		entityManager.flush();
		entityManager.clear();
	}

	private static List<String> identityOf(HomeProfile profile) {
		return Arrays.asList(profile.fullName(), profile.githubUrl());
	}

}
