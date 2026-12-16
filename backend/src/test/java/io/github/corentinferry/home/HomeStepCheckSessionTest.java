package io.github.corentinferry.home;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R79: every CHECK of home_step stays valid once the session that created the
 * table is closed, which a CHECK written with IN does not under H2 2.4.240
 * (ADR 0019; see HomeProfileCheckSessionTest). A first connection runs the
 * real schema.sql into a fresh in-memory database and is closed, then a
 * second one inserts. A wrong value is refused as 23513: a broken CHECK
 * refuses every row as 23514. The optional dates are null unless the case is
 * about them, so that a broken CHECK of a month only turns its own cases red.
 */
class HomeStepCheckSessionTest {

	private static final String INSERT = "INSERT INTO home_step"
			+ " (step_type, title, start_year, start_month, end_year, end_month, position)"
			+ " VALUES (?, ?, ?, ?, ?, ?, ?)";

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "EDUCATION", "EXPERIENCE" })
	void typeCheckOutlivesTheCreatingSession(String type) throws SQLException {
		assertOutcomeOnceTheCreatingSessionIsClosed("accepted", new Row(type, 2018, null, null, null, 1));
	}

	@Test
	void unknownTypeIsStillRefused() throws SQLException {
		assertOutcomeOnceTheCreatingSessionIsClosed("23513", new Row("UNKNOWN", 2018, null, null, null, 1));
	}

	// An empty CSV column is null.
	@ParameterizedTest(name = "{0}")
	@CsvSource({
			"start year, 1950, , , , 1",
			"start month, 2018, 1, , , 1",
			"end year, 2018, , 2100, , 1",
			"end month, 2018, , 2019, 12, 1",
			"end month with a year, 2018, , 2019, 6, 1",
			"position, 2018, , , , 0" })
	void checkStillAcceptsAValidValue(String check, Integer startYear, Integer startMonth, Integer endYear,
			Integer endMonth, int position) throws SQLException {
		assertOutcomeOnceTheCreatingSessionIsClosed("accepted",
				new Row("EDUCATION", startYear, startMonth, endYear, endMonth, position));
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource({
			"start year, 1949, , , , 1",
			"start month, 2018, 13, , , 1",
			"end year, 2018, , 2101, , 1",
			"end month, 2018, , 2019, 13, 1",
			"end month without a year, 2018, , , 6, 1",
			"position, 2018, , , , -1" })
	void checkStillRefusesAnInvalidValue(String check, Integer startYear, Integer startMonth, Integer endYear,
			Integer endMonth, int position) throws SQLException {
		assertOutcomeOnceTheCreatingSessionIsClosed("23513",
				new Row("EDUCATION", startYear, startMonth, endYear, endMonth, position));
	}

	private record Row(String type, Integer startYear, Integer startMonth, Integer endYear, Integer endMonth,
			int position) {
	}

	/**
	 * The outcome is "accepted" or the SQLState of the refusal. DB_CLOSE_DELAY=-1
	 * keeps the database once the creating session is closed, as the shared test
	 * database does; SHUTDOWN drops it, so each case starts from an empty one.
	 */
	private static void assertOutcomeOnceTheCreatingSessionIsClosed(String expected, Row row) throws SQLException {
		String url = "jdbc:h2:mem:home-step-check-session;DB_CLOSE_DELAY=-1";
		try (Connection creating = DriverManager.getConnection(url, "sa", "");
				Statement script = creating.createStatement()) {
			script.execute("RUNSCRIPT FROM 'classpath:schema.sql'");
		}
		String outcome = "accepted";
		String refusal = "none";
		try (Connection inserting = DriverManager.getConnection(url, "sa", "");
				Statement shutdown = inserting.createStatement()) {
			try {
				insert(inserting, row);
			}
			catch (SQLException refused) {
				outcome = refused.getSQLState();
				refusal = FailureChains.causeChain(refused);
			}
			finally {
				shutdown.execute("SHUTDOWN");
			}
		}
		assertEquals(expected, outcome, "refusal: " + refusal);
	}

	private static void insert(Connection connection, Row row) throws SQLException {
		try (PreparedStatement insert = connection.prepareStatement(INSERT)) {
			insert.setString(1, row.type());
			insert.setString(2, "Degree");
			insert.setObject(3, row.startYear(), Types.INTEGER);
			insert.setObject(4, row.startMonth(), Types.INTEGER);
			insert.setObject(5, row.endYear(), Types.INTEGER);
			insert.setObject(6, row.endMonth(), Types.INTEGER);
			insert.setInt(7, row.position());
			insert.executeUpdate();
		}
	}

}
