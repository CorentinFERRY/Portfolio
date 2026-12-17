package io.github.corentinferry.home;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A main hobby of the home page, with a title and a description. The other
 * hobbies are only labels: they are the bubbles of
 * {@link BubbleGroup#OTHER_HOBBY}. The texts go through {@link ContentRules}
 * in the constructor, so an instance always holds the normalized form.
 *
 * <p>Two hobbies may share a title. The position may repeat; the id then
 * decides.
 */
@Entity
@Table(name = "home_hobby")
public class HomeHobby {

	private static final int MAX_TITLE = 80;
	private static final int MAX_DESCRIPTION = 1000;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id")
	private Long id;

	@Column(name = "title")
	private String title;

	@Column(name = "description")
	private String description;

	@Column(name = "position")
	private int position;

	protected HomeHobby() {
	}

	public HomeHobby(String title, String description, int position) {
		this.title = ContentRules.requiredLine("hobby.title", title, MAX_TITLE);
		this.description = ContentRules.requiredText("hobby.description", description, MAX_DESCRIPTION);
		if (position < 0) {
			throw new ContentRuleViolation("hobby.position", ContentRule.OUT_OF_RANGE);
		}
		this.position = position;
	}

	public Long id() {
		return id;
	}

	public String title() {
		return title;
	}

	public String description() {
		return description;
	}

	public int position() {
		return position;
	}

}
