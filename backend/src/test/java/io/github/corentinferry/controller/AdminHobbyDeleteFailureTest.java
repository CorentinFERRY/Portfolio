package io.github.corentinferry.controller;

import io.github.corentinferry.config.ProductionContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import testsupport.AdminHttp;
import testsupport.HomeTables;
import testsupport.ProductionAdminToken;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R44 of slice 11d2: a main hobby is deleted and the list renumbered in one
 * transaction, so a renumbering that fails gives the hobby and every position
 * back. Production configuration, real HTTP, and an in-memory database of its
 * own.
 *
 * <p>The failure is real: during a test, this database refuses the position
 * 1. The hobbies hold the positions 0, 3 and 5; without the first one, 3
 * becomes 0, which is accepted, then 5 becomes 1, which is refused. No stored
 * row has the position 1, so only the renumbering can meet the constraint, and
 * only after a first change that has to be undone too. The constraint is a
 * plain comparison: under H2, IN and OR would depend on the session that
 * created it (ADR 0019). It is on the hobbies only, and a step has the id of
 * the deleted hobby, so a deletion made among the steps meets no failure.
 *
 * <p>The texts of the hobbies hold a witness, masked in the compared texts. H2
 * does not quote the row in this refusal: the second test proves that the
 * application does not write the texts it has read either.
 */
@ExtendWith(OutputCaptureExtension.class)
class AdminHobbyDeleteFailureTest {

	private static final String MARKER = "Rq11d2Hobby";
	private static final String FRAGMENT = "C5wL9";
	private static final String WITNESS = MARKER + FRAGMENT;

	private static final String DATABASE = "admin-hobby-delete-failure";
	private static final String FIRST_HOBBY = "/api/admin/home/hobbies/9000000403";
	private static final String REFUSE_POSITION_ONE =
			"ALTER TABLE home_hobby ADD CONSTRAINT ck_test_refused_position CHECK (position <> 1)";
	private static final String ACCEPT_POSITION_ONE =
			"ALTER TABLE home_hobby DROP CONSTRAINT IF EXISTS ck_test_refused_position";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, location, title, presentation, email) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_NOW', 'Nantes', 'Backend developer', 'First line', 'someone@example.com')";
	private static final String INSERT_BUBBLE =
			"INSERT INTO home_bubble (id, bubble_group, label, label_key, position) VALUES (131, 'QUALITY', 'Rigorous', 'rigorous', 0)";
	private static final String INSERT_STEP =
			"INSERT INTO home_step (id, step_type, title, start_year, position) VALUES (9000000403, 'EDUCATION', 'High school', 2012, 0)";
	private static final String INSERT_HOBBY =
			"INSERT INTO home_hobby (id, title, description, position) VALUES (?, ?, ?, ?)";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final String SELECT_BUBBLES =
			"SELECT id, bubble_group, label, label_key, position FROM home_bubble ORDER BY id";
	private static final String SELECT_STEPS = "SELECT id, step_type, title, place, detail, start_year, start_month, end_year, end_month, position FROM home_step ORDER BY id";
	private static final String SELECT_HOBBIES = "SELECT id, title, description, position FROM home_hobby ORDER BY id";
	private static final String INTERNAL_ERROR = "500 | application/json | {\"error\":\"internal_error\"}";
	private static final String UNCHANGED = "profile: [[1, Someone Example, SEEKING_JOB, AVAILABLE_NOW, null, Nantes, Backend developer, First line, someone@example.com, null, null, null, null]]"
			+ " | bubbles: [[131, QUALITY, Rigorous, rigorous, 0]]"
			+ " | steps: [[9000000403, EDUCATION, High school, null, null, 2012, null, null, null, 0]]"
			+ " | hobbies: [[9000000401, <witness> title three, <witness> description three, 5], [9000000402, <witness> title two, <witness> description two, 3], [9000000403, <witness> title one, <witness> description one, 0]]";

	/** The level is the second field of a log record: "2026-12-19T09:18:49.274+01:00 ERROR 3147 --- [...". */
	private static final Pattern WARN_OR_ERROR = Pattern.compile("^\\S+\\s+(WARN|ERROR)\\s");
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void start() {
		context = ProductionContext.start(DATABASE);
	}

	@AfterAll
	static void close() {
		if (context != null) {
			context.close();
		}
	}

	@BeforeEach
	void insertRowsThenRefuseThePosition() {
		HomeTables.clear(jdbcTemplate());
		jdbcTemplate().update(INSERT_PROFILE);
		jdbcTemplate().update(INSERT_BUBBLE);
		jdbcTemplate().update(INSERT_STEP);
		insertHobby(9_000_000_401L, " three", 5);
		insertHobby(9_000_000_402L, " two", 3);
		insertHobby(9_000_000_403L, " one", 0);
		jdbcTemplate().execute(REFUSE_POSITION_ONE);
	}

	@AfterEach
	void acceptThePositionThenEmptyTables() {
		jdbcTemplate().execute(ACCEPT_POSITION_ONE);
		HomeTables.clear(jdbcTemplate());
	}

	/** The single ERROR record names the check violation: the failure is the one prepared above. */
	@Test
	void failedRenumberingKeepsTheHobby(CapturedOutput output) throws Exception {
		int before = output.getAll().length();
		String answer = answer(delete());

		assertEquals(INTERNAL_ERROR + " | records at WARN or ERROR: "
				+ List.of("ERROR | Home content write failed: JdbcSQLIntegrityConstraintViolationException, SQLState 23513")
				+ " | " + UNCHANGED,
				answer + " | records at WARN or ERROR: " + recordsSince(before, output) + " | " + state());
	}

	@Test
	void failedRenumberingLeaksNothing(CapturedOutput output) throws Exception {
		HttpResponse<String> response = delete();

		assertEquals(INTERNAL_ERROR + " | witness in the answer: false, in the output: false",
				answer(response) + " | witness in the answer: " + SECRETS.matcher(response.body()).find()
						+ ", in the output: " + SECRETS.matcher(output.getAll()).find());
	}

	private static void insertHobby(long id, String suffix, int position) {
		jdbcTemplate().update(INSERT_HOBBY, id, WITNESS + " title" + suffix, WITNESS + " description" + suffix,
				position);
	}

	private static HttpResponse<String> delete() throws IOException, InterruptedException {
		int port = ((WebServerApplicationContext) context).getWebServer().getPort();
		return AdminHttp.delete(port, FIRST_HOBBY, ProductionAdminToken.create(), AdminHttp.csrfToken(port));
	}

	private static String answer(HttpResponse<String> response) {
		return response.statusCode() + " | " + response.headers().firstValue("Content-Type").orElse("none") + " | "
				+ masked(response.body());
	}

	/** Every record at WARN or ERROR written since the given length, from any logger: its level, then its message. */
	private static List<String> recordsSince(int before, CapturedOutput output) {
		return output.getAll().substring(before).lines()
				.filter(line -> WARN_OR_ERROR.matcher(line).find())
				.map(line -> line.split("\\s+", 3)[1] + " | " + masked(line.substring(line.indexOf(" : ") + 3)))
				.toList();
	}

	/** The rows of the four tables. */
	private static String state() {
		return masked("profile: " + rows(SELECT_PROFILE) + " | bubbles: " + rows(SELECT_BUBBLES) + " | steps: "
				+ rows(SELECT_STEPS) + " | hobbies: " + rows(SELECT_HOBBIES));
	}

	/** Each row as the list of its values, in the order of the columns of the query. */
	private static List<List<Object>> rows(String sql) {
		return jdbcTemplate().queryForList(sql).stream().<List<Object>>map(row -> new ArrayList<>(row.values()))
				.toList();
	}

	private static JdbcTemplate jdbcTemplate() {
		return context.getBean(JdbcTemplate.class);
	}

	private static String masked(String text) {
		return SECRETS.matcher(text).replaceAll("<witness>");
	}

}
