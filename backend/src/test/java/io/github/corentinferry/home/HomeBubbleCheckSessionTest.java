package io.github.corentinferry.home;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R46: the CHECK of the group stays valid once the session that created the
 * table is closed, which a CHECK written with IN does not under H2 2.4.240
 * (ADR 0019; see HomeProfileCheckSessionTest). A first connection runs the
 * real schema.sql into a fresh in-memory database and is closed, then a
 * second one inserts. The unknown code is refused as 23513: a broken CHECK
 * refuses every row as 23514.
 */
class HomeBubbleCheckSessionTest {

	private static final String INSERT = "INSERT INTO home_bubble (bubble_group, label, label_key, position)"
			+ " VALUES (?, ?, ?, ?)";

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "QUALITY", "LANGUAGE", "FRAMEWORK", "TOOL", "OTHER_HOBBY" })
	void groupCheckOutlivesTheCreatingSession(String group) throws SQLException {
		assertOutcomeOnceTheCreatingSessionIsClosed("accepted", group);
	}

	@Test
	void unknownGroupIsStillRefused() throws SQLException {
		assertOutcomeOnceTheCreatingSessionIsClosed("23513", "UNKNOWN");
	}

	/**
	 * DB_CLOSE_DELAY=-1 keeps the database once the creating session is closed,
	 * as the shared test database does; SHUTDOWN drops it at the end.
	 */
	private static void assertOutcomeOnceTheCreatingSessionIsClosed(String expected, String group)
			throws SQLException {
		String url = "jdbc:h2:mem:home-bubble-check-session-" + group + ";DB_CLOSE_DELAY=-1";
		try (Connection creating = DriverManager.getConnection(url, "sa", "");
				Statement script = creating.createStatement()) {
			script.execute("RUNSCRIPT FROM 'classpath:schema.sql'");
		}
		String outcome = "accepted";
		String refusal = "none";
		try (Connection inserting = DriverManager.getConnection(url, "sa", "");
				Statement shutdown = inserting.createStatement()) {
			try {
				insert(inserting, group);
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

	private static void insert(Connection connection, String group) throws SQLException {
		try (PreparedStatement insert = connection.prepareStatement(INSERT)) {
			insert.setString(1, group);
			insert.setString(2, "Git");
			insert.setString(3, "git");
			insert.setInt(4, 1);
			insert.executeUpdate();
		}
	}

}
