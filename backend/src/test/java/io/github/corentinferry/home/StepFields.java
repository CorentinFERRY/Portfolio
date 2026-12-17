package io.github.corentinferry.home;

import java.util.function.Consumer;

/**
 * The arguments of a valid step, each set here explicitly, so that a test
 * changes one field and builds the step.
 */
final class StepFields {

	StepType type = StepType.EDUCATION;
	String title = "Computer science degree";
	String place = "Nantes";
	String detail = "First line\nSecond line";
	Integer startYear = 2018;
	Integer startMonth = 5;
	Integer endYear = 2019;
	Integer endMonth = 6;
	int position = 1;

	static StepFields valid() {
		return new StepFields();
	}

	StepFields with(Consumer<StepFields> change) {
		change.accept(this);
		return this;
	}

	StepFields withDates(Integer startYear, Integer startMonth, Integer endYear, Integer endMonth) {
		this.startYear = startYear;
		this.startMonth = startMonth;
		this.endYear = endYear;
		this.endMonth = endMonth;
		return this;
	}

	HomeStep build() {
		return new HomeStep(type, title, place, detail, startYear, startMonth, endYear, endMonth, position);
	}

}
