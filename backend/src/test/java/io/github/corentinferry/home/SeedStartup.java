package io.github.corentinferry.home;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import io.github.corentinferry.PortfolioBackendApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * Whole startups of the application on one named in-memory database, which
 * outlives them: a test prepares it before a startup and reads it after, even
 * when the startup is refused. The test profile gives the fake values that
 * the environment gives in production; the arguments win over it.
 */
final class SeedStartup {

	static final String ENABLED = "portfolio.home.seed.enabled";
	static final String FILLING = "--" + ENABLED + "=true";
	static final String FAKE_FILE = "--portfolio.home.seed.location=classpath:home/test-content.json";
	static final String MISSING_FILE = "--portfolio.home.seed.location=classpath:home/absent.json";

	private final String url;

	SeedStartup(String database) {
		this.url = "jdbc:h2:mem:" + database + ";DB_CLOSE_DELAY=-1";
	}

	/** Creates the tables as a first startup does, then runs the statements. */
	void prepare(String... statements) {
		try (Connection connection = connect(); Statement statement = connection.createStatement()) {
			ScriptUtils.executeSqlScript(connection, new ClassPathResource("schema.sql"));
			for (String sql : statements) {
				statement.execute(sql);
			}
		}
		catch (SQLException failed) {
			throw new IllegalStateException(failed);
		}
	}

	/** Starts and stops the application: "started", or the message of the refusal. */
	String start(String... arguments) {
		return start(context -> { }, arguments);
	}

	String start(ApplicationContextInitializer<ConfigurableApplicationContext> initializer, String... arguments) {
		String[] all = Stream.concat(
				Stream.of("--server.port=0", "--spring.main.banner-mode=off", "--spring.datasource.url=" + url),
				Stream.of(arguments)).toArray(String[]::new);
		try (ConfigurableApplicationContext context = new SpringApplicationBuilder(PortfolioBackendApplication.class)
				.profiles("test").initializers(initializer).run(all)) {
			return "started";
		}
		catch (HomeSeedException refused) {
			return refused.getMessage();
		}
		catch (RuntimeException other) {
			return FailureChains.causeChain(other);
		}
	}

	/** The number of rows of the profile, the bubbles, the steps and the main hobbies. */
	String rows() {
		return "rows " + List.of(
				query("SELECT COUNT(*) FROM home_profile").getFirst(),
				query("SELECT COUNT(*) FROM home_bubble").getFirst(),
				query("SELECT COUNT(*) FROM home_step").getFirst(),
				query("SELECT COUNT(*) FROM home_hobby").getFirst());
	}

	/** One text per row, its columns separated by a bar. */
	List<String> query(String sql) {
		try (Connection connection = connect();
				Statement statement = connection.createStatement();
				ResultSet result = statement.executeQuery(sql)) {
			List<String> rows = new ArrayList<>();
			while (result.next()) {
				List<String> columns = new ArrayList<>();
				for (int column = 1; column <= result.getMetaData().getColumnCount(); column++) {
					columns.add(result.getString(column));
				}
				rows.add(String.join(" | ", columns));
			}
			return rows;
		}
		catch (SQLException failed) {
			throw new IllegalStateException(failed);
		}
	}

	private Connection connect() throws SQLException {
		return DriverManager.getConnection(url, "sa", "");
	}

}
