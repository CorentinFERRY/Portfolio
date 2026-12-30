package io.github.corentinferry.home;

import java.util.List;
import java.util.Map;

/**
 * The JSON shape of the initial home content, before any content rule. A
 * record component is null when its field is absent: {@link HomeSeedReader}
 * and the entities decide which ones are required.
 */
record HomeSeedFile(Profile profile, Map<BubbleGroup, List<String>> bubbles, List<Step> steps,
		List<Hobby> mainHobbies) {

	record Profile(String fullName, ProfileStatus status, Availability availability, String availabilityNote,
			String location, String title, String presentation, String email, String linkedin, String githubUrl,
			String cvLink, String workRhythm) {
	}

	record Step(StepType type, String title, String place, String detail, Integer startYear, Integer startMonth,
			Integer endYear, Integer endMonth) {
	}

	record Hobby(String title, String description) {
	}

}
