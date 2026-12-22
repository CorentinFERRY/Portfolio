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
 * R41 to R45: ddl-auto=validate checks neither constraints nor lengths, so
 * each one is proven here by JDBC, outside JPA and the Java rules. A row is
 * "accepted" or named by the SQLState of its refusal: 23513 for a CHECK,
 * 23502 for NOT NULL, 23505 for a unique or primary key. Two rows are
 * compared as one list, so that a refused first row cannot pass for a refused
 * duplicate. Column names are constants of the test, values are bound.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
@ImportAutoConfiguration(JdbcTemplateAutoConfiguration.class)
class HomeBubbleSchemaTest {

	private static final String ACCEPTED = "accepted";
	private static final String CHECK_VIOLATION = "23513";
	private static final String NOT_NULL_VIOLATION = "23502";
	private static final String UNIQUE_VIOLATION = "23505";
	private static final String SMILE = "😀";

	private static final Set<String> COLUMNS = Set.of(
			"id", "bubble_group", "label", "label_key", "position");

	private final JdbcTemplate jdbcTemplate;

	@Autowired
	HomeBubbleSchemaTest(JdbcTemplate jdbcTemplate) {
		this.jdbcTemplate = jdbcTemplate;
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "id", "bubble_group", "label", "label_key", "position" })
	void rejectsNullColumn(String column) {
		assertOutcomes(List.of(NOT_NULL_VIOLATION), List.of(rowWith(column, null)));
	}

	@ParameterizedTest(name = "{0}")
	@EnumSource(BubbleGroup.class)
	void acceptsEveryGroupCode(BubbleGroup group) {
		assertOutcomes(List.of(ACCEPTED), List.of(rowWith("bubble_group", group.name())));
	}

	@ParameterizedTest(name = "[{0}]")
	@ValueSource(strings = { "UNKNOWN", "tool", "" })
	void rejectsUnknownGroupCode(String code) {
		assertOutcomes(List.of(CHECK_VIOLATION), List.of(rowWith("bubble_group", code)));
	}

	@Test
	void acceptsPositionZero() {
		assertOutcomes(List.of(ACCEPTED), List.of(rowWith("position", 0)));
	}

	@Test
	void rejectsNegativePosition() {
		assertOutcomes(List.of(CHECK_VIOLATION), List.of(rowWith("position", -1)));
	}

	// Label and key: twice the 40 code points of the Java rule, since H2 counts
	// UTF-16 units and a code point takes at most two of them.
	@ParameterizedTest(name = "{0}")
	@CsvSource({ "BUBBLE_GROUP, 32", "LABEL, 80", "LABEL_KEY, 80" })
	void columnLengths(String column, long length) {
		assertEquals(List.of(length), jdbcTemplate.queryForList(
				"SELECT CHARACTER_MAXIMUM_LENGTH FROM INFORMATION_SCHEMA.COLUMNS"
						+ " WHERE TABLE_NAME = 'HOME_BUBBLE' AND COLUMN_NAME = ?",
				Long.class, column));
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "label", "label_key" })
	void acceptsFortyEmojis(String column) {
		assertOutcomes(List.of(ACCEPTED), List.of(rowWith(column, SMILE.repeat(40))));
	}

	// U+0130 is the only code point whose lower case is longer: i and U+0307.
	@Test
	void acceptsKeyOfFortyDottedCapitalI() {
		assertOutcomes(List.of(ACCEPTED), List.of(row("TOOL", "İ".repeat(40), "i̇".repeat(40))));
	}

	@Test
	void rejectsSameKeyInOneGroup() {
		assertOutcomes(List.of(ACCEPTED, UNIQUE_VIOLATION),
				List.of(row("TOOL", "Git", "git"), row("TOOL", "Git", "git")));
	}

	@Test
	void rejectsCaseVariantInOneGroup() {
		assertOutcomes(List.of(ACCEPTED, UNIQUE_VIOLATION),
				List.of(row("TOOL", "Git", "git"), row("TOOL", "GIT", "git")));
	}

	@Test
	void acceptsSameLabelInTwoGroups() {
		assertOutcomes(List.of(ACCEPTED, ACCEPTED),
				List.of(row("TOOL", "Git", "git"), row("LANGUAGE", "Git", "git")));
	}

	@Test
	void acceptsCaseVariantInAnotherGroup() {
		assertOutcomes(List.of(ACCEPTED, ACCEPTED),
				List.of(row("TOOL", "Git", "git"), row("LANGUAGE", "GIT", "git")));
	}

	@Test
	void rejectsDuplicateId() {
		Map<String, Object> first = row("TOOL", "Git", "git");
		first.put("id", 1_000_000L);
		Map<String, Object> second = row("TOOL", "Maven", "maven");
		second.put("id", 1_000_000L);

		assertOutcomes(List.of(ACCEPTED, UNIQUE_VIOLATION), List.of(first, second));
	}

	private static Map<String, Object> row(String group, String label, String labelKey) {
		Map<String, Object> row = new LinkedHashMap<>();
		row.put("bubble_group", group);
		row.put("label", label);
		row.put("label_key", labelKey);
		row.put("position", 1);
		return row;
	}

	private static Map<String, Object> rowWith(String column, Object value) {
		Map<String, Object> row = row("TOOL", "Git", "git");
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
				? "INSERT INTO home_bubble (id, bubble_group, label, label_key, position)"
						+ " VALUES (:id, :bubble_group, :label, :label_key, :position)"
				: "INSERT INTO home_bubble (bubble_group, label, label_key, position)"
						+ " VALUES (:bubble_group, :label, :label_key, :position)";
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
