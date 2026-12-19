package io.github.corentinferry.controller;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import io.github.corentinferry.auth.TestJwts;
import io.github.corentinferry.config.ProductionContext;
import io.github.corentinferry.home.StrictJson;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import testsupport.AdminHttp;
import testsupport.StrictBodyProbeController;
import testsupport.StrictBodyProbeController.ProbeBody;
import tools.jackson.core.JacksonException;

import java.io.IOException;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R18 of slice 11d, with the production configuration and over real HTTP:
 * the strict reader leaks nothing of a refused body. The message of Jackson
 * quotes what it refuses, a field name or a value, and the body of the admin
 * may hold a secret.
 *
 * <p>A fixed witness in mixed case is placed where the strict reader refuses
 * it, and searched whole, by marker and by a fragment, ignoring case, in the
 * body and in the whole captured output. One neutral text holds the status,
 * the Content-Type and the masked body, so that the refusal is proven exactly,
 * whether the message of Jackson quotes the witness (there is something to
 * leak, lesson 9), and whether the body or the output holds it.
 *
 * <p>A refused body is a client error: the output of the call holds no line
 * at WARN or ERROR, from any logger, whatever its text.
 */
@ExtendWith(OutputCaptureExtension.class)
class StrictJsonBodyLeakTest {

	static final String MARKER = "Rq11dStrict";
	static final String FRAGMENT = "Q4vN8";
	static final String WITNESS = MARKER + FRAGMENT + "m";

	private static final String UNKNOWN_FIELD =
			"{\"year\":2020,\"label\":\"A label\",\"kind\":\"EDUCATION\",\"" + WITNESS + "\":1}";
	private static final String TEXT_FOR_A_NUMBER =
			"{\"year\":\"" + WITNESS + "\",\"label\":\"A label\",\"kind\":\"EDUCATION\"}";
	private static final String REFUSED = "400 | application/json | {\"error\":\"invalid_request\"}"
			+ ", witness in the message of Jackson: true, in the body: false, in the output: false";
	/** The level is the second field of a log record: "2026-12-19T09:18:49.274+01:00 ERROR 3147 --- [...". */
	private static final Pattern WARN_OR_ERROR = Pattern.compile("^\\S+\\s+(WARN|ERROR)\\s");
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithProductionConfiguration() {
		context = ProductionContext.start("strict-json-body-leak", StrictBodyProbeController.class);
	}

	@AfterAll
	static void close() {
		if (context != null) {
			context.close();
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
		LoggerFactory.getLogger(StrictJsonBodyLeakTest.class).warn("capture control line");

		List<String> lines = warnOrErrorLinesSince(before, output);
		assertEquals(List.of("WARN"), lines.stream().map(line -> line.split(" ", 2)[0]).toList(),
				() -> "records at WARN or ERROR: " + lines);
	}

	@Test
	void unknownFieldLeaksNothing(CapturedOutput output) throws Exception {
		assertEquals(REFUSED, leakOutcome(UNKNOWN_FIELD, output));
	}

	@Test
	void textForANumberLeaksNothing(CapturedOutput output) throws Exception {
		assertEquals(REFUSED, leakOutcome(TEXT_FOR_A_NUMBER, output));
	}

	@Test
	void unknownFieldWritesNoWarnOrErrorLine(CapturedOutput output) throws Exception {
		assertEquals(List.of(), warnOrErrorLines(UNKNOWN_FIELD, output));
	}

	@Test
	void textForANumberWritesNoWarnOrErrorLine(CapturedOutput output) throws Exception {
		assertEquals(List.of(), warnOrErrorLines(TEXT_FOR_A_NUMBER, output));
	}

	private static String leakOutcome(String json, CapturedOutput output) throws IOException, InterruptedException {
		HttpResponse<String> response = send(json);
		String contentType = response.headers().firstValue("Content-Type").orElse("none");
		return response.statusCode() + " | " + contentType + " | " + masked(response.body())
				+ ", witness in the message of Jackson: " + strictMessageHoldsWitness(json)
				+ ", in the body: " + SECRETS.matcher(response.body()).find()
				+ ", in the output: " + output.getAll().lines().anyMatch(line -> SECRETS.matcher(line).find());
	}

	/** The same body read by the strict settings directly: does the refusal quote the witness? */
	private static boolean strictMessageHoldsWitness(String json) {
		try {
			StrictJson.builder().build().readValue(json, ProbeBody.class);
			return false;
		}
		catch (JacksonException refusal) {
			return SECRETS.matcher(String.valueOf(refusal.getMessage())).find();
		}
	}

	/**
	 * Every record at WARN or ERROR written during the call, from any logger:
	 * its level, then what follows the process id, masked.
	 */
	private static List<String> warnOrErrorLines(String json, CapturedOutput output)
			throws IOException, InterruptedException {
		int before = output.getAll().length();
		send(json);
		return warnOrErrorLinesSince(before, output);
	}

	private static List<String> warnOrErrorLinesSince(int before, CapturedOutput output) {
		return output.getAll().substring(before).lines()
				.filter(line -> WARN_OR_ERROR.matcher(line).find())
				.map(line -> line.split("\\s+", 3)[1] + " | " + masked(line.substring(line.indexOf(" --- ") + 5)))
				.toList();
	}

	private static HttpResponse<String> send(String json) throws IOException, InterruptedException {
		int port = ((WebServerApplicationContext) context).getWebServer().getPort();
		return AdminHttp.postJson(port, StrictBodyProbeController.PATH, json, adminToken(), AdminHttp.csrfToken(port));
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
