package io.github.corentinferry.controller;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.regex.Pattern;

import io.github.corentinferry.config.ProductionContext;
import io.github.corentinferry.home.Availability;
import io.github.corentinferry.home.BubbleGroup;
import io.github.corentinferry.home.HomeBubble;
import io.github.corentinferry.home.HomeBubbleRepository;
import io.github.corentinferry.home.HomeHobby;
import io.github.corentinferry.home.HomeHobbyRepository;
import io.github.corentinferry.home.HomeProfile;
import io.github.corentinferry.home.HomeProfileRepository;
import io.github.corentinferry.home.HomeStep;
import io.github.corentinferry.home.HomeStepRepository;
import io.github.corentinferry.home.ProfileStatus;
import io.github.corentinferry.home.StepType;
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
import testsupport.HomeTables;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R18 (slice 11c): serving the home content writes none of it to the output,
 * and the 503 answer holds none of it. The application runs with its
 * production configuration and is called over real HTTP, so the whole path,
 * Tomcat included, is the one of production.
 *
 * <p>The witness is fixed and starts every text of the content; it is searched
 * whole, by marker and by a fragment, ignoring case. The status and the
 * presence of the witness in the body are one assertion: the served body must
 * hold the witness (positive control, lesson 9), the 503 body must not. No
 * MockMvc matcher is used, since a failing one prints the body unmasked;
 * every failure message here is masked.
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeEndpointLeakTest {

	private static final String MARKER = "rq11chome";
	private static final String FRAGMENT = "P2wZ7";
	private static final String WITNESS = MARKER + "-" + FRAGMENT + "z";
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	private static ConfigurableApplicationContext context;

	@BeforeAll
	static void startWithProductionConfiguration() {
		context = ProductionContext.start("home-endpoint-leak");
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

	@Test
	void servedContentIsNeverLogged(CapturedOutput output) throws Exception {
		saveProfileWithWitness();
		saveListsWithWitness();

		HttpResponse<String> response = getHome();
		assertEquals("200, witness in the body: true",
				response.statusCode() + ", witness in the body: " + response.body().contains(WITNESS));

		List<String> leaking = leakingLines(output);
		assertTrue(leaking.isEmpty(), () -> "the output holds a part of the witness: " + leaking);
	}

	@Test
	void unavailableAnswerHoldsNoContent(CapturedOutput output) throws Exception {
		saveListsWithWitness();

		HttpResponse<String> response = getHome();
		assertEquals("503, witness in the body: false",
				response.statusCode() + ", witness in the body: " + SECRETS.matcher(response.body()).find());

		List<String> leaking = leakingLines(output);
		assertTrue(leaking.isEmpty(), () -> "the output holds a part of the witness: " + leaking);
	}

	private static HttpResponse<String> getHome() throws IOException, InterruptedException {
		int port = ((WebServerApplicationContext) context).getWebServer().getPort();
		try (HttpClient client = HttpClient.newHttpClient()) {
			return client.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/home")).GET().build(),
					HttpResponse.BodyHandlers.ofString());
		}
	}

	private static void saveProfileWithWitness() {
		context.getBean(HomeProfileRepository.class).save(new HomeProfile(WITNESS + " name", ProfileStatus.SEEKING_JOB,
				Availability.AVAILABLE_NOW, WITNESS + " note", WITNESS + " location", WITNESS + " title",
				WITNESS + " presentation\nSecond line", WITNESS + "@example.com",
				"https://www.linkedin.com/in/" + WITNESS, "https://github.com/" + WITNESS, "/" + WITNESS + ".pdf",
				WITNESS + " rhythm"));
	}

	private static void saveListsWithWitness() {
		context.getBean(HomeBubbleRepository.class).save(new HomeBubble(BubbleGroup.LANGUAGE, WITNESS + " label", 0));
		context.getBean(HomeStepRepository.class).save(new HomeStep(StepType.EDUCATION, WITNESS + " step",
				WITNESS + " place", WITNESS + " detail", 2022, 10, 2023, 6, 0));
		context.getBean(HomeHobbyRepository.class).save(new HomeHobby(WITNESS + " hobby", WITNESS + " description",
				0));
	}

	private static List<String> leakingLines(CapturedOutput output) {
		return output.getAll().lines().filter(line -> SECRETS.matcher(line).find())
				.map(HomeEndpointLeakTest::masked).toList();
	}

	private static String masked(String text) {
		return SECRETS.matcher(String.valueOf(text)).replaceAll("<witness>");
	}

}
