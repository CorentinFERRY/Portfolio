package io.github.corentinferry.home;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A step of the home page timeline, education or experience. The texts go
 * through {@link ContentRules} in the constructor, so an instance always
 * holds the normalized form.
 *
 * <p>A date is a year and, when it is known, a month. An ongoing step has no
 * end year. A date in the future is accepted, such as the planned end of a
 * contract, so no rule depends on the clock. The position may repeat; the id
 * then decides.
 */
@Entity
@Table(name = "home_step")
public class HomeStep {

	private static final int MAX_TITLE = 120;
	private static final int MAX_PLACE = 120;
	private static final int MAX_DETAIL = 1000;
	private static final int MIN_YEAR = 1950;
	private static final int MAX_YEAR = 2100;
	private static final int MIN_MONTH = 1;
	private static final int MAX_MONTH = 12;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id")
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(name = "step_type")
	private StepType type;

	@Column(name = "title")
	private String title;

	@Column(name = "place")
	private String place;

	@Column(name = "detail")
	private String detail;

	@Column(name = "start_year")
	private Integer startYear;

	@Column(name = "start_month")
	private Integer startMonth;

	@Column(name = "end_year")
	private Integer endYear;

	@Column(name = "end_month")
	private Integer endMonth;

	@Column(name = "position")
	private int position;

	protected HomeStep() {
	}

	public HomeStep(StepType type, String title, String place, String detail, Integer startYear, Integer startMonth,
			Integer endYear, Integer endMonth, int position) {
		this.type = ContentRules.required("step.type", type);
		this.title = ContentRules.requiredLine("step.title", title, MAX_TITLE);
		this.place = ContentRules.optionalLine("step.place", place, MAX_PLACE);
		this.detail = ContentRules.optionalText("step.detail", detail, MAX_DETAIL);
		this.startYear = inRange("step.startYear", ContentRules.required("step.startYear", startYear), MIN_YEAR, MAX_YEAR);
		this.startMonth = inRange("step.startMonth", startMonth, MIN_MONTH, MAX_MONTH);
		this.endYear = inRange("step.endYear", endYear, MIN_YEAR, MAX_YEAR);
		this.endMonth = inRange("step.endMonth", endMonth, MIN_MONTH, MAX_MONTH);
		if (endYear == null && endMonth != null) {
			throw new ContentRuleViolation("step.endYear", ContentRule.MISSING);
		}
		requireEndNotBeforeStart(startYear, startMonth, endYear, endMonth);
		this.position = inRange("step.position", position, 0, Integer.MAX_VALUE);
	}

	/** Both bounds are included; {@code null} means absent and is returned as is. */
	private static Integer inRange(String field, Integer value, int min, int max) {
		if (value != null && (value < min || value > max)) {
			throw new ContentRuleViolation(field, ContentRule.OUT_OF_RANGE);
		}
		return value;
	}

	/**
	 * An absent month cannot be compared, so the years then decide alone. The
	 * violation names the field that decides.
	 */
	private static void requireEndNotBeforeStart(Integer startYear, Integer startMonth, Integer endYear,
			Integer endMonth) {
		if (endYear == null) {
			return;
		}
		if (endYear < startYear) {
			throw new ContentRuleViolation("step.endYear", ContentRule.END_BEFORE_START);
		}
		if (endYear.equals(startYear) && startMonth != null && endMonth != null && endMonth < startMonth) {
			throw new ContentRuleViolation("step.endMonth", ContentRule.END_BEFORE_START);
		}
	}

	public Long id() {
		return id;
	}

	public StepType type() {
		return type;
	}

	public String title() {
		return title;
	}

	public String place() {
		return place;
	}

	public String detail() {
		return detail;
	}

	public Integer startYear() {
		return startYear;
	}

	public Integer startMonth() {
		return startMonth;
	}

	public Integer endYear() {
		return endYear;
	}

	public Integer endMonth() {
		return endMonth;
	}

	public int position() {
		return position;
	}

}
