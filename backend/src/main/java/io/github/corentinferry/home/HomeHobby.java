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
public class HomeHobby implements OrderedElement {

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
		this.position = ContentRules.position("hobby.position", position);
	}

	/**
	 * Replaces both texts, all or nothing: a refused value leaves the hobby as it
	 * was. The id and the position never change here.
	 */
	public void update(String title, String description) {
		HomeHobby candidate = new HomeHobby(title, description, position);
		this.title = candidate.title;
		this.description = candidate.description;
	}

	/**
	 * Moves the hobby in its list; a refused position leaves it as it was. Like
	 * {@link HomeStep#moveTo}, it does not check the other values again: the
	 * schema accepts a title that is empty or too long for the constructor, and
	 * a hobby stored with one must not block the renumbering of all the others.
	 */
	public void moveTo(int position) {
		this.position = ContentRules.position("hobby.position", position);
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
