package io.github.corentinferry.home;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * The single profile of the home page. Every value goes through
 * {@link ContentRules} in the constructor, so an instance always holds the
 * normalized form, and an invalid value never reaches the database.
 *
 * <p>The id is always 1: there is one profile, and the schema enforces it
 * with {@code CHECK (id = 1)}. Status and availability are stored as codes,
 * by name; their labels belong to the frontend. The lengths below are in
 * code points; the columns hold twice as many, since H2 counts UTF-16 units.
 */
@Entity
@Table(name = "home_profile")
public class HomeProfile {

	private static final int SINGLE_PROFILE_ID = 1;
	private static final int MAX_FULL_NAME = 80;
	private static final int MAX_AVAILABILITY_NOTE = 80;
	private static final int MAX_LOCATION = 80;
	private static final int MAX_TITLE = 120;
	private static final int MAX_PRESENTATION = 2000;
	private static final int MAX_WORK_RHYTHM = 200;

	@Id
	@Column(name = "id")
	private Integer id;

	@Column(name = "full_name")
	private String fullName;

	@Enumerated(EnumType.STRING)
	@Column(name = "status")
	private ProfileStatus status;

	@Enumerated(EnumType.STRING)
	@Column(name = "availability")
	private Availability availability;

	@Column(name = "availability_note")
	private String availabilityNote;

	@Column(name = "location")
	private String location;

	@Column(name = "title")
	private String title;

	@Column(name = "presentation")
	private String presentation;

	@Column(name = "email")
	private String email;

	@Column(name = "linkedin_url")
	private String linkedin;

	@Column(name = "github_url")
	private String githubUrl;

	@Column(name = "cv_link")
	private String cvLink;

	@Column(name = "work_rhythm")
	private String workRhythm;

	protected HomeProfile() {
	}

	public HomeProfile(String fullName, ProfileStatus status, Availability availability, String availabilityNote,
			String location, String title, String presentation, String email, String linkedin, String githubUrl,
			String cvLink, String workRhythm) {
		this.id = SINGLE_PROFILE_ID;
		this.fullName = ContentRules.requiredLine("profile.fullName", fullName, MAX_FULL_NAME);
		this.status = ContentRules.required("profile.status", status);
		this.availability = ContentRules.required("profile.availability", availability);
		this.availabilityNote = ContentRules.optionalLine("profile.availabilityNote", availabilityNote,
				MAX_AVAILABILITY_NOTE);
		this.location = ContentRules.requiredLine("profile.location", location, MAX_LOCATION);
		this.title = ContentRules.requiredLine("profile.title", title, MAX_TITLE);
		this.presentation = ContentRules.requiredText("profile.presentation", presentation, MAX_PRESENTATION);
		this.email = ContentRules.email("profile.email", email);
		this.linkedin = ContentRules.optionalLinkedIn("profile.linkedin", linkedin);
		this.githubUrl = ContentRules.optionalGitHub("profile.githubUrl", githubUrl);
		this.cvLink = ContentRules.optionalCvLink("profile.cvLink", cvLink);
		this.workRhythm = ContentRules.optionalLine("profile.workRhythm", workRhythm, MAX_WORK_RHYTHM);
	}

	/**
	 * Replaces every value, all or nothing. The new values first build a
	 * candidate through the constructor, so they pass its rules, in its order,
	 * before the first value of this profile changes: a refused value leaves
	 * the profile as it was, and the rules stay written once. The id stays 1.
	 */
	public void update(String fullName, ProfileStatus status, Availability availability, String availabilityNote,
			String location, String title, String presentation, String email, String linkedin, String githubUrl,
			String cvLink, String workRhythm) {
		copyFrom(new HomeProfile(fullName, status, availability, availabilityNote, location, title, presentation, email,
				linkedin, githubUrl, cvLink, workRhythm));
	}

	/** Every value of a checked candidate, the id aside. */
	private void copyFrom(HomeProfile candidate) {
		this.fullName = candidate.fullName;
		this.status = candidate.status;
		this.availability = candidate.availability;
		this.availabilityNote = candidate.availabilityNote;
		this.location = candidate.location;
		this.title = candidate.title;
		this.presentation = candidate.presentation;
		this.email = candidate.email;
		this.linkedin = candidate.linkedin;
		this.githubUrl = candidate.githubUrl;
		this.cvLink = candidate.cvLink;
		this.workRhythm = candidate.workRhythm;
	}

	public Integer id() {
		return id;
	}

	public String fullName() {
		return fullName;
	}

	public ProfileStatus status() {
		return status;
	}

	public Availability availability() {
		return availability;
	}

	public String availabilityNote() {
		return availabilityNote;
	}

	public String location() {
		return location;
	}

	public String title() {
		return title;
	}

	public String presentation() {
		return presentation;
	}

	public String email() {
		return email;
	}

	public String linkedin() {
		return linkedin;
	}

	public String githubUrl() {
		return githubUrl;
	}

	public String cvLink() {
		return cvLink;
	}

	public String workRhythm() {
		return workRhythm;
	}

}
