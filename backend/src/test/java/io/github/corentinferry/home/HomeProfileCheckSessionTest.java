package io.github.corentinferry.home;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.fail;

/**
 * R28: under H2 2.4.240 a CHECK written with IN (or with OR, rewritten to IN)
 * depends on the session that created it and fails once that session is
 * closed (ADR 0019). In a Spring test the pool keeps that session open, so the
 * defect hides behind the order of the tests. Here plain JDBC makes it
 * deterministic: a first connection runs the real schema.sql into a fresh
 * in-memory database and is closed, then a second one inserts a valid row.
 */
class HomeProfileCheckSessionTest {

	private static final String INSERT = "INSERT INTO home_profile"
			+ " (id, status, availability, location, title, presentation, email, full_name)"
			+ " VALUES (?, ?, ?, ?, ?, ?, ?, 'Someone Example')";

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "SEEKING_APPRENTICESHIP", "SEEKING_JOB", "IN_APPRENTICESHIP", "EMPLOYED",
			"IN_TRAINING" })
	void statusCheckOutlivesTheCreatingSession(String status) throws SQLException {
		assertAcceptedOnceTheCreatingSessionIsClosed("home-profile-check-session-status-" + status, status,
				"AVAILABLE_LATER");
	}

	@ParameterizedTest(name = "{0}")
	@ValueSource(strings = { "AVAILABLE_NOW", "AVAILABLE_LATER", "UNAVAILABLE" })
	void availabilityCheckOutlivesTheCreatingSession(String availability) throws SQLException {
		assertAcceptedOnceTheCreatingSessionIsClosed("home-profile-check-session-availability-" + availability,
				"SEEKING_JOB", availability);
	}

	/**
	 * DB_CLOSE_DELAY=-1 keeps the database once the creating session is closed,
	 * as the shared test database does; SHUTDOWN drops it at the end.
	 */
	private static void assertAcceptedOnceTheCreatingSessionIsClosed(String database, String status,
			String availability) throws SQLException {
		String url = "jdbc:h2:mem:" + database + ";DB_CLOSE_DELAY=-1";
		try (Connection creating = DriverManager.getConnection(url, "sa", "");
				Statement script = creating.createStatement()) {
			script.execute("RUNSCRIPT FROM 'classpath:schema.sql'");
		}
		try (Connection inserting = DriverManager.getConnection(url, "sa", "")) {
			try {
				insert(inserting, status, availability);
			}
			catch (SQLException refused) {
				fail("expected the row to be accepted, got " + FailureChains.causeChain(refused));
			}
			finally {
				try (Statement shutdown = inserting.createStatement()) {
					shutdown.execute("SHUTDOWN");
				}
			}
		}
	}

	private static void insert(Connection connection, String status, String availability) throws SQLException {
		try (PreparedStatement insert = connection.prepareStatement(INSERT)) {
			insert.setInt(1, 1);
			insert.setString(2, status);
			insert.setString(3, availability);
			insert.setString(4, "Nantes");
			insert.setString(5, "Backend developer");
			insert.setString(6, "First line\nSecond line");
			insert.setString(7, "someone@example.com");
			insert.executeUpdate();
		}
	}

}
