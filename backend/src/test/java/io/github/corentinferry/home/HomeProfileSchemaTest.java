package io.github.corentinferry.home;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * R19, R22 to R26: ddl-auto=validate checks neither constraints nor lengths,
 * so each one is proven here by JDBC, outside JPA. A refusal is attributed by
 * its SQLState: 23513 for a CHECK, 23502 for NOT NULL, 23505 for the primary
 * key; every row differs from the valid row, itself accepted by its own test,
 * by one column only. The column list is a constant of the test and every
 * value is a bound parameter.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ImportAutoConfiguration(JdbcTemplateAutoConfiguration.class)
class HomeProfileSchemaTest {

	private static final String CHECK_VIOLATION = "23513";
	private static final String NOT_NULL_VIOLATION = "23502";
	private static final String UNIQUE_VIOLATION = "23505";

	private static final Set<String> COLUMNS = Set.of(
			"id", "full_name", "status", "availability", "availability_note", "location", "title",
			"presentation", "email", "linkedin_url", "github_url", "cv_link", "work_rhythm");

	private final JdbcTemplate jdbcTemplate;

	@Autowired
	HomeProfileSchemaTest(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@Test
	void acceptsValidRow() {
		assertAccepted(() -> insert(validRow()));
	}

	@ParameterizedTest(name = "id {0}")
	@ValueSource(ints = { 0, 2 })
	void rejectsIdOtherThanOne(int id) {
		assertEquals(CHECK_VIOLATION, sqlStateOf(() -> insert(validRowWith("id", id))));
	}

	@Test
	void rejectsSecondRowWithIdOne() {
		insert(validRow());

		assertEquals(UNIQUE_VIOLATION, sqlStateOf(() -> insert(validRow())));
	}

	@ParameterizedTest(name = "{0}")
	@EnumSource(ProfileStatus.class)
	void acceptsEveryStatusCode(ProfileStatus status) {
		assertAccepted(() -> insert(validRowWith("status", status.name())));
	}

	@ParameterizedTest(name = "[{0}]")
	@ValueSource(strings = { "UNKNOWN", "seeking_job", "" })
	void rejectsUnknownStatusCode(String code) {
		assertEquals(CHECK_VIOLATION, sqlStateOf(() -> insert(validRowWith("status", code))));
	}

	@ParameterizedTest(name = "{0}")
	@EnumSource(Availability.class)
	void acceptsEveryAvailabilityCode(Availability availability) {
		assertAccepted(() -> insert(validRowWith("availability", availability.name())));
	}

	@ParameterizedTest(name = "[{0}]")
	@ValueSource(strings = { "UNKNOWN", "available_now", "" })
	void rejectsUnknownAvailabilityCode(String code) {
		assertEquals(CHECK_VIOLATION, sqlStateOf(() -> insert(validRowWith("availability", code))));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "id", "status", "availability", "location", "title", "presentation", "email" })
	void rejectsNullRequiredColumn(String column) {
		assertEquals(NOT_NULL_VIOLATION, sqlStateOf(() -> insert(validRowWith(column, null))));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "availability_note", "linkedin_url", "cv_link", "work_rhythm" })
	void acceptsNullOptionalColumn(String column) {
		assertAccepted(() -> insert(validRowWith(column, null)));
	}

	// Twice the limit in code points that the Java rules check: H2 counts
	// UTF-16 units, and a code point takes at most two of them.
	@ParameterizedTest(name = "{0}")
	@CsvSource({
			"STATUS, 32",
			"AVAILABILITY, 32",
			"AVAILABILITY_NOTE, 160",
			"LOCATION, 160",
			"TITLE, 240",
			"PRESENTATION, 4000",
			"EMAIL, 508",
			"LINKEDIN_URL, 510",
			"CV_LINK, 510",
			"WORK_RHYTHM, 400" })
	void columnLengthsAreTwiceTheJavaLimits(String column, long length) {
		assertEquals(List.of(length), jdbcTemplate.queryForList(
				"SELECT CHARACTER_MAXIMUM_LENGTH FROM INFORMATION_SCHEMA.COLUMNS"
						+ " WHERE TABLE_NAME = 'HOME_PROFILE' AND COLUMN_NAME = ?",
				Long.class, column));
	}

	// U+1F600 is outside the BMP: n of them make 2n UTF-16 units, the most a
	// value of n code points can take.
	@ParameterizedTest(name = "{0}, {1} emojis")
	@CsvSource({
			"availability_note, 80",
			"location, 80",
			"title, 120",
			"presentation, 2000",
			"email, 254",
			"linkedin_url, 255",
			"cv_link, 255",
			"work_rhythm, 200" })
	void acceptsLimitInAstralCodePoints(String column, int codePoints) {
		assertAccepted(() -> insert(validRowWith(column, "😀".repeat(codePoints))));
	}

	private static Map<String, Object> validRow() {
		Map<String, Object> row = new LinkedHashMap<>();
		row.put("id", 1);
		row.put("full_name", "Someone Example");
		row.put("status", "SEEKING_JOB");
		row.put("availability", "AVAILABLE_LATER");
		row.put("availability_note", "From September");
		row.put("location", "Nantes");
		row.put("title", "Backend developer");
		row.put("presentation", "First line\nSecond line");
		row.put("email", "someone@example.com");
		row.put("linkedin_url", "https://www.linkedin.com/in/someone");
		row.put("github_url", "https://github.com/someone");
		row.put("cv_link", "/cv.pdf");
		row.put("work_rhythm", "Two weeks at school, two weeks at work");
		return row;
	}

	private static Map<String, Object> validRowWith(String column, Object value) {
		Map<String, Object> row = validRow();
		if (!row.containsKey(column)) {
			fail("unknown column " + column);
		}
		row.put(column, value);
		return row;
	}

	/**
	 * A named parameter without a value is refused, but a value without a
	 * parameter would be ignored: hence the check of the column names.
	 */
	private void insert(Map<String, Object> row) {
		if (!COLUMNS.containsAll(row.keySet())) {
			throw new IllegalArgumentException("unknown column in " + row.keySet());
		}
		new NamedParameterJdbcTemplate(jdbcTemplate).update(
				"INSERT INTO home_profile (id, full_name, status, availability, availability_note, location,"
						+ " title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm)"
						+ " VALUES (:id, :full_name, :status, :availability, :availability_note, :location,"
						+ " :title, :presentation, :email, :linkedin_url, :github_url, :cv_link, :work_rhythm)",
				row);
	}

	private static void assertAccepted(Executable insert) {
		try {
			insert.execute();
		}
		catch (Throwable refused) {
			fail("expected the row to be accepted, got " + FailureChains.causeChain(refused));
		}
	}

	/** The SQLState of the refusal, or a marker when the row was accepted. */
	private static String sqlStateOf(Executable insert) {
		try {
			insert.execute();
		}
		catch (DataAccessException refused) {
			for (Throwable current = refused; current != null; current = current.getCause()) {
				if (current instanceof SQLException sql) {
					return sql.getSQLState();
				}
			}
			return fail("no SQLException in " + FailureChains.causeChain(refused));
		}
		catch (Throwable other) {
			return fail("expected a DataAccessException, got " + FailureChains.causeChain(other));
		}
		return "nothing thrown";
	}

}
