package io.github.corentinferry.home;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The writes of the home content by the admin. A write needs the profile:
 * without it, the content was never saved in full (ADR 0019), and the write
 * is refused with {@link HomeUnavailableException}.
 */
@Service
public class HomeContentWriteService {

	/** The profile has the fixed id 1, which the schema enforces. */
	private static final int PROFILE_ID = 1;

	private final HomeProfileRepository profiles;

	public HomeContentWriteService(HomeProfileRepository profiles) {
		this.profiles = profiles;
	}

	/**
	 * Replaces every value of the profile, all or nothing. No save: the
	 * profile is managed by the transaction, so its changes are flushed at the
	 * commit; a refused value throws before any of them, and the transaction
	 * rolls back.
	 */
	@Transactional
	public void updateProfile(String fullName, ProfileStatus status, Availability availability,
			String availabilityNote, String location, String title, String presentation, String email, String linkedin,
			String githubUrl, String cvLink, String workRhythm) {
		HomeProfile profile = requireProfile();
		profile.update(fullName, status, availability, availabilityNote, location, title, presentation, email,
				linkedin, githubUrl, cvLink, workRhythm);
	}

	/** Checked before the content rules, so that an absent profile is answered first. */
	private HomeProfile requireProfile() {
		return profiles.findById(PROFILE_ID).orElseThrow(HomeUnavailableException::new);
	}

}
