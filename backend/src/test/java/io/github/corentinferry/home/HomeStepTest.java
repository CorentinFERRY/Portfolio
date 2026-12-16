package io.github.corentinferry.home;

import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * R54 to R68: the constructor sends every value through its
 * rule, under its own field name, and keeps the normalized texts. Each test
 * holds one decisive assertion; a refusal is compared as the pair of field
 * and rule code, both written out.
 */
class HomeStepTest {

	private static final String SMILE = "😀";

	/** The text fields, with their limit in code points written out. */
	enum TextField {

		TITLE("step.title", 120, (fields, value) -> fields.title = value, HomeStep::title),
		PLACE("step.place", 120, (fields, value) -> fields.place = value, HomeStep::place),
		DETAIL("step.detail", 1000, (fields, value) -> fields.detail = value, HomeStep::detail);

		final String field;
		final int max;
		final BiConsumer<StepFields, String> setter;
		final Function<HomeStep, String> getter;

		TextField(String field, int max, BiConsumer<StepFields, String> setter, Function<HomeStep, String> getter) {
			this.field = field;
			this.max = max;
			this.setter = setter;
			this.getter = getter;
		}

		StepFields validWith(String value) {
			return StepFields.valid().with(fields -> setter.accept(fields, value));
		}

	}

	/** The four numbers of the dates. */
	enum DateField {

		START_YEAR("step.startYear", (fields, value) -> fields.startYear = value),
		START_MONTH("step.startMonth", (fields, value) -> fields.startMonth = value),
		END_YEAR("step.endYear", (fields, value) -> fields.endYear = value),
		END_MONTH("step.endMonth", (fields, value) -> fields.endMonth = value);

		final String field;
		final BiConsumer<StepFields, Integer> setter;

		DateField(String field, BiConsumer<StepFields, Integer> setter) {
			this.field = field;
			this.setter = setter;
		}

		StepFields validWith(Integer value) {
			return StepFields.valid().with(fields -> setter.accept(fields, value));
		}

	}

	@Test
	void rejectsMissingType() {
		assertEquals(List.of("step.type", "missing"), outcomeOf(StepFields.valid().with(fields -> fields.type = null)));
	}

	@Test
	void rejectsMissingTitle() {
		assertEquals(List.of("step.title", "missing"), outcomeOf(TextField.TITLE.validWith(null)));
	}

	@Test
	void rejectsBlankTitle() {
		assertEquals(List.of("step.title", "blank"), outcomeOf(TextField.TITLE.validWith("   ")));
	}

	@Test
	void rejectsLineBreakInTitle() {
		assertEquals(List.of("step.title", "line_break"), outcomeOf(TextField.TITLE.validWith("a\nb")));
	}

	@Test
	void keepsAbsentPlace() {
		assertNull(accepted(TextField.PLACE.validWith(null)).place());
	}

	@Test
	void rejectsBlankPlace() {
		assertEquals(List.of("step.place", "blank"), outcomeOf(TextField.PLACE.validWith("")));
	}

	@Test
	void rejectsLineBreakInPlace() {
		assertEquals(List.of("step.place", "line_break"), outcomeOf(TextField.PLACE.validWith("a\nb")));
	}

	@Test
	void keepsAbsentDetail() {
		assertNull(accepted(TextField.DETAIL.validWith(null)).detail());
	}

	@Test
	void rejectsBlankDetail() {
		assertEquals(List.of("step.detail", "blank"), outcomeOf(TextField.DETAIL.validWith("")));
	}

	@Test
	void keepsLineBreaksInDetail() {
		assertEquals("a\nb", accepted(TextField.DETAIL.validWith("a\r\nb")).detail());
	}

	// One emoji is one code point and two UTF-16 units: a length counted in
	// char would refuse it.
	@ParameterizedTest(name = "{0}")
	@EnumSource(TextField.class)
	void acceptsMaxCodePoints(TextField text) {
		String longest = SMILE.repeat(text.max);

		assertEquals(longest, text.getter.apply(accepted(text.validWith(longest))));
	}

	@ParameterizedTest(name = "{0}")
	@EnumSource(TextField.class)
	void rejectsOneCodePointOverMax(TextField text) {
		assertEquals(List.of(text.field, "too_long"), outcomeOf(text.validWith("a".repeat(text.max + 1))));
	}

	// The raw value has spaces at both edges and a decomposed e acute.
	@ParameterizedTest(name = "{0}")
	@EnumSource(TextField.class)
	void storesNormalizedText(TextField text) {
		assertEquals("Université", text.getter.apply(accepted(text.validWith("  Université  "))));
	}

	@Test
	void rejectsMissingStartYear() {
		assertEquals(List.of("step.startYear", "missing"), outcomeOf(DateField.START_YEAR.validWith(null)));
	}

	// 2100 is also R66: a date in the future is accepted, no clock is read.
	@ParameterizedTest(name = "{0}")
	@ValueSource(ints = { 1950, 2100 })
	void acceptsYearBounds(int year) {
		assertEquals(Arrays.asList(year, null, year, null),
				datesOf(accepted(StepFields.valid().withDates(year, null, year, null))));
	}

	@ParameterizedTest(name = "{0} {1}")
	@CsvSource({ "START_YEAR, 1949", "START_YEAR, 2101", "END_YEAR, 1949", "END_YEAR, 2101" })
	void rejectsYearOutOfRange(DateField date, int year) {
		assertEquals(List.of(date.field, "out_of_range"), outcomeOf(date.validWith(year)));
	}

	@ParameterizedTest(name = "from month {0} to month {1}")
	@CsvSource({ "1, 6", "12, 6", "5, 1", "5, 12" })
	void acceptsMonthBounds(int startMonth, int endMonth) {
		assertEquals(Arrays.asList(2018, startMonth, 2019, endMonth),
				datesOf(accepted(StepFields.valid().withDates(2018, startMonth, 2019, endMonth))));
	}

	@ParameterizedTest(name = "{0} {1}")
	@CsvSource({ "START_MONTH, 0", "START_MONTH, 13", "END_MONTH, 0", "END_MONTH, 13" })
	void rejectsMonthOutOfRange(DateField date, int month) {
		assertEquals(List.of(date.field, "out_of_range"), outcomeOf(date.validWith(month)));
	}

	// An empty CSV column is null: no start month, no end month, then ongoing.
	@ParameterizedTest(name = "{0}-{1} to {2}-{3}")
	@CsvSource({ "2018, , 2019, 6", "2018, 5, 2019, ", "2018, 5, , " })
	void keepsAbsentDates(Integer startYear, Integer startMonth, Integer endYear, Integer endMonth) {
		assertEquals(Arrays.asList(startYear, startMonth, endYear, endMonth),
				datesOf(accepted(StepFields.valid().withDates(startYear, startMonth, endYear, endMonth))));
	}

	@Test
	void rejectsEndMonthWithoutYear() {
		assertEquals(List.of("step.endYear", "missing"), outcomeOf(DateField.END_YEAR.validWith(null)));
	}

	@Test
	void acceptsPositionZero() {
		assertEquals(0, accepted(StepFields.valid().with(fields -> fields.position = 0)).position());
	}

	@Test
	void rejectsNegativePosition() {
		assertEquals(List.of("step.position", "out_of_range"),
				outcomeOf(StepFields.valid().with(fields -> fields.position = -1)));
	}

	// The years decide alone when they differ or when a month is absent; the
	// refused field is the one that decides.
	@ParameterizedTest(name = "{0}-{1} to {2}-{3}")
	@CsvSource({ "2019, , 2018, , step.endYear", "2018, 1, 2017, 12, step.endYear", "2019, 5, 2018, , step.endYear",
			"2019, , 2018, 5, step.endYear", "2018, 5, 2018, 4, step.endMonth" })
	void rejectsEndBeforeStart(Integer startYear, Integer startMonth, Integer endYear, Integer endMonth, String field) {
		assertEquals(List.of(field, "end_before_start"),
				outcomeOf(StepFields.valid().withDates(startYear, startMonth, endYear, endMonth)));
	}

	// Equal dates, then one absent month in the same year, then a month that
	// is smaller but in a later year.
	@ParameterizedTest(name = "{0}-{1} to {2}-{3}")
	@CsvSource({ "2018, , 2018, ", "2018, 5, 2018, 5", "2018, , 2018, 5", "2018, 5, 2018, ", "2018, 12, 2019, 1" })
	void acceptsEndNotBeforeStart(Integer startYear, Integer startMonth, Integer endYear, Integer endMonth) {
		assertEquals(Arrays.asList(startYear, startMonth, endYear, endMonth),
				datesOf(accepted(StepFields.valid().withDates(startYear, startMonth, endYear, endMonth))));
	}

	private static List<Integer> datesOf(HomeStep step) {
		return Arrays.asList(step.startYear(), step.startMonth(), step.endYear(), step.endMonth());
	}

	private static HomeStep accepted(StepFields fields) {
		try {
			return fields.build();
		}
		catch (RuntimeException refused) {
			return fail("expected the step to be accepted, got " + FailureChains.causeChain(refused));
		}
	}

	/** The field and rule code of the violation, or a marker when nothing was thrown. */
	private static List<String> outcomeOf(StepFields fields) {
		try {
			fields.build();
		}
		catch (ContentRuleViolation violation) {
			return List.of(violation.field(), violation.rule().code());
		}
		catch (RuntimeException other) {
			return fail("expected a ContentRuleViolation, got " + FailureChains.causeChain(other));
		}
		return List.of("nothing thrown");
	}

}
