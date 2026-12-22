package io.github.corentinferry.controller;

import io.github.corentinferry.config.ProductionContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import testsupport.AdminHttp;
import testsupport.HiddenBubbles;
import testsupport.HomeTables;
import testsupport.ProductionAdminToken;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R85 of slice 11d: a duplicate bubble is refused by the Java check, and by
 * the unique constraint when that check saw nothing, with the same answer.
 * Production configuration, real HTTP, and an in-memory database of its own.
 *
 * <p>HiddenBubbles hides the bubble "Git" from the reads of the application,
 * which is what a concurrent request does. Each case is one assertion over
 * one text: the answer, who refused, the labels Java was given, and the rows
 * of the four tables. The insert is sent by the save, since the database
 * generates the id; the update is sent by the commit, after the last line of
 * the service.
 */
class AdminBubbleUniqueNetTest {

	private static final String DATABASE = "admin-bubble-unique-net";
	private static final String PATH = "/api/admin/home/bubbles";
	private static final String GIT = "{\"label\":\"Git\"}";
	private static final String TOOL_GIT = "{\"group\":\"TOOL\",\"label\":\"Git\"}";
	private static final String MAVEN = PATH + "/9000000102";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLES = "INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (9000000102, 'TOOL', 'Maven', 'maven', 1), (9000000103, 'TOOL', 'Git', 'git', 0)";
	private static final String INSERT_STEP = "INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (231, 'EDUCATION', 'Developer course', 2022, 0)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (331, 'Reading', 'Mostly novels', 0)";
	private static final String DUPLICATE = "409 | application/json | {\"error\":\"duplicate_bubble\"}";
	private static final String BY_JAVA = " | refused by: Java, DuplicateBubbleException";
	private static final String BY_THE_DATABASE =
			" | refused by: the database, ConstraintViolationException on uq_home_bubble_group_label_key";
	private static final String UNCHANGED = " | profile: [[1, Someone Example]] | bubbles: [[TOOL, 0, Git, git], [TOOL, 1, Maven, maven]] | steps: [[231, Developer course]] | hobbies: [[331, Reading]]";

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithTheSpy() {
		context = ProductionContext.start(DATABASE, HiddenBubbles.class);
	}

	@AfterAll
	static void close() {
		if (context != null) {
			context.close();
		}
	}

	@BeforeEach
	void insertRows() {
		HomeTables.clear(jdbcTemplate());
		jdbcTemplate().update(INSERT_PROFILE);
		jdbcTemplate().update(INSERT_BUBBLES);
		jdbcTemplate().update(INSERT_STEP);
		jdbcTemplate().update(INSERT_HOBBY);
		spy().reset();
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate());
	}

	// Nothing hidden: the Java check refuses, before any statement.
	@ParameterizedTest(name = "[{index}] {0}")
	@ValueSource(strings = {"creation", "rename"})
	void javaRefusesFirst(String write) throws Exception {
		String answer = write.equals("creation") ? post(TOOL_GIT) : put(MAVEN, GIT);

		assertEquals(DUPLICATE + BY_JAVA + " | Java was given: [Git, Maven]" + UNCHANGED, answer + seen() + state());
	}

	@Test
	void databaseRefusesTheCreation() throws Exception {
		spy().hide("Git");

		String answer = post(TOOL_GIT);

		assertEquals(DUPLICATE + BY_THE_DATABASE + ", at the commit: false | Java was given: [Maven]" + UNCHANGED,
				answer + seen() + state());
	}

	@Test
	void databaseRefusesTheRename() throws Exception {
		spy().hide("Git");

		String answer = put(MAVEN, GIT);

		assertEquals(DUPLICATE + BY_THE_DATABASE + ", at the commit: true | Java was given: [Maven]" + UNCHANGED,
				answer + seen() + state());
	}

	/** The spy stands in the way of the real repository of this database, and lets an accepted write through. */
	@Test
	void spyReachesTheDatabase() throws Exception {
		String status = post("{\"group\":\"TOOL\",\"label\":\"Docker\"}").substring(0, 3);

		assertEquals("201 | jdbc:h2:mem:" + DATABASE + " | refused by: nobody | Java was given: [Git, Maven]"
				+ " | bubbles: [[TOOL, 0, Git, git], [TOOL, 1, Maven, maven], [TOOL, 2, Docker, docker]]",
				status + " | " + databaseUrl() + seen() + bubbles());
	}

	private static String post(String body) throws IOException, InterruptedException {
		return answer(AdminHttp.postJson(port(), PATH, body, ProductionAdminToken.create(),
				AdminHttp.csrfToken(port())));
	}

	private static String put(String path, String body) throws IOException, InterruptedException {
		return answer(AdminHttp.putJson(port(), path, body, ProductionAdminToken.create(),
				AdminHttp.csrfToken(port())));
	}

	private static String answer(HttpResponse<String> response) {
		return response.statusCode() + " | " + response.headers().firstValue("Content-Type").orElse("none") + " | "
				+ response.body();
	}

	private static String seen() {
		return " | refused by: " + spy().refusedBy() + " | Java was given: " + spy().givenLabels();
	}

	private static String state() {
		return " | profile: " + rows("SELECT id, full_name FROM home_profile") + bubbles() + " | steps: "
				+ rows("SELECT id, title FROM home_step") + " | hobbies: " + rows("SELECT id, title FROM home_hobby");
	}

	private static String bubbles() {
		return " | bubbles: "
				+ rows("SELECT bubble_group, position, label, label_key FROM home_bubble ORDER BY position, id");
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private static List<List<Object>> rows(String sql) {
		return jdbcTemplate().queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values()))
				.toList();
	}

	private static String databaseUrl() throws SQLException {
		try (Connection connection = context.getBean(DataSource.class).getConnection()) {
			return connection.getMetaData().getURL();
		}
	}

	private static int port() {
		return ((WebServerApplicationContext) context).getWebServer().getPort();
	}

	private static HiddenBubbles spy() {
		return context.getBean(HiddenBubbles.class);
	}

	private static JdbcTemplate jdbcTemplate() {
		return context.getBean(JdbcTemplate.class);
	}

}
