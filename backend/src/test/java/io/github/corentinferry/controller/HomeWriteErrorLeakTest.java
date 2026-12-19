package io.github.corentinferry.controller;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.config.ProductionContext;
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
import testsupport.HomeWriteProbeController;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R8 and R11 of slice 11d, with the production configuration and over real
 * HTTP, Tomcat included.
 *
 * <p>R8: the refused value holds a fixed witness in mixed case, searched
 * whole, by marker and by a fragment, ignoring case, in the body and in the
 * whole captured output. One neutral text holds the status, whether the cause
 * chain quoted the witness (there was something to leak, lesson 9), whether
 * the body or the output holds it, and the number of rows left, so that the
 * refusal itself is proven too.
 *
 * <p>R11: a 500 writes exactly one ERROR line, a fixed text with the simple
 * name of the root cause and its SQLState when there is one. The lines are
 * compared as a list, so their number is checked with their text, and they are
 * masked first.
 *
 * <p>A 400 or a 409 is a normal refusal that signals nothing: the output of
 * the call holds no line at WARN or ERROR, from any logger, whatever its text.
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeWriteErrorLeakTest {

	private static final String ERROR_TEXT = "Home content write failed";
	/** The level is the second field of a log record: "2026-12-19T09:18:49.274+01:00 ERROR 3147 --- [...". */
	private static final Pattern WARN_OR_ERROR = Pattern.compile("^\\S+\\s+(WARN|ERROR)\\s");
	private static final String HOME_ROWS = "SELECT (SELECT COUNT(*) FROM home_profile) + (SELECT COUNT(*) FROM home_bubble) + (SELECT COUNT(*) FROM home_step) + (SELECT COUNT(*) FROM home_hobby)";
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(HomeWriteProbeController.WITNESS) + "|" + Pattern.quote(HomeWriteProbeController.MARKER)
					+ "|" + Pattern.quote(HomeWriteProbeController.FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithProductionConfiguration() {
		context = ProductionContext.start("home-write-error-leak", HomeWriteProbeController.class);
	}

	@AfterAll
	static void close() {
		if (context != null) {
			context.close();
		}
	}

	@BeforeEach
	void emptyTablesBefore() {
		HomeTables.clear(context.getBean(JdbcTemplate.class));
	}

	@AfterEach
	void emptyTablesAfter() {
		HomeTables.clear(context.getBean(JdbcTemplate.class));
	}

	// Without it, a silent console would make every absence below green for nothing.
	@Test
	void productionWarningsReachTheCapturedOutput(CapturedOutput output) {
		LoggerFactory.getLogger(HomeWriteErrorLeakTest.class).warn("capture control line");

		assertTrue(output.getAll().contains("capture control line"), "a WARN line must reach the captured output");
	}

	@Test
	void contentRuleViolationLeaksNothing(CapturedOutput output) throws Exception {
		assertEquals("400, witness in the chain: false, in the body: false, in the output: false, rows: 0",
				leakOutcome("label-too-long", output));
	}

	@Test
	void duplicateBubbleLeaksNothing(CapturedOutput output) throws Exception {
		assertEquals("409, witness in the chain: true, in the body: false, in the output: false, rows: 1",
				leakOutcome("duplicate-bubble", output));
	}

	@Test
	void duplicateBubbleThroughTheEntityManagerLeaksNothing(CapturedOutput output) throws Exception {
		assertEquals("409, witness in the chain: true, in the body: false, in the output: false, rows: 1",
				leakOutcome("duplicate-bubble-entity-manager", output));
	}

	@Test
	void secondProfileLeaksNothing(CapturedOutput output) throws Exception {
		assertEquals("500, witness in the chain: true, in the body: false, in the output: false, rows: 1",
				leakOutcome("second-profile", output));
	}

	@Test
	void valueTooLongLeaksNothing(CapturedOutput output) throws Exception {
		assertEquals("500, witness in the chain: true, in the body: false, in the output: false, rows: 0",
				leakOutcome("value-too-long", output));
	}

	@Test
	void badGrammarLeaksNothing(CapturedOutput output) throws Exception {
		assertEquals("500, witness in the chain: true, in the body: false, in the output: false, rows: 0",
				leakOutcome("bad-grammar", output));
	}

	@Test
	void otherPersistenceFailureLeaksNothing(CapturedOutput output) throws Exception {
		assertEquals("500, witness in the chain: true, in the body: false, in the output: false, rows: 0",
				leakOutcome("persistence-bad-grammar", output));
	}

	/**
	 * Control of WARN_OR_ERROR (lesson 4): if the format of the log lines
	 * changed, the two tests below would pass on an empty list forever. A 500
	 * writes one ERROR record, so the levels read must be exactly that one.
	 */
	@Test
	void levelsOfAFailureAreRead(CapturedOutput output) throws Exception {
		List<String> lines = warnOrErrorLines("value-too-long", output);
		assertEquals(List.of("ERROR"), lines.stream().map(line -> line.split(" ", 2)[0]).toList(),
				() -> "records at WARN or ERROR: " + lines);
	}

	@Test
	void contentRuleViolationWritesNoWarnOrErrorLine(CapturedOutput output) throws Exception {
		assertEquals(List.of(), warnOrErrorLines("label-too-long", output));
	}

	@Test
	void duplicateBubbleWritesNoWarnOrErrorLine(CapturedOutput output) throws Exception {
		assertEquals(List.of(), warnOrErrorLines("duplicate-bubble", output));
	}

	@Test
	void secondProfileWritesOneErrorLine(CapturedOutput output) throws Exception {
		assertEquals(List.of("ERROR | " + ERROR_TEXT + ": JdbcSQLIntegrityConstraintViolationException, SQLState 23505"),
				errorLines("second-profile", output));
	}

	@Test
	void valueTooLongWritesOneErrorLine(CapturedOutput output) throws Exception {
		assertEquals(List.of("ERROR | " + ERROR_TEXT + ": JdbcSQLDataException, SQLState 22001"),
				errorLines("value-too-long", output));
	}

	@Test
	void badGrammarWritesOneErrorLine(CapturedOutput output) throws Exception {
		assertEquals(List.of("ERROR | " + ERROR_TEXT + ": JdbcSQLSyntaxErrorException, SQLState 42S02"),
				errorLines("bad-grammar", output));
	}

	@Test
	void otherPersistenceFailureWritesOneErrorLine(CapturedOutput output) throws Exception {
		assertEquals(List.of("ERROR | " + ERROR_TEXT + ": JdbcSQLSyntaxErrorException, SQLState 42S02"),
				errorLines("persistence-bad-grammar", output));
	}

	@Test
	void failureWithoutSqlStateWritesOneErrorLineWithoutIt(CapturedOutput output) throws Exception {
		assertEquals(List.of("ERROR | " + ERROR_TEXT + ": EmptyResultDataAccessException"),
				errorLines("empty-result", output));
	}

	private static String leakOutcome(String refusal, CapturedOutput output) throws IOException, InterruptedException {
		HttpResponse<String> response = probe(refusal);
		return response.statusCode()
				+ ", witness in the chain: " + context.getBean(HomeWriteProbeController.class).lastChainHoldsWitness()
				+ ", in the body: " + SECRETS.matcher(response.body()).find()
				+ ", in the output: " + output.getAll().lines().anyMatch(line -> SECRETS.matcher(line).find())
				+ ", rows: " + homeRows();
	}

	/** Level and text of the lines that hold the fixed text, masked. */
	private static List<String> errorLines(String refusal, CapturedOutput output)
			throws IOException, InterruptedException {
		probe(refusal);
		return output.getAll().lines()
				.filter(line -> line.contains(ERROR_TEXT))
				.map(line -> (line.contains(" ERROR ") ? "ERROR" : "other") + " | "
						+ masked(line.substring(line.indexOf(ERROR_TEXT))))
				.toList();
	}

	/**
	 * Every record at WARN or ERROR written during the call, from any logger:
	 * its level, then what follows the process id, masked. Stack lines start
	 * with no timestamp, so the record that carries them is counted once.
	 */
	private static List<String> warnOrErrorLines(String refusal, CapturedOutput output)
			throws IOException, InterruptedException {
		int before = output.getAll().length();
		probe(refusal);
		return output.getAll().substring(before).lines()
				.filter(line -> WARN_OR_ERROR.matcher(line).find())
				.map(line -> line.split("\\s+", 3)[1] + " | " + masked(line.substring(line.indexOf(" --- ") + 5)))
				.toList();
	}

	private static HttpResponse<String> probe(String refusal) throws IOException, InterruptedException {
		int port = ((WebServerApplicationContext) context).getWebServer().getPort();
		return AdminHttp.post(port, HomeWriteProbeController.PATH + refusal, adminToken(), AdminHttp.csrfToken(port));
	}

	private static int homeRows() {
		return context.getBean(JdbcTemplate.class).queryForObject(HOME_ROWS, Integer.class);
	}

	/** Signed with the fake secret of ProductionContext, on the real clock it runs with. */
	private static String adminToken() {
		Instant now = Instant.now();
		JWTClaimsSet claims = new JWTClaimsSet.Builder()
				.subject(ProductionContext.ADMIN_USERNAME)
				.issuer(TestJwts.ISSUER)
				.issueTime(Date.from(now.minusSeconds(60)))
				.expirationTime(Date.from(now.plusSeconds(30 * 60)))
				.build();
		SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
		try {
			jwt.sign(new MACSigner(Base64.getDecoder().decode(ProductionContext.JWT_SECRET)));
		}
		catch (JOSEException exception) {
			throw new IllegalStateException(exception);
		}
		return jwt.serialize();
	}

	private static String masked(String text) {
		return SECRETS.matcher(String.valueOf(text)).replaceAll("<witness>");
	}

}
