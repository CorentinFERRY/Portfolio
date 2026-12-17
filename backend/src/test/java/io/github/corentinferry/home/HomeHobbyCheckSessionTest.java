package io.github.corentinferry.home;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R95: the CHECK of home_hobby, on the position, stays valid once the session
 * that created the table is closed, which a CHECK written with IN does not
 * under H2 2.4.240 (ADR 0019; see HomeProfileCheckSessionTest). A first
 * connection runs the real schema.sql into a fresh in-memory database and is
 * closed, then a second one inserts. A wrong value is refused as 23513: a
 * broken CHECK refuses every row as 23514.
 */
class HomeHobbyCheckSessionTest {

	@ParameterizedTest(name = "{0} {1}")
	@CsvSource({ "0, accepted", "-1, 23513" })
	void positionCheckOutlivesTheCreatingSession(int position, String expected) throws SQLException {
		assertOutcomeOnceTheCreatingSessionIsClosed(expected, position);
	}

	/**
	 * The outcome is "accepted" or the SQLState of the refusal. DB_CLOSE_DELAY=-1
	 * keeps the database once the creating session is closed, as the shared test
	 * database does; SHUTDOWN drops it, so each case starts from an empty one.
	 */
	private static void assertOutcomeOnceTheCreatingSessionIsClosed(String expected, int position)
			throws SQLException {
		String url = "jdbc:h2:mem:home-hobby-check-session;DB_CLOSE_DELAY=-1";
		try (Connection creating = DriverManager.getConnection(url, "sa", "");
				Statement script = creating.createStatement()) {
			script.execute("RUNSCRIPT FROM 'classpath:schema.sql'");
		}
		String outcome = "accepted";
		String refusal = "none";
		try (Connection inserting = DriverManager.getConnection(url, "sa", "");
				Statement shutdown = inserting.createStatement()) {
			try {
				insert(inserting, position);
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

	private static void insert(Connection connection, int position) throws SQLException {
		try (PreparedStatement insert = connection.prepareStatement(
				"INSERT INTO home_hobby (title, description, position) VALUES (?, ?, ?)")) {
			insert.setString(1, "Reading");
			insert.setString(2, "Mostly novels");
			insert.setInt(3, position);
			insert.executeUpdate();
		}
	}

}
