package io.github.corentinferry.home;

import java.util.List;

/** The whole content of the home page, already checked and ready to be saved. */
public record HomeContent(HomeProfile profile, List<HomeBubble> bubbles, List<HomeStep> steps,
		List<HomeHobby> hobbies) {
}
