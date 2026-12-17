package io.github.corentinferry.home;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import static io.github.corentinferry.home.SeedJson.removing;
import static io.github.corentinferry.home.SeedJson.replacing;
import static io.github.corentinferry.home.SeedJson.replacingRange;
import static io.github.corentinferry.home.SeedJson.truncatedAfter;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Named.named;
import static org.junit.jupiter.params.provider.Arguments.arguments;

/**
 * R99 to R108: the reader takes every field of the fake content to its place,
 * and refuses anything else than the exact expected shape. Each refusal edits
 * the valid file in one place. The line of a JSON error is checked, and its
 * column only as a positive number, shown here as {@code <n>}.
 */
class HomeSeedReaderTest {

	private final HomeSeedReader reader = new HomeSeedReader();

	@Test
	void readsEveryProfileField() {
		HomeProfile profile = accepted(UnaryOperator.identity()).profile();

		assertEquals(
				List.of(ProfileStatus.EMPLOYED, Availability.AVAILABLE_LATER, "Fake availability note", "Fake location",
						"Fake title é", "Fake first line\nFake second line", "fake@example.com",
						"https://www.linkedin.com/in/fake", "/fake-cv.pdf", "Fake work rhythm"),
				Arrays.asList(profile.status(), profile.availability(), profile.availabilityNote(), profile.location(),
						profile.title(), profile.presentation(), profile.email(), profile.linkedin(), profile.cvLink(),
						profile.workRhythm()));
	}

	@Test
	void readsEveryStepField() {
		HomeStep step = accepted(UnaryOperator.identity()).steps().get(0);

		assertEquals(List.of(StepType.EDUCATION, "Fake step A", "Fake place A", "Fake detail A", 2001, 2, 2003, 4),
				Arrays.asList(step.type(), step.title(), step.place(), step.detail(), step.startYear(), step.startMonth(),
						step.endYear(), step.endMonth()));
	}

	@Test
	void readsStepTypes() {
		List<HomeStep> steps = accepted(UnaryOperator.identity()).steps();

		assertEquals(List.of(StepType.EDUCATION, StepType.EXPERIENCE), steps.stream().map(HomeStep::type).toList());
	}

	@Test
	void readsEveryHobbyField() {
		HomeHobby hobby = accepted(UnaryOperator.identity()).hobbies().get(0);

		assertEquals(List.of("Fake hobby B", "Fake hobby description B"),
				Arrays.asList(hobby.title(), hobby.description()));
	}

	@Test
	void numbersBubblesWithinTheirGroup() {
		List<HomeBubble> bubbles = accepted(UnaryOperator.identity()).bubbles();

		assertEquals(
				List.of("QUALITY 0 Fake quality A", "QUALITY 1 Fake quality B", "LANGUAGE 0 Fake language B",
						"LANGUAGE 1 Fake language A", "FRAMEWORK 0 Fake framework", "TOOL 0 Fake tool A",
						"TOOL 1 Fake tool B", "TOOL 2 Fake tool C", "OTHER_HOBBY 0 Fake other hobby"),
				bubbles.stream().map(bubble -> bubble.group() + " " + bubble.position() + " " + bubble.label()).toList());
	}

	@Test
	void numbersStepsInOrder() {
		List<HomeStep> steps = accepted(UnaryOperator.identity()).steps();

		assertEquals(List.of("0 Fake step A", "1 Fake step B"),
				steps.stream().map(step -> step.position() + " " + step.title()).toList());
	}

	@Test
	void numbersHobbiesInOrder() {
		List<HomeHobby> hobbies = accepted(UnaryOperator.identity()).hobbies();

		assertEquals(List.of("0 Fake hobby B", "1 Fake hobby A"),
				hobbies.stream().map(hobby -> hobby.position() + " " + hobby.title()).toList());
	}

	@Test
	void keepsAbsentProfileOptionals() {
		UnaryOperator<String> withoutOptionals = json -> removing("\"availabilityNote\": \"Fake availability note\",")
				.andThen(removing("\"linkedin\": \"https://www.linkedin.com/in/fake\","))
				.andThen(removing("\"cvLink\": \"/fake-cv.pdf\","))
				.andThen(replacing("\"fake@example.com\",", "\"fake@example.com\""))
				.andThen(removing("\"workRhythm\": \"Fake work rhythm\""))
				.apply(json);
		HomeProfile profile = accepted(withoutOptionals).profile();

		assertEquals(Arrays.asList(null, null, null, null),
				Arrays.asList(profile.availabilityNote(), profile.linkedin(), profile.cvLink(), profile.workRhythm()));
	}

	@Test
	void keepsAbsentStepOptionals() {
		HomeStep step = accepted(UnaryOperator.identity()).steps().get(1);

		assertEquals(Arrays.asList(null, null, null, null, null),
				Arrays.asList(step.place(), step.detail(), step.startMonth(), step.endYear(), step.endMonth()));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("nullOptionals")
	void readsNullOptionalAsAbsent(UnaryOperator<String> edit, Function<HomeContent, Object> field) {
		assertNull(field.apply(accepted(edit)));
	}

	static Stream<Arguments> nullOptionals() {
		return Stream.of(
				nullOptional("cvLink", replacing("\"/fake-cv.pdf\"", "null"), content -> content.profile().cvLink()),
				nullOptional("place", replacing("\"Fake place A\"", "null"), content -> content.steps().get(0).place()),
				nullOptional("startMonth", replacing("\"startMonth\": 2", "\"startMonth\": null"),
						content -> content.steps().get(0).startMonth()));
	}

	private static Arguments nullOptional(String name, UnaryOperator<String> edit, Function<HomeContent, Object> field) {
		return arguments(named(name, edit), field);
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("emptyLists")
	void acceptsEmptyList(UnaryOperator<String> edit, List<Integer> sizes) {
		HomeContent content = accepted(edit);

		assertEquals(sizes, List.of(content.bubbles().size(), content.steps().size(), content.hobbies().size()),
				"number of bubbles, steps and hobbies");
	}

	static Stream<Arguments> emptyLists() {
		return Stream.of(
				arguments(named("bubble group", replacing("\"Fake tool A\", \"Fake tool B\", \"Fake tool C\"", "")),
						List.of(6, 2, 2)),
				arguments(named("steps", replacingRange("\"steps\": [", "],\n  \"mainHobbies\": [", "\"steps\": [")),
						List.of(9, 0, 2)),
				arguments(named("main hobbies", replacingRange("\"mainHobbies\": [", "]\n}", "\"mainHobbies\": [")),
						List.of(9, 2, 0)));
	}

	/**
	 * The line is the one of the closing brace: Jackson sets the unknown fields
	 * of a record aside, and refuses them once the whole object is read.
	 */
	@ParameterizedTest(name = "{0}")
	@MethodSource("unknownFields")
	void rejectsUnknownField(UnaryOperator<String> edit, String message) {
		assertEquals(message, outcome(edit));
	}

	static Stream<Arguments> unknownFields() {
		return Stream.of(
				refusal("root", replacing("\"profile\": {", "\"fake\": 1, \"profile\": {"), unreadableAtLine(48)),
				refusal("profile", replacing("\"status\":", "\"fake\": 1, \"status\":"), unreadableAtLine(13)),
				refusal("step", replacing("\"title\": \"Fake step A\"", "\"fake\": 1, \"title\": \"Fake step A\""),
						unreadableAtLine(31)),
				refusal("hobby", replacing("\"title\": \"Fake hobby B\"", "\"fake\": 1, \"title\": \"Fake hobby B\""),
						unreadableAtLine(42)));
	}

	@Test
	void rejectsUnknownGroup() {
		assertEquals(unreadableAtLine(15), outcome(replacing("\"QUALITY\":", "\"FAKE\": [], \"QUALITY\":")));
	}

	/** The five real groups stay in place, so that only the added key can be refused. */
	@ParameterizedTest(name = "{0}")
	@MethodSource("convertedGroupKeys")
	void rejectsGroupKeyConversion(UnaryOperator<String> edit, String message) {
		assertEquals(message, outcome(edit));
	}

	static Stream<Arguments> convertedGroupKeys() {
		return Stream.of(
				refusal("lower case key", replacing("\"TOOL\":", "\"tool\": [], \"TOOL\":"), unreadableAtLine(18)),
				refusal("index as a key", replacing("\"QUALITY\":", "\"0\": [], \"QUALITY\":"), unreadableAtLine(15)));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("duplicateKeys")
	void rejectsDuplicateKey(UnaryOperator<String> edit, String message) {
		assertEquals(message, outcome(edit));
	}

	static Stream<Arguments> duplicateKeys() {
		return Stream.of(
				refusal("section", replacing("\"mainHobbies\": [", "\"steps\": [], \"mainHobbies\": ["),
						unreadableAtLine(38)),
				refusal("profile field", replacing("\"location\":", "\"location\": \"Fake other\", \"location\":"),
						unreadableAtLine(6)),
				refusal("bubble group", replacing("\"FRAMEWORK\":", "\"FRAMEWORK\": [], \"FRAMEWORK\":"),
						unreadableAtLine(17)));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("conversions")
	void rejectsConversion(UnaryOperator<String> edit, String message) {
		assertEquals(message, outcome(edit));
	}

	static Stream<Arguments> conversions() {
		return Stream.of(
				refusal("digits in a text for an integer", replacing("\"startMonth\": 2", "\"startMonth\": \"2\""),
						unreadableAtLine(28)),
				refusal("empty text for an integer", replacing("\"startMonth\": 2", "\"startMonth\": \"\""),
						unreadableAtLine(28)),
				refusal("text for an integer", replacing("\"startMonth\": 2", "\"startMonth\": \"fake\""),
						unreadableAtLine(28)),
				refusal("decimal for an integer", replacing("\"endYear\": 2003", "\"endYear\": 2003.5"),
						unreadableAtLine(29)),
				refusal("number for a code", replacing("\"EDUCATION\"", "0"), unreadableAtLine(23)),
				refusal("integer for a text", replacing("\"Fake place A\"", "42"), unreadableAtLine(25)),
				refusal("decimal for a text", replacing("\"Fake place A\"", "4.2"), unreadableAtLine(25)),
				refusal("boolean for a text", replacing("\"Fake place A\"", "true"), unreadableAtLine(25)));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("wrongShapes")
	void rejectsWrongShape(UnaryOperator<String> edit, String message) {
		assertEquals(message, outcome(edit));
	}

	static Stream<Arguments> wrongShapes() {
		return Stream.of(
				refusal("unknown code", replacing("\"EDUCATION\"", "\"FAKE\""), unreadableAtLine(23)),
				refusal("lower case code", replacing("\"EDUCATION\"", "\"education\""), unreadableAtLine(23)),
				refusal("text for a list", replacing("[\"Fake framework\"]", "\"Fake framework\""),
						unreadableAtLine(17)),
				refusal("list for a text", replacing("\"Fake place A\"", "[\"Fake place A\"]"), unreadableAtLine(25)));
	}

	@Test
	void rejectsTruncatedDocument() {
		assertEquals(unreadableAtLine(21), outcome(truncatedAfter("\"steps\": [")));
	}

	@Test
	void rejectsTrailingText() {
		assertEquals(unreadableAtLine(49), outcome(json -> json + "fake"));
	}

	/** Jackson 3.1.5 reports column 0 for an empty file. */
	@Test
	void rejectsEmptyFile() {
		assertEquals("initial home content: unreadable JSON at line 1, column 0", outcome(json -> ""));
	}

	/** As saved by an editor in Latin-1 or Windows-1252: the accent of the title is then not valid UTF-8. */
	@Test
	void rejectsWrongEncoding() throws IOException {
		String json = SeedJson.edited(UnaryOperator.identity()).getContentAsString(StandardCharsets.UTF_8);

		assertEquals(unreadableAtLine(7), outcome(new ByteArrayResource(json.getBytes(StandardCharsets.ISO_8859_1))));
	}

	@Test
	void rejectsNullDocument() {
		assertEquals("initial home content: document: missing", outcome(json -> "null"));
	}

	@Test
	void rejectsMissingFile() {
		assertEquals("initial home content: cannot be read", outcome(new ClassPathResource("home/absent.json")));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("missingSections")
	void rejectsMissingSection(UnaryOperator<String> edit, String message) {
		assertEquals(message, outcome(edit));
	}

	static Stream<Arguments> missingSections() {
		return Stream.of(
				refusal("profile", replacingRange("\"profile\": {", "\"bubbles\": {", ""),
						"initial home content: profile: missing"),
				refusal("bubbles", replacingRange("\"bubbles\": {", "\"steps\": [", ""),
						"initial home content: bubbles: missing"),
				refusal("steps", replacingRange("\"steps\": [", "\"mainHobbies\": [", ""),
						"initial home content: steps: missing"),
				refusal("main hobbies", replacingRange("],\n  \"mainHobbies\": [", "]\n}", ""),
						"initial home content: mainHobbies: missing"));
	}

	@Test
	void rejectsNullSection() {
		assertEquals("initial home content: profile: missing",
				outcome(replacingRange("\"profile\": {", "\"bubbles\": {", "\"profile\": null, ")));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("missingGroups")
	void rejectsMissingGroup(UnaryOperator<String> edit, String message) {
		assertEquals(message, outcome(edit));
	}

	static Stream<Arguments> missingGroups() {
		return Stream.of(
				refusal("QUALITY", removing("\"QUALITY\": [\"Fake quality A\", \"Fake quality B\"],"),
						"initial home content: bubbles.QUALITY: missing"),
				refusal("LANGUAGE", removing("\"LANGUAGE\": [\"Fake language B\", \"Fake language A\"],"),
						"initial home content: bubbles.LANGUAGE: missing"),
				refusal("FRAMEWORK", removing("\"FRAMEWORK\": [\"Fake framework\"],"),
						"initial home content: bubbles.FRAMEWORK: missing"),
				refusal("TOOL", removing("\"TOOL\": [\"Fake tool A\", \"Fake tool B\", \"Fake tool C\"],"),
						"initial home content: bubbles.TOOL: missing"),
				refusal("OTHER_HOBBY", removing(",\n    \"OTHER_HOBBY\": [\"Fake other hobby\"]"),
						"initial home content: bubbles.OTHER_HOBBY: missing"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("nullElements")
	void rejectsNullElement(UnaryOperator<String> edit, String message) {
		assertEquals(message, outcome(edit));
	}

	static Stream<Arguments> nullElements() {
		return Stream.of(
				refusal("bubble", replacing("\"Fake tool B\"", "null"),
						"initial home content: bubbles.TOOL[1]: bubble.label: missing"),
				refusal("step",
						replacingRange("{\n      \"type\": \"EXPERIENCE\"", "],\n  \"mainHobbies\": [", "null"),
						"initial home content: steps[1]: missing"),
				refusal("hobby", replacingRange("{\n      \"title\": \"Fake hobby A\"", "]\n}", "null"),
						"initial home content: mainHobbies[1]: missing"));
	}

	@ParameterizedTest(name = "{0}")
	@MethodSource("brokenRules")
	void rejectsBrokenRule(UnaryOperator<String> edit, String message) {
		assertEquals(message, outcome(edit));
	}

	static Stream<Arguments> brokenRules() {
		return Stream.of(
				refusal("profile e-mail", replacing("\"fake@example.com\"", "\"fake\""),
						"initial home content: profile: profile.email: email"),
				refusal("blank bubble", replacing("\"Fake tool B\"", "\" \""),
						"initial home content: bubbles.TOOL[1]: bubble.label: blank"),
				refusal("step year", replacing("\"startYear\": 2005", "\"startYear\": 1949"),
						"initial home content: steps[1]: step.startYear: out_of_range"),
				refusal("blank hobby description", replacing("\"Fake hobby description A\"", "\" \""),
						"initial home content: mainHobbies[1]: hobby.description: blank"),
				refusal("absent step title", removing("\"title\": \"Fake step A\","),
						"initial home content: steps[0]: step.title: missing"));
	}

	/** An explicit null means absent, an empty text does not: it stays a text, and the rule refuses it. */
	@Test
	void rejectsEmptyTextInOptionalField() {
		assertEquals("initial home content: steps[0]: step.place: blank", outcome(replacing("\"Fake place A\"", "\"\"")));
	}

	@Test
	void rejectsDuplicateBubble() {
		assertEquals("initial home content: bubbles: bubble.label: duplicate",
				outcome(replacing("\"Fake tool C\"", "\"fake TOOL a\"")));
	}

	private static Arguments refusal(String name, UnaryOperator<String> edit, String message) {
		return arguments(named(name, edit), message);
	}

	private static String unreadableAtLine(int line) {
		return "initial home content: unreadable JSON at line " + line + ", column <n>";
	}

	private HomeContent accepted(UnaryOperator<String> edit) {
		Resource file = SeedJson.edited(edit);
		try {
			return reader.read(file);
		}
		catch (RuntimeException refused) {
			return fail("expected the content to be accepted, got " + FailureChains.causeChain(refused));
		}
	}

	private String outcome(UnaryOperator<String> edit) {
		return outcome(SeedJson.edited(edit));
	}

	/** The message of the refusal, or what happened instead. */
	private String outcome(Resource file) {
		try {
			reader.read(file);
		}
		catch (HomeSeedException refused) {
			return String.valueOf(refused.getMessage()).replaceAll("column [1-9][0-9]*$", "column <n>");
		}
		catch (RuntimeException other) {
			return FailureChains.causeChain(other);
		}
		return "accepted";
	}

}
