package io.github.corentinferry.controller;

import io.github.corentinferry.home.StepType;

/**
 * A step of the timeline, as the admin dashboard sends it. No position: the
 * server decides it. A component left out or {@code null} is absent: accepted
 * for an optional value, refused by the content rules for a required one. The
 * rules also normalise every text.
 */
@StrictJsonBody
public record AdminStepRequest(StepType type, String title, String place, String detail, Integer startYear,
		Integer startMonth, Integer endYear, Integer endMonth) {
}
