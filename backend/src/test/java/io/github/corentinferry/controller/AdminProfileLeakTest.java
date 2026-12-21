package io.github.corentinferry.controller;

import io.github.corentinferry.auth.AuthCookies;
import io.github.corentinferry.config.ProductionContext;
import io.github.corentinferry.home.Availability;
import io.github.corentinferry.home.HomeContentWriteService;
import io.github.corentinferry.home.ProfileStatus;
import io.github.corentinferry.home.StrictJson;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import testsupport.AdminHttp;
import testsupport.HomeTables;
import testsupport.ProductionAdminToken;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R53, R54 and R56 of slice 11d for PUT /api/admin/home/profile, with the
 * production configuration and over real HTTP, Tomcat included, in an
 * in-memory database of its own.
 *
 * <p>R53: a fixed witness in mixed case is sent in the body, and searched
 * whole, by marker and by a fragment, ignoring case, in the body of the answer
 * and in the whole captured output. One neutral text holds the status, the
 * Content-Type, the masked body, whether the refusal read directly quotes the
 * witness, whether the answer or the output holds it, and the stored profile,
 * so that the refusal itself is proven too.
 *
 * <p>R54: a refusal of the client and an absent profile write no record at
 * WARN or ERROR, from any logger; an accepted update and the admin read never
 * write the witness. A control proves first that the capture reads a WARN
 * record and its level.
 *
 * <p>R56: a method the route does not map is refused with 405 over real HTTP,
 * through the error page of Boot.
 */
@ExtendWith(OutputCaptureExtension.class)
class AdminProfileLeakTest {

	static final String MARKER = "Rq11dAdmin";
	static final String FRAGMENT = "T6pW2";
	static final String WITNESS = MARKER + FRAGMENT + "x";

	private static final String DATABASE = "admin-profile-leak";
	private static final String PATH = "/api/admin/home/profile";
	private static final String ADMIN_HOME = "/api/admin/home";
	private static final String INSERT_PROFILE = "INSERT INTO home_profile (id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm) VALUES (1, 'Someone Example', 'SEEKING_JOB', 'AVAILABLE_LATER', 'From September', 'Nantes', 'Backend developer', ?, 'someone@example.com', 'https://www.linkedin.com/in/someone', 'https://github.com/someone', '/cv.pdf', 'Two weeks at school, two weeks at work')";
	private static final String SELECT_PROFILE = "SELECT id, full_name, status, availability, availability_note, location, title, presentation, email, linkedin_url, github_url, cv_link, work_rhythm FROM home_profile ORDER BY id";
	private static final String STORED_PRESENTATION = "First line";
	private static final String STORED = "[[1, Someone Example, SEEKING_JOB, AVAILABLE_LATER, From September, Nantes, Backend developer, First line, someone@example.com, https://www.linkedin.com/in/someone, https://github.com/someone, /cv.pdf, Two weeks at school, two weeks at work]]";

	/** A valid body: each value differs from the stored profile. */
	private static final String VALID = """
			{"fullName":"Other Person","status":"EMPLOYED","availability":"UNAVAILABLE",\
			"availabilityNote":"Not before March","location":"Lyon","title":"Java engineer",\
			"presentation":"Third line","email":"other@example.org",\
			"linkedin":"https://www.linkedin.com/in/other-person","githubUrl":"https://github.com/other-person",\
			"cvLink":"/resume.pdf","workRhythm":"Full time"}""";
	/** Refused by the strict reader only: Boot's own mapper ignores an unknown field. */
	private static final String UNKNOWN_FIELD = changed("\"workRhythm\":\"Full time\"",
			"\"workRhythm\":\"Full time\",\"" + WITNESS + "\":\"x\"");
	private static final String LINE_BREAK = changed("\"location\":\"Lyon\"", "\"location\":\"Lyon\\n" + WITNESS + "\"");
	private static final String WITNESS_PRESENTATION = changed("\"presentation\":\"Third line\"",
			"\"presentation\":\"" + WITNESS + "\"");

	/** The level is the second field of a log record: "2026-12-19T09:18:49.274+01:00 ERROR 3147 --- [...". */
	private static final Pattern WARN_OR_ERROR = Pattern.compile("^\\S+\\s+(WARN|ERROR)\\s");
	private static final Pattern TIMESTAMP = Pattern.compile("\"timestamp\":\"[^\"]*\"");
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithProductionConfiguration() {
		context = ProductionContext.start(DATABASE);
	}

	@AfterAll
	static void close() {
		if (context != null) {
			context.close();
		}
	}

	@BeforeEach
	void insertTheProfile() {
		HomeTables.clear(jdbcTemplate());
		jdbcTemplate().update(INSERT_PROFILE, STORED_PRESENTATION);
	}

	@AfterEach
	void emptyTables() {
		HomeTables.clear(jdbcTemplate());
	}

	/** Precondition: the rows of this class live in its own in-memory database, never in the local file. */
	@Test
	void usesItsOwnInMemoryDatabase() throws SQLException {
		try (Connection connection = context.getBean(DataSource.class).getConnection()) {
			assertEquals("jdbc:h2:mem:" + DATABASE, connection.getMetaData().getURL());
		}
	}

	/**
	 * Control of the capture and of WARN_OR_ERROR (lesson 4): without it, a
	 * silent console or a new log format would make every absence below green
	 * for nothing.
	 */
	@Test
	void warningsReachTheCapturedOutputAndTheirLevelIsRead(CapturedOutput output) {
		int before = output.getAll().length();
		LoggerFactory.getLogger(AdminProfileLeakTest.class).warn("capture control line");

		assertEquals(List.of("WARN | capture control line"), recordsSince(before, output));
	}

	@Test
	void unreadableJsonLeaksNothing(CapturedOutput output) throws Exception {
		assertEquals("400 | application/json | {\"error\":\"invalid_request\"}"
				+ " | witness in the refusal: true, in the answer: false, in the output: false | profile: " + STORED,
				leakOutcome(UNKNOWN_FIELD, strictRefusalHoldsWitness(UNKNOWN_FIELD), output));
	}

	/**
	 * A content rule names the field and the rule, never the value: the
	 * refusal read directly holds no witness. What could leak here is the body
	 * itself, written by a log line of the call.
	 */
	@Test
	void ruleViolationLeaksNothing(CapturedOutput output) throws Exception {
		assertEquals("400 | application/json"
				+ " | {\"error\":\"invalid_content\",\"field\":\"profile.location\",\"rule\":\"line_break\"}"
				+ " | witness in the refusal: false, in the answer: false, in the output: false | profile: " + STORED,
				leakOutcome(LINE_BREAK, serviceRefusalHoldsWitness("Lyon\n" + WITNESS), output));
	}

	@Test
	void unreadableJsonWritesNoWarnOrErrorLine(CapturedOutput output) throws Exception {
		assertEquals("400 | records at WARN or ERROR: []", recordsOfAPut(UNKNOWN_FIELD, output));
	}

	@Test
	void ruleViolationWritesNoWarnOrErrorLine(CapturedOutput output) throws Exception {
		assertEquals("400 | records at WARN or ERROR: []", recordsOfAPut(LINE_BREAK, output));
	}

	@Test
	void absentProfileWritesNoWarnOrErrorLine(CapturedOutput output) throws Exception {
		HomeTables.clear(jdbcTemplate());

		assertEquals("503 | records at WARN or ERROR: []", recordsOfAPut(WITNESS_PRESENTATION, output));
	}

	@Test
	void acceptedUpdateNeverLogsTheContent(CapturedOutput output) throws Exception {
		HttpResponse<String> response = put(WITNESS_PRESENTATION);

		assertEquals("204, witness stored: true, in the output: false",
				response.statusCode() + ", witness stored: " + SECRETS.matcher(storedProfile()).find()
						+ ", in the output: " + outputHoldsWitness(output));
	}

	@Test
	void adminReadNeverLogsTheContent(CapturedOutput output) throws Exception {
		HomeTables.clear(jdbcTemplate());
		jdbcTemplate().update(INSERT_PROFILE, WITNESS);

		HttpResponse<String> response = adminGet(ADMIN_HOME);

		assertEquals("200, witness in the answer: true, in the output: false",
				response.statusCode() + ", witness in the answer: " + SECRETS.matcher(response.body()).find()
						+ ", in the output: " + outputHoldsWitness(output));
	}

	/** R56, observed first over real HTTP: Spring answers 405 and Boot's error page writes the body. */
	@Test
	void unmappedMethodIsRefused() throws Exception {
		HttpResponse<String> response = AdminHttp.postJson(port(), PATH, VALID, ProductionAdminToken.create(),
				AdminHttp.csrfToken(port()));

		assertEquals("405 | application/json | Allow: PUT"
				+ " | {\"timestamp\":\"<time>\",\"status\":405,\"error\":\"Method Not Allowed\",\"path\":\"" + PATH + "\"}"
				+ " | profile: " + STORED,
				response.statusCode() + " | " + contentType(response)
						+ " | Allow: " + response.headers().firstValue("Allow").orElse("none")
						+ " | " + TIMESTAMP.matcher(response.body()).replaceAll("\"timestamp\":\"<time>\"")
						+ " | profile: " + storedProfileMasked());
	}

	private static String leakOutcome(String json, boolean refusalHoldsWitness, CapturedOutput output)
			throws IOException, InterruptedException {
		HttpResponse<String> response = put(json);
		return response.statusCode() + " | " + contentType(response) + " | " + masked(response.body())
				+ " | witness in the refusal: " + refusalHoldsWitness
				+ ", in the answer: " + SECRETS.matcher(response.body()).find()
				+ ", in the output: " + outputHoldsWitness(output)
				+ " | profile: " + storedProfileMasked();
	}

	/** The same body read by the strict settings directly: does the refusal quote the witness? */
	private static boolean strictRefusalHoldsWitness(String json) {
		try {
			StrictJson.builder().build().readValue(json, AdminProfileRequest.class);
			return false;
		}
		catch (JacksonException refusal) {
			return chainHoldsWitness(refusal);
		}
	}

	/** The service called directly with the location of LINE_BREAK: does its refusal quote the witness? */
	private static boolean serviceRefusalHoldsWitness(String location) {
		try {
			context.getBean(HomeContentWriteService.class).updateProfile("Other Person", ProfileStatus.EMPLOYED,
					Availability.UNAVAILABLE, "Not before March", location, "Java engineer", "Third line",
					"other@example.org", "https://www.linkedin.com/in/other-person",
					"https://github.com/other-person", "/resume.pdf", "Full time");
			return false;
		}
		catch (RuntimeException refusal) {
			return chainHoldsWitness(refusal);
		}
	}

	private static boolean chainHoldsWitness(Throwable refusal) {
		for (Throwable current = refusal; current != null; current = current.getCause()) {
			if (SECRETS.matcher(String.valueOf(current.getMessage())).find()) {
				return true;
			}
		}
		return false;
	}

	private static String recordsOfAPut(String json, CapturedOutput output) throws IOException, InterruptedException {
		int before = output.getAll().length();
		HttpResponse<String> response = put(json);
		return response.statusCode() + " | records at WARN or ERROR: " + recordsSince(before, output);
	}

	/**
	 * Every record at WARN or ERROR written since the given length, from any
	 * logger: its level, then its message, masked. Stack lines start with no
	 * timestamp, so the record that carries them is counted once.
	 */
	private static List<String> recordsSince(int before, CapturedOutput output) {
		return output.getAll().substring(before).lines()
				.filter(line -> WARN_OR_ERROR.matcher(line).find())
				.map(line -> line.split("\\s+", 3)[1] + " | " + masked(line.substring(line.indexOf(" : ") + 3)))
				.toList();
	}

	private static boolean outputHoldsWitness(CapturedOutput output) {
		return output.getAll().lines().anyMatch(line -> SECRETS.matcher(line).find());
	}

	private static HttpResponse<String> put(String json) throws IOException, InterruptedException {
		return AdminHttp.putJson(port(), PATH, json, ProductionAdminToken.create(), AdminHttp.csrfToken(port()));
	}

	/** A GET needs the auth cookie only; AdminHttp has no GET, and is left as it is. */
	private static HttpResponse<String> adminGet(String path) throws IOException, InterruptedException {
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port() + path)).GET()
					.header("Cookie", AuthCookies.AUTH_COOKIE_NAME + "=" + ProductionAdminToken.create())
					.build(), HttpResponse.BodyHandlers.ofString());
		}
	}

	private static String storedProfile() {
		return String.valueOf(jdbcTemplate().queryForList(SELECT_PROFILE).stream()
				.map(row -> row.values().stream().map(String::valueOf).toList())
				.toList());
	}

	private static String storedProfileMasked() {
		return masked(storedProfile());
	}

	private static String contentType(HttpResponse<String> response) {
		return response.headers().firstValue("Content-Type").orElse("none");
	}

	private static int port() {
		return ((WebServerApplicationContext) context).getWebServer().getPort();
	}

	private static JdbcTemplate jdbcTemplate() {
		return context.getBean(JdbcTemplate.class);
	}

	private static String masked(String text) {
		return SECRETS.matcher(String.valueOf(text)).replaceAll("<witness>");
	}

	/** VALID with one fragment replaced; a fragment that is absent stops the class rather than test VALID. */
	private static String changed(String fragment, String replacement) {
		if (!VALID.contains(fragment)) {
			throw new IllegalStateException("fragment absent from VALID: " + fragment);
		}
		return VALID.replace(fragment, replacement);
	}

}
