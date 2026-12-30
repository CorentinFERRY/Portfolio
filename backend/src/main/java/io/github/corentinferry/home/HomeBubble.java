package io.github.corentinferry.home;

import java.text.Normalizer;
import java.util.Locale;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A short label of the home page, shown in one of the {@link BubbleGroup}s.
 * The label goes through {@link ContentRules} in the constructor, so an
 * instance always holds the normalized form.
 *
 * <p>The label key makes two labels of a group that differ only by case the
 * same one: the schema holds {@code UNIQUE (bubble_group, label_key)}. The
 * position may repeat within a group; the id then decides.
 */
@Entity
@Table(name = "home_bubble")
public class HomeBubble implements OrderedElement {

	private static final int MAX_LABEL = 40;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id")
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(name = "bubble_group")
	private BubbleGroup group;

	@Column(name = "label")
	private String label;

	@Column(name = "label_key")
	private String labelKey;

	@Column(name = "position")
	private int position;

	protected HomeBubble() {
	}

	public HomeBubble(BubbleGroup group, String label, int position) {
		this.group = ContentRules.required("bubble.group", group);
		this.label = ContentRules.requiredLine("bubble.label", label, MAX_LABEL);
		this.labelKey = keyOf(this.label);
		this.position = ContentRules.position("bubble.position", position);
	}

	/**
	 * Replaces the label and its key, all or nothing: a refused label leaves the
	 * bubble as it was. The id, the group and the position never change here.
	 */
	public void rename(String label) {
		HomeBubble candidate = new HomeBubble(group, label, position);
		this.label = candidate.label;
		this.labelKey = candidate.labelKey;
	}

	/** Moves the bubble within its group; a refused position leaves it as it was. */
	public void moveTo(int position) {
		HomeBubble candidate = new HomeBubble(group, label, position);
		this.position = candidate.position;
	}

	/**
	 * NFC again after lower casing: a J with a caron has no composed form, but
	 * its lower case has one (U+01F0), and both must give the same key.
	 */
	private static String keyOf(String normalizedLabel) {
		return Normalizer.normalize(normalizedLabel.toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
	}

	public Long id() {
		return id;
	}

	public BubbleGroup group() {
		return group;
	}

	public String label() {
		return label;
	}

	public String labelKey() {
		return labelKey;
	}

	public int position() {
		return position;
	}

}
