package io.github.corentinferry.home;

import java.util.function.Consumer;

/**
 * The arguments of a valid profile, each set here explicitly, so that a test
 * changes one field and builds the profile.
 */
final class ProfileFields {

	ProfileStatus status = ProfileStatus.SEEKING_JOB;
	Availability availability = Availability.AVAILABLE_LATER;
	String availabilityNote = "From September";
	String location = "Nantes";
	String title = "Backend developer";
	String presentation = "First line\nSecond line";
	String email = "someone@example.com";
	String linkedin = "https://www.linkedin.com/in/someone";
	String cvLink = "/cv.pdf";
	String workRhythm = "Two weeks at school, two weeks at work";

	static ProfileFields valid() {
		return new ProfileFields();
	}

	ProfileFields with(Consumer<ProfileFields> change) {
		change.accept(this);
		return this;
	}

	HomeProfile build() {
		return new HomeProfile(status, availability, availabilityNote, location, title, presentation, email, linkedin,
				cvLink, workRhythm);
	}

}
