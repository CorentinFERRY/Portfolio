package io.github.corentinferry.controller;

import io.github.corentinferry.auth.AuthCookies;
import io.github.corentinferry.auth.FixedClockConfig;
import io.github.corentinferry.auth.TestAdminPassword;
import io.github.corentinferry.auth.TestJwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.servlet.mvc.support.DefaultHandlerExceptionResolver;
import testsupport.JsonBodyProbeController;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R19, made global: an unreadable body, a value rejected by validation or an
 * unsupported Content-Type gets the generic 400 invalid_request on any
 * endpoint, and what the client sent reaches neither the logs, at any
 * captured level, nor the response.
 *
 * <p>Without a handler, DefaultHandlerExceptionResolver writes
 * {@code Resolved [<exception>]} at WARN, and the exception message quotes the
 * body token, the rejected value or the Content-Type.
 *
 * <p>Every logging level read here is set here. The resolver runs at WARN on
 * purpose: the production configuration may silence it, and this test must
 * still see what a handler would let through. Spring MVC stays at INFO: at
 * DEBUG it quotes an unreadable body whatever the handler, a LIMITE
 * characterized by the slice 9 tests.
 *
 * <p>Each case checks the exact 400: a 401 or a 403 from the security chain
 * can never pass for the expected answer. {@link #acceptedBodyReachesTheProbe}
 * shows that the cookie and CSRF token used here do reach the probe.
 */
@ActiveProfiles("test")
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
		"logging.level.org.springframework.web.servlet.mvc.support.DefaultHandlerExceptionResolver=WARN",
		"logging.level.org.springframework.web=INFO",
		"logging.level.org.springframework.security=DEBUG",
		"logging.level.io.github.corentinferry=DEBUG"})
@Import({FixedClockConfig.class, JsonBodyProbeController.class})
@ExtendWith(OutputCaptureExtension.class)
class InvalidRequestLoggingTest {

	private static final String JSON = "application/json";
	private static final String LOGIN = "/api/auth/login";
	private static final String CSRF = "/api/auth/csrf";
	private static final String CSRF_HEADER = "X-XSRF-TOKEN";
	private static final String INVALID_REQUEST_BODY = "{\"error\":\"invalid_request\"}";
	/** Short enough for the probe's validator: the body is accepted. */
	private static final String ACCEPTED_SECRET = "short";

	/**
	 * Written by the test itself through the resolver's logger, at WARN: if it
	 * is captured, a WARN of the resolver would be captured too.
	 */
	private static final String CAPTURE_WITNESS = "rq10capturewitness3Hv7Yd2Ka9";

	private static final Witness BODY = new Witness("rq10bodyprobe", "6Lw2Nf8Tc3");
	private static final Witness REJECTED = new Witness("rq10rejectprobe", "4Pj9Bs1Gx7");
	private static final Witness CONTENT_TYPE = new Witness("rq10typeprobe", "8Rk3Zm5Wq2");
	private static final Witness LOGIN_BODY = new Witness("rq10loginprobe", "2Ds6Hc4Vn8");

	@LocalServerPort
	private int port;

	private String csrfToken;

	@DynamicPropertySource
	static void credentials(DynamicPropertyRegistry registry) {
		TestJwts.registerSecret(registry);
		TestAdminPassword.registerHash(registry);
	}

	@BeforeEach
	void freshCsrfToken() throws Exception {
		csrfToken = fetchCsrfToken();
	}

	/** Positive witness of the route: same cookie and CSRF token, a body the probe accepts. */
	@Test
	void acceptedBodyReachesTheProbe() throws Exception {
		HttpResponse<String> response = postAsAdmin(JSON, secretJson(ACCEPTED_SECRET));

		assertEquals(204, response.statusCode(), () -> "accepted body, response body: " + response.body());
	}

	@Test
	void unreadableBodyLeaksNothing(CapturedOutput output) throws Exception {
		writeCaptureWitness();
		// An unquoted token: the parser quotes it in its error message.
		HttpResponse<String> response = postAsAdmin(JSON, "{\"secret\":x" + BODY.value() + "}");

		assertGenericAndSilent(output, response, BODY);
	}

	@Test
	void rejectedValueLeaksNothing(CapturedOutput output) throws Exception {
		writeCaptureWitness();
		// Readable JSON, but longer than the probe accepts: a rejected value.
		HttpResponse<String> response = postAsAdmin(JSON, secretJson(REJECTED.value()));

		assertGenericAndSilent(output, response, REJECTED);
	}

	@Test
	void unsupportedContentTypeLeaksNothing(CapturedOutput output) throws Exception {
		writeCaptureWitness();
		HttpResponse<String> response = postAsAdmin("application/x-" + CONTENT_TYPE.value(), secretJson(ACCEPTED_SECRET));

		assertGenericAndSilent(output, response, CONTENT_TYPE);
	}

	/** The login gets the same protection, now from the global handler. */
	@Test
	void unreadableLoginBodyLeaksNothing(CapturedOutput output) throws Exception {
		writeCaptureWitness();
		HttpResponse<String> response = post(LOGIN, JSON,
				"{\"username\":\"" + TestJwts.ADMIN_USERNAME + "\",\"password\":x" + LOGIN_BODY.value() + "}",
				AuthCookies.CSRF_COOKIE_NAME + "=" + csrfToken);

		assertGenericAndSilent(output, response, LOGIN_BODY);
	}

	/**
	 * One assertAll, so that every check is evaluated even when another fails.
	 * Failure messages mask the witness and are built only on failure.
	 */
	private static void assertGenericAndSilent(CapturedOutput output, HttpResponse<String> response, Witness witness) {
		String body = response.body();
		List<String> lines = output.getAll().lines().toList();
		assertAll(
				() -> assertEquals(400, response.statusCode(),
						() -> "status, response body: " + witness.mask(body)),
				// Not assertEquals: its failure message would append the raw body, witness included.
				() -> assertTrue(INVALID_REQUEST_BODY.equals(body),
						() -> "expected response body " + INVALID_REQUEST_BODY + ", got: " + witness.mask(body)),
				() -> assertFalse(containsIgnoringCase(body, witness.marker()), "response body quotes the marker"),
				() -> assertFalse(containsIgnoringCase(body, witness.fragment()),
						"response body quotes a fragment of the witness"),
				() -> assertTrue(lines.stream().anyMatch(line -> line.contains(CAPTURE_WITNESS)),
						"capture witness not captured: the absences below would mean nothing"),
				() -> assertFalse(lines.isEmpty(), "no captured line"),
				() -> assertEquals(0, lines.stream().filter(line -> containsIgnoringCase(line, witness.marker())).count(),
						() -> "lines quoting the marker: " + witness.maskAll(lines, witness.marker())),
				() -> assertEquals(0, lines.stream().filter(line -> containsIgnoringCase(line, witness.fragment())).count(),
						() -> "lines quoting a fragment of the witness: " + witness.maskAll(lines, witness.fragment())));
	}

	/**
	 * Case-insensitive: a framework may change the case of what it quotes
	 * (Spring lowercases a Content-Type), and the leak is the same.
	 */
	private static boolean containsIgnoringCase(String text, String searched) {
		return text.toLowerCase(Locale.ROOT).contains(searched.toLowerCase(Locale.ROOT));
	}

	private static void writeCaptureWitness() {
		LoggerFactory.getLogger(DefaultHandlerExceptionResolver.class).warn(CAPTURE_WITNESS);
	}

	private static String secretJson(String secret) {
		return "{\"secret\":\"" + secret + "\"}";
	}

	private HttpResponse<String> postAsAdmin(String contentType, String body) throws IOException, InterruptedException {
		return post(JsonBodyProbeController.PATH, contentType, body,
				AuthCookies.AUTH_COOKIE_NAME + "=" + TestJwts.valid() + "; "
						+ AuthCookies.CSRF_COOKIE_NAME + "=" + csrfToken);
	}

	private HttpResponse<String> post(String path, String contentType, String body, String cookies)
			throws IOException, InterruptedException {
		return send(HttpRequest.newBuilder(uri(path))
				.POST(HttpRequest.BodyPublishers.ofString(body))
				.header("Content-Type", contentType)
				.header("Cookie", cookies)
				.header(CSRF_HEADER, csrfToken));
	}

	private String fetchCsrfToken() throws IOException, InterruptedException {
		HttpResponse<String> response = send(HttpRequest.newBuilder(uri(CSRF)).GET());
		String prefix = AuthCookies.CSRF_COOKIE_NAME + "=";
		return response.headers().allValues("Set-Cookie").stream()
				.filter(setCookie -> setCookie.startsWith(prefix))
				.map(setCookie -> setCookie.split(";", 2)[0].substring(prefix.length()))
				.findFirst()
				.orElseThrow(() -> new AssertionError("precondition, no CSRF cookie from " + CSRF
						+ ", status " + response.statusCode()));
	}

	private HttpResponse<String> send(HttpRequest.Builder request) throws IOException, InterruptedException {
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
		}
	}

	private URI uri(String path) {
		return URI.create("http://localhost:" + port + path);
	}

	/**
	 * A fixed witness: a marker followed by letters and digits only, so that a
	 * parser reads it as one token. The fragment is searched too, since a
	 * message may quote only a part of it. The suffixes keep a mixed case on
	 * purpose: the Content-Type witness proves that the search sees a value
	 * the framework lowercased.
	 */
	private record Witness(String marker, String suffix) {

		String value() {
			return marker + suffix;
		}

		String fragment() {
			return suffix.substring(2, 8);
		}

		/** Masks whatever the case, as the search ignores it; the witnesses are ASCII. */
		String mask(String text) {
			return text.replaceAll("(?i)" + Pattern.quote(marker), "<marker>")
					.replaceAll("(?i)" + Pattern.quote(fragment()), "<fragment>");
		}

		String maskAll(List<String> lines, String searched) {
			return lines.stream()
					.filter(line -> containsIgnoringCase(line, searched))
					.map(this::mask)
					.collect(Collectors.joining(System.lineSeparator(), System.lineSeparator(), ""));
		}
	}
}
