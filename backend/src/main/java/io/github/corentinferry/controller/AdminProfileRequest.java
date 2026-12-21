package io.github.corentinferry.controller;

import io.github.corentinferry.home.Availability;
import io.github.corentinferry.home.ProfileStatus;

/**
 * The whole profile, as the admin dashboard sends it to replace the stored
 * one. Its keys are those of the public profile. A component left out or
 * {@code null} is absent: an optional value is then cleared, a required one
 * refused by the content rules, which also normalise every text.
 */
@StrictJsonBody
public record AdminProfileRequest(String fullName, ProfileStatus status, Availability availability,
		String availabilityNote, String location, String title, String presentation, String email, String linkedin,
		String githubUrl, String cvLink, String workRhythm) {
}
