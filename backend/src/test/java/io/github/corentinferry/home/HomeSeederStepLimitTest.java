package io.github.corentinferry.home;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.event.ApplicationFailedEvent;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationListener;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * R6 of slice 11d2: an initial content with 21 steps stops a whole startup,
 * saves nothing, and none of the refused titles is written.
 *
 * <p>The witness is in every title. It is searched whole, by marker and by a
 * fragment, ignoring case, and failure messages mask it.
 */
@ExtendWith(OutputCaptureExtension.class)
class HomeSeederStepLimitTest {

	private static final String MARKER = "Rq11d2Step";
	private static final String FRAGMENT = "M6rK3";
	private static final String WITNESS = MARKER + "-" + FRAGMENT + "z";
	private static final Pattern SECRETS = Pattern.compile(
			Pattern.quote(WITNESS) + "|" + Pattern.quote(MARKER) + "|" + Pattern.quote(FRAGMENT),
			Pattern.CASE_INSENSITIVE);

	@TempDir
	private Path directory;

	// The exact message is the cause of the refusal; any other exception would
	// show its whole chain instead.
	@Test
	void refusesToStart() throws IOException {
		SeedStartup database = new SeedStartup("home-seeder-step-limit-refusal");

		String outcome = database.start(SeedStartup.FILLING, contentWithTwentyOneSteps());

		assertEquals("initial home content: steps: limit_reached, rows [0, 0, 0, 0]",
				masked(outcome) + ", " + database.rows());
	}

	// Spring Boot writes the exception that stops a startup, with its stack
	// trace: the last part proves that the searched output holds that text.
	@Test
	void refusalLeaksNothing(CapturedOutput output) throws IOException {
		AtomicReference<Throwable> failure = new AtomicReference<>();
		ApplicationListener<ApplicationFailedEvent> listener = event -> failure.set(event.getException());

		String outcome = new SeedStartup("home-seeder-step-limit-leak").start(
				context -> context.addApplicationListener(listener), SeedStartup.FILLING, contentWithTwentyOneSteps());

		String logged = output.getAll();
		assertEquals("initial home content: steps: limit_reached | exception caught: true"
				+ " | in the exception: false | in the output: false | refusal in the output: true",
				masked(outcome) + " | exception caught: " + (failure.get() != null)
						+ " | in the exception: " + holdsWitness(stackTraceOf(failure.get()))
						+ " | in the output: " + holdsWitness(logged)
						+ " | refusal in the output: " + (logged.contains("Application run failed")
								&& logged.contains("initial home content: steps: limit_reached")));
	}

	private String contentWithTwentyOneSteps() throws IOException {
		Path file = Files.write(directory.resolve("content.json"),
				SeedJson.edited(SeedSteps.sized(WITNESS, 21)).getContentAsByteArray());
		return "--portfolio.home.seed.location=" + file.toUri();
	}

	/** The message, the frames, every cause and every suppressed exception, or nothing. */
	private static String stackTraceOf(Throwable throwable) {
		StringWriter trace = new StringWriter();
		if (throwable != null) {
			throwable.printStackTrace(new PrintWriter(trace, true));
		}
		return trace.toString();
	}

	private static boolean holdsWitness(String text) {
		return SECRETS.matcher(text).find();
	}

	private static String masked(String text) {
		return SECRETS.matcher(text).replaceAll("<witness>");
	}

}
