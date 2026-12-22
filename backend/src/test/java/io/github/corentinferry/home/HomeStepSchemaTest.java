package io.github.corentinferry.home;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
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

/**
 * R71 to R78: ddl-auto=validate checks neither constraints nor lengths, so
 * each one is proven here by JDBC, outside JPA and the Java rules. A row is
 * "accepted" or named by the SQLState of its refusal: 23513 for a CHECK,
 * 23502 for NOT NULL, 23505 for the primary key. Two rows are compared as one
 * list, so that a refused first row cannot pass for a refused duplicate.
 * Column names are constants of the test, values are bound.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ImportAutoConfiguration(JdbcTemplateAutoConfiguration.class)
class HomeStepSchemaTest {

	private static final String ACCEPTED = "accepted";
	private static final String CHECK_VIOLATION = "23513";
	private static final String NOT_NULL_VIOLATION = "23502";
	private static final String UNIQUE_VIOLATION = "23505";
	private static final String SMILE = "😀";

	private static final Set<String> COLUMNS = Set.of(
			"id", "step_type", "title", "place", "detail", "start_year", "start_month", "end_year",
			"end_month", "position");

	private final JdbcTemplate jdbcTemplate;

	@Autowired
	HomeStepSchemaTest(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "id", "step_type", "title", "start_year", "position" })
	void rejectsNullRequiredColumn(String column) {
		assertOutcomes(List.of(NOT_NULL_VIOLATION), List.of(rowWith(column, null)));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "place", "detail", "start_month", "end_month" })
	void acceptsNullOptionalColumn(String column) {
		assertOutcomes(List.of(ACCEPTED), List.of(rowWith(column, null)));
	}

	@Test
	void acceptsOngoingStep() {
		Map<String, Object> ongoing = rowWith("end_year", null);
		ongoing.put("end_month", null);

		assertOutcomes(List.of(ACCEPTED), List.of(ongoing));
	}

	@ParameterizedTest(name = "{0}")
	@EnumSource(StepType.class)
	void acceptsEveryTypeCode(StepType type) {
		assertOutcomes(List.of(ACCEPTED), List.of(rowWith("step_type", type.name())));
	}

	@ParameterizedTest(name = "[{0}]")
	@ValueSource(strings = { "UNKNOWN", "education", "" })
	void rejectsUnknownTypeCode(String code) {
		assertOutcomes(List.of(CHECK_VIOLATION), List.of(rowWith("step_type", code)));
	}

	@ParameterizedTest(name = "{0} {1}")
	@CsvSource({ "start_year, 1950", "start_year, 2100", "end_year, 1950", "end_year, 2100" })
	void acceptsYearBounds(String column, int year) {
		assertOutcomes(List.of(ACCEPTED), List.of(rowWith(column, year)));
	}

	@ParameterizedTest(name = "{0} {1}")
	@CsvSource({ "start_year, 1949", "start_year, 2101", "end_year, 1949", "end_year, 2101" })
	void rejectsYearOutOfRange(String column, int year) {
		assertOutcomes(List.of(CHECK_VIOLATION), List.of(rowWith(column, year)));
	}

	@ParameterizedTest(name = "{0} {1}")
	@CsvSource({ "start_month, 1", "start_month, 12", "end_month, 1", "end_month, 12" })
	void acceptsMonthBounds(String column, int month) {
		assertOutcomes(List.of(ACCEPTED), List.of(rowWith(column, month)));
	}

	@ParameterizedTest(name = "{0} {1}")
	@CsvSource({ "start_month, 0", "start_month, 13", "end_month, 0", "end_month, 13" })
	void rejectsMonthOutOfRange(String column, int month) {
		assertOutcomes(List.of(CHECK_VIOLATION), List.of(rowWith(column, month)));
	}

	@Test
	void rejectsEndMonthWithoutYear() {
		assertOutcomes(List.of(CHECK_VIOLATION), List.of(rowWith("end_year", null)));
	}

	@Test
	void acceptsPositionZero() {
		assertOutcomes(List.of(ACCEPTED), List.of(rowWith("position", 0)));
	}

	@Test
	void rejectsNegativePosition() {
		assertOutcomes(List.of(CHECK_VIOLATION), List.of(rowWith("position", -1)));
	}

	// Texts: twice the code points of the Java rule, since H2 counts UTF-16
	// units and a code point takes at most two of them.
	@ParameterizedTest(name = "{0}")
	@CsvSource({ "STEP_TYPE, 32", "TITLE, 240", "PLACE, 240", "DETAIL, 2000" })
	void columnLengths(String column, long length) {
		assertEquals(List.of(length), jdbcTemplate.queryForList(
				"SELECT CHARACTER_MAXIMUM_LENGTH FROM INFORMATION_SCHEMA.COLUMNS"
						+ " WHERE TABLE_NAME = 'HOME_STEP' AND COLUMN_NAME = ?",
				Long.class, column));
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource({ "title, 120", "place, 120", "detail, 1000" })
	void acceptsLimitInEmojis(String column, int codePoints) {
		assertOutcomes(List.of(ACCEPTED), List.of(rowWith(column, SMILE.repeat(codePoints))));
	}

	@Test
	void rejectsDuplicateId() {
		assertOutcomes(List.of(ACCEPTED, UNIQUE_VIOLATION),
				List.of(rowWith("id", 1_000_000L), rowWith("id", 1_000_000L)));
	}

	private static Map<String, Object> rowWith(String column, Object value) {
		Map<String, Object> row = new LinkedHashMap<>();
		row.put("step_type", "EDUCATION");
		row.put("title", "Degree");
		row.put("place", "Nantes");
		row.put("detail", "Detail");
		row.put("start_year", 2018);
		row.put("start_month", 5);
		row.put("end_year", 2019);
		row.put("end_month", 6);
		row.put("position", 1);
		row.put(column, value);
		return row;
	}

	private void assertOutcomes(List<String> expected, List<Map<String, Object>> rows) {
		List<String> outcomes = new ArrayList<>();
		List<String> refusals = new ArrayList<>();
		for (Map<String, Object> row : rows) {
			try {
				insert(row);
				outcomes.add(ACCEPTED);
			}
			catch (DataAccessException refused) {
				outcomes.add(sqlStateOf(refused));
				refusals.add(FailureChains.causeChain(refused));
			}
		}
		assertEquals(expected, outcomes, () -> "refusals: " + refusals);
	}

	/**
	 * A named parameter without a value is refused, but a value without a
	 * parameter would be ignored: hence the check of the column names. The
	 * presence of the id chooses the statement, never its value: an absent id is
	 * generated, a null one is sent to the database.
	 */
	private void insert(Map<String, Object> row) {
		if (!COLUMNS.containsAll(row.keySet())) {
			throw new IllegalArgumentException("unknown column in " + row.keySet());
		}
		String sql = row.containsKey("id")
				? "INSERT INTO home_step (id, step_type, title, place, detail,"
						+ " start_year, start_month, end_year, end_month, position)"
						+ " VALUES (:id, :step_type, :title, :place, :detail,"
						+ " :start_year, :start_month, :end_year, :end_month, :position)"
				: "INSERT INTO home_step (step_type, title, place, detail,"
						+ " start_year, start_month, end_year, end_month, position)"
						+ " VALUES (:step_type, :title, :place, :detail,"
						+ " :start_year, :start_month, :end_year, :end_month, :position)";
		new NamedParameterJdbcTemplate(jdbcTemplate).update(sql, row);
	}

	private static String sqlStateOf(DataAccessException refused) {
		for (Throwable current = refused; current != null; current = current.getCause()) {
			if (current instanceof SQLException sql) {
				return sql.getSQLState();
			}
		}
		return "no SQLState";
	}

}
